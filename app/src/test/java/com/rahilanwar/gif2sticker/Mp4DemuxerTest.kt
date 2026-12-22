package com.rahilanwar.gif2sticker

import com.rahilanwar.gif2sticker.data.Mp4Demuxer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class Mp4DemuxerTest {

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(8 + payload.size)
        val dos = DataOutputStream(out)
        dos.writeInt(8 + payload.size)
        dos.write(type.toByteArray(Charsets.US_ASCII))
        dos.write(payload)
        return out.toByteArray()
    }

    private fun concat(vararg chunks: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        chunks.forEach { out.write(it) }
        return out.toByteArray()
    }

    @Test
    fun testParsesMinimalAvcMp4ContainerAndSamples() {
        val ftyp = box("ftyp", concat("isom".toByteArray(), ByteArray(8)))
        val sps = byteArrayOf(0x67, 0x42, 0x00, 0x1E)
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val avcC = box("avcC", byteArrayOf(
            1, 0x42, 0x00, 0x1E, 0xFF.toByte(),
            0xE1.toByte(), 0, sps.size.toByte(), *sps,
            1, 0, pps.size.toByte(), *pps
        ))
        // VisualSampleEntry fixed header (78 bytes after 8B box header).
        val entryBody = ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.write(ByteArray(24)) // reserved + data_ref_index + pre_defined
            d.writeShort(320)      // width
            d.writeShort(240)      // height
            d.write(ByteArray(50)) // remaining VisualSampleEntry fields
            d.write(avcC)
        }.toByteArray()
        val avc1 = box("avc1", entryBody)
        val stsd = box("stsd", concat(ByteArray(4), ByteArrayOutputStream().apply { DataOutputStream(this).writeInt(1) }.toByteArray(), avc1))
        val stts = box("stts", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(1); d.writeInt(2); d.writeInt(100)
        }.toByteArray())
        val stsc = box("stsc", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(1); d.writeInt(1); d.writeInt(2); d.writeInt(1)
        }.toByteArray())
        val stsz = box("stsz", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(0); d.writeInt(2); d.writeInt(12); d.writeInt(10)
        }.toByteArray())
        val stcoPlaceholder = box("stco", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(1); d.writeInt(0)
        }.toByteArray())
        val vmhd = box("vmhd", ByteArray(12))
        val hdlr = box("hdlr", concat(ByteArray(8), "vide".toByteArray(), ByteArray(16)))
        val mdhd = box("mdhd", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(0); d.writeInt(0)
            d.writeInt(1000) // timescale
            d.writeInt(200)  // duration (200ms)
            d.writeInt(0)
        }.toByteArray())
        val mvhd = box("mvhd", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(0); d.writeInt(0)
            d.writeInt(1000)
            d.writeInt(200)
            d.write(ByteArray(80))
        }.toByteArray())

        fun buildFile(chunkOffset: Int): ByteArray {
            val stco = box("stco", ByteArrayOutputStream().apply {
                val d = DataOutputStream(this)
                d.writeInt(0); d.writeInt(1); d.writeInt(chunkOffset)
            }.toByteArray())
            val stbl = box("stbl", concat(stsd, stts, stsc, stsz, stco))
            val minf = box("minf", concat(vmhd, stbl))
            val mdia = box("mdia", concat(mdhd, hdlr, minf))
            val trak = box("trak", mdia)
            val moov = box("moov", concat(mvhd, trak))
            val mdatPayload = ByteArray(22) { (it + 1).toByte() }
            val mdat = box("mdat", mdatPayload)
            return concat(ftyp, moov, mdat)
        }

        val dummy = buildFile(0)
        val mdatDataOffset = dummy.size - 22
        val bytes = buildFile(mdatDataOffset)
        val temp = File.createTempFile("mp4test_", ".mp4")
        try {
            temp.writeBytes(bytes)
            val info = Mp4Demuxer.inspect(temp)
            assertTrue(info.hasValidVideoStructure)
            assertEquals("isom", info.majorBrand)
            assertEquals("vide", info.handlerType)
            assertEquals("avc1", info.sampleEntry)
            assertEquals("video/avc", info.mediaCodecMime)
            assertEquals(320, info.width)
            assertEquals(240, info.height)
            assertEquals(200L, info.durationMs)
            assertEquals(0x42, info.avcProfile)
            assertEquals(30, info.avcLevel)
            assertNotNull(info.csd0)
            assertNotNull(info.csd1)
            assertArrayEquals(byteArrayOf(0, 0, 0, 1, *sps), info.csd0)
            assertArrayEquals(byteArrayOf(0, 0, 0, 1, *pps), info.csd1)
            assertEquals(2, info.samples.size)
            assertEquals(mdatDataOffset.toLong(), info.samples[0].offset)
            assertEquals(12, info.samples[0].size)
            assertEquals(0L, info.samples[0].presentationTimeUs)
            assertEquals(mdatDataOffset.toLong() + 12L, info.samples[1].offset)
            assertEquals(10, info.samples[1].size)
            assertEquals(100_000L, info.samples[1].presentationTimeUs)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun testToAnnexBConvertsLengthPrefixedNals() {
        val sample = byteArrayOf(0, 0, 0, 3, 0x65, 0x11, 0x22, 0, 0, 0, 2, 0x41, 0x33)
        val annexB = Mp4Demuxer.toAnnexB(sample, nalLengthSize = 4)
        assertArrayEquals(
            byteArrayOf(0, 0, 0, 1, 0x65, 0x11, 0x22, 0, 0, 0, 1, 0x41, 0x33),
            annexB
        )
    }

    @Test
    fun testCttsAppliesCompositionTimeOffsetsForBFrames() {
        val ftyp = box("ftyp", concat("isom".toByteArray(), ByteArray(8)))
        val entryBody = ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.write(ByteArray(24)); d.writeShort(160); d.writeShort(120); d.write(ByteArray(50))
        }.toByteArray()
        val stsd = box("stsd", concat(ByteArray(4), ByteArrayOutputStream().apply { DataOutputStream(this).writeInt(1) }.toByteArray(), box("avc1", entryBody)))
        // 3 frames, DTS = 0, 100, 200 (timescale 1000)
        val stts = box("stts", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(1); d.writeInt(3); d.writeInt(100)
        }.toByteArray())
        // ctts v0 offsets: frame0=+100 (pts=100), frame1=+200 (pts=300), frame2=0 (pts=200)
        val ctts = box("ctts", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(3)
            d.writeInt(1); d.writeInt(100)
            d.writeInt(1); d.writeInt(200)
            d.writeInt(1); d.writeInt(0)
        }.toByteArray())
        val stsc = box("stsc", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(1); d.writeInt(1); d.writeInt(3); d.writeInt(1)
        }.toByteArray())
        val stsz = box("stsz", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(4); d.writeInt(3)
        }.toByteArray())
        val vmhd = box("vmhd", ByteArray(12))
        val hdlr = box("hdlr", concat(ByteArray(8), "vide".toByteArray(), ByteArray(16)))
        val mdhd = box("mdhd", ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeInt(0); d.writeInt(0); d.writeInt(0); d.writeInt(1000); d.writeInt(300); d.writeInt(0)
        }.toByteArray())

        fun build(offset: Int): ByteArray {
            val stco = box("stco", ByteArrayOutputStream().apply {
                val d = DataOutputStream(this)
                d.writeInt(0); d.writeInt(1); d.writeInt(offset)
            }.toByteArray())
            val stbl = box("stbl", concat(stsd, stts, ctts, stsc, stsz, stco))
            val moov = box("moov", box("trak", box("mdia", concat(mdhd, hdlr, box("minf", concat(vmhd, stbl))))))
            return concat(ftyp, moov, box("mdat", ByteArray(12)))
        }

        val dummy = build(0)
        val temp = File.createTempFile("mp4ctts_", ".mp4")
        try {
            temp.writeBytes(build(dummy.size - 12))
            val info = Mp4Demuxer.inspect(temp)
            assertEquals(3, info.samples.size)
            // Normalized by minPts (100ms): [0ms, 200ms, 100ms] -> proves B-frame ordering!
            assertEquals(0L, info.samples[0].presentationTimeUs)
            assertEquals(200_000L, info.samples[1].presentationTimeUs)
            assertEquals(100_000L, info.samples[2].presentationTimeUs)
        } finally {
            temp.delete()
        }
    }
}
