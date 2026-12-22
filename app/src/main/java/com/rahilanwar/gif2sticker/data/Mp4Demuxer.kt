package com.rahilanwar.gif2sticker.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

data class Mp4Sample(
    val offset: Long,
    val size: Int,
    val presentationTimeUs: Long,
    val isSync: Boolean
)

data class Mp4TrackInfo(
    val majorBrand: String = "",
    val handlerType: String = "",
    val sampleEntry: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val hasFtyp: Boolean = false,
    val hasMoov: Boolean = false,
    val hasMdat: Boolean = false,
    val mdatSize: Long = 0L,
    val hasVideoHeader: Boolean = false,
    val hasSampleTable: Boolean = false,
    val avcProfile: Int = -1,
    val avcCompat: Int = -1,
    val avcLevel: Int = -1,
    val nalLengthSize: Int = 4,
    val csd0: ByteArray? = null,
    val csd1: ByteArray? = null,
    val samples: List<Mp4Sample> = emptyList()
) {
    val hasValidVideoStructure: Boolean
        get() = hasFtyp && hasMoov && hasMdat && mdatSize > 0L && hasSampleTable &&
            (hasVideoHeader || handlerType.equals("vide", ignoreCase = true))

    val mediaCodecMime: String?
        get() = when (sampleEntry.lowercase()) {
            "avc1", "avc3" -> "video/avc"
            "hvc1", "hev1" -> "video/hevc"
            "av01" -> "video/av01"
            "vp09" -> "video/x-vnd.on2.vp9"
            "vp08" -> "video/x-vnd.on2.vp8"
            "mp4v" -> "video/mp4v-es"
            else -> null
        }

    fun diagnosticSummary(): String = buildString {
        if (majorBrand.isNotBlank()) append("brand=$majorBrand ")
        if (handlerType.isNotBlank()) append("hdlr=$handlerType ")
        if (sampleEntry.isNotBlank()) append("codec=$sampleEntry")
        if (avcProfile >= 0) append("(0x${avcProfile.toString(16).uppercase()}/L$avcLevel)")
        if (width > 0 && height > 0) append(" ${width}×${height}")
        if (durationMs > 0) append(" ${durationMs}ms")
        if (samples.isNotEmpty()) append(" samples=${samples.size}")
    }.trim()
}

/**
 * Pure-Kotlin ISO BMFF (MP4) demuxer fallback. Parses `ftyp`, `moov`, `trak`,
 * `mdhd`, `hdlr`, `vmhd`, `stsd` (including `avcC` SPS/PPS), `stts`, `stsc`,
 * `stsz`, `stco`/`co64`, and `stss` directly so the app can still inspect and
 * decode valid X GIF MP4 files when Android's `MediaExtractor` misses the track.
 */
object Mp4Demuxer {

    private val CONTAINER_TYPES = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex")

    fun inspect(file: File): Mp4TrackInfo {
        if (!file.isFile || file.length() < 16L) return Mp4TrackInfo()
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                parse(raf)
            }
        }.getOrDefault(Mp4TrackInfo())
    }

    /** Converts length-prefixed AVC/HEVC NAL units into Annex-B (`00 00 00 01`). */
    fun toAnnexB(sampleData: ByteArray, nalLengthSize: Int): ByteArray {
        val lenBytes = nalLengthSize.coerceIn(1, 4)
        val out = ByteArrayOutputStream(sampleData.size + 16)
        var pos = 0
        while (pos + lenBytes <= sampleData.size) {
            var nalLen = 0
            for (i in 0 until lenBytes) {
                nalLen = (nalLen shl 8) or (sampleData[pos + i].toInt() and 0xFF)
            }
            pos += lenBytes
            if (nalLen <= 0 || pos + nalLen > sampleData.size) break
            out.write(byteArrayOf(0, 0, 0, 1))
            out.write(sampleData, pos, nalLen)
            pos += nalLen
        }
        return if (out.size() > 0) out.toByteArray() else sampleData
    }

    private fun parse(raf: RandomAccessFile): Mp4TrackInfo {
        val fileLen = raf.length()
        var hasFtyp = false
        var hasMoov = false
        var hasMdat = false
        var mdatSize = 0L
        var majorBrand = ""
        var mvhdTimescale = 0L
        var mvhdDuration = 0L

        var bestTrack: TrackBuilder? = null
        var currentTrack: TrackBuilder? = null

        fun scan(start: Long, end: Long, depth: Int) {
            if (depth > 6) return
            var pos = start
            val typeBuf = ByteArray(4)
            while (pos + 8L <= end) {
                raf.seek(pos)
                val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
                raf.readFully(typeBuf)
                val type = String(typeBuf, Charsets.US_ASCII)
                val headerSize: Long
                val boxSize: Long
                if (size32 == 1L && pos + 16L <= end) {
                    boxSize = raf.readLong()
                    headerSize = 16L
                } else {
                    headerSize = 8L
                    boxSize = if (size32 == 0L) end - pos else size32
                }
                if (boxSize < headerSize || pos + boxSize > end) break
                val payloadStart = pos + headerSize
                val boxEnd = pos + boxSize

                when (type) {
                    "ftyp" -> {
                        hasFtyp = true
                        if (payloadStart + 4L <= boxEnd) {
                            raf.seek(payloadStart)
                            val b = ByteArray(4)
                            raf.readFully(b)
                            majorBrand = String(b, Charsets.US_ASCII)
                        }
                    }
                    "moov" -> {
                        hasMoov = true
                        scan(payloadStart, boxEnd, depth + 1)
                    }
                    "mdat" -> {
                        hasMdat = true
                        mdatSize += (boxEnd - payloadStart).coerceAtLeast(0L)
                    }
                    "mvhd" -> {
                        val (ts, dur) = readHeaderTimescaleDuration(raf, payloadStart, boxEnd)
                        if (ts > 0L) {
                            mvhdTimescale = ts
                            mvhdDuration = dur
                        }
                    }
                    "trak" -> {
                        val track = TrackBuilder()
                        currentTrack = track
                        scan(payloadStart, boxEnd, depth + 1)
                        if (track.isVideoLike && (bestTrack == null || !bestTrack!!.isVideoLike || track.sampleSizes.size > bestTrack!!.sampleSizes.size)) {
                            bestTrack = track
                        } else if (bestTrack == null) {
                            bestTrack = track
                        }
                        currentTrack = null
                    }
                    "mdhd" -> currentTrack?.let { t ->
                        val (ts, dur) = readHeaderTimescaleDuration(raf, payloadStart, boxEnd)
                        if (ts > 0L) {
                            t.timescale = ts
                            t.duration = dur
                        }
                    }
                    "hdlr" -> currentTrack?.let { t ->
                        if (payloadStart + 12L <= boxEnd) {
                            raf.seek(payloadStart + 8L)
                            val h = ByteArray(4)
                            raf.readFully(h)
                            t.handlerType = String(h, Charsets.US_ASCII)
                        }
                    }
                    "vmhd" -> currentTrack?.hasVmhd = true
                    "stbl" -> {
                        currentTrack?.hasStbl = true
                        scan(payloadStart, boxEnd, depth + 1)
                    }
                    "stsd" -> currentTrack?.let { parseStsd(raf, payloadStart, boxEnd, it) }
                    "stts" -> currentTrack?.let { parseStts(raf, payloadStart, boxEnd, it) }
                    "ctts" -> currentTrack?.let { parseCtts(raf, payloadStart, boxEnd, it) }
                    "stsc" -> currentTrack?.let { parseStsc(raf, payloadStart, boxEnd, it) }
                    "stsz" -> currentTrack?.let { parseStsz(raf, payloadStart, boxEnd, it) }
                    "stco" -> currentTrack?.let { parseStco(raf, payloadStart, boxEnd, it, is64Bit = false) }
                    "co64" -> currentTrack?.let { parseStco(raf, payloadStart, boxEnd, it, is64Bit = true) }
                    "stss" -> currentTrack?.let { parseStss(raf, payloadStart, boxEnd, it) }
                    else -> if (type in CONTAINER_TYPES && payloadStart < boxEnd) {
                        scan(payloadStart, boxEnd, depth + 1)
                    }
                }

                pos = boxEnd
            }
        }

        scan(0L, fileLen, 0)

        val t = bestTrack
        val samples = t?.buildSamples(mvhdTimescale).orEmpty()
        val durationMs = when {
            t != null && t.timescale > 0L && t.duration > 0L -> t.duration * 1_000L / t.timescale
            mvhdTimescale > 0L && mvhdDuration > 0L -> mvhdDuration * 1_000L / mvhdTimescale
            samples.isNotEmpty() -> {
                val last = samples.last()
                val avgDeltaUs = if (samples.size > 1) {
                    (last.presentationTimeUs - samples.first().presentationTimeUs) / (samples.size - 1)
                } else 33_333L
                ((last.presentationTimeUs + avgDeltaUs) / 1_000L).coerceAtLeast(1L)
            }
            else -> 0L
        }

        return Mp4TrackInfo(
            majorBrand = majorBrand,
            handlerType = t?.handlerType.orEmpty(),
            sampleEntry = t?.sampleEntry.orEmpty(),
            width = t?.width ?: 0,
            height = t?.height ?: 0,
            durationMs = durationMs,
            hasFtyp = hasFtyp,
            hasMoov = hasMoov,
            hasMdat = hasMdat,
            mdatSize = mdatSize,
            hasVideoHeader = t?.hasVmhd ?: false,
            hasSampleTable = t?.hasStbl ?: false,
            avcProfile = t?.avcProfile ?: -1,
            avcCompat = t?.avcCompat ?: -1,
            avcLevel = t?.avcLevel ?: -1,
            nalLengthSize = t?.nalLengthSize ?: 4,
            csd0 = t?.csd0,
            csd1 = t?.csd1,
            samples = samples
        )
    }

    private fun readHeaderTimescaleDuration(
        raf: RandomAccessFile,
        payloadStart: Long,
        boxEnd: Long
    ): Pair<Long, Long> {
        if (payloadStart + 20L > boxEnd) return 0L to 0L
        raf.seek(payloadStart)
        val version = raf.readUnsignedByte()
        return if (version == 1 && payloadStart + 32L <= boxEnd) {
            raf.seek(payloadStart + 20L)
            val timescale = raf.readInt().toLong() and 0xFFFFFFFFL
            val duration = raf.readLong()
            timescale to duration.coerceAtLeast(0L)
        } else {
            raf.seek(payloadStart + 12L)
            val timescale = raf.readInt().toLong() and 0xFFFFFFFFL
            val duration = raf.readInt().toLong() and 0xFFFFFFFFL
            timescale to duration
        }
    }

    private fun parseStsd(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 16L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val entryCount = raf.readInt()
        if (entryCount <= 0) return

        val entryStart = payloadStart + 8L
        raf.seek(entryStart)
        val entrySize = raf.readInt().toLong() and 0xFFFFFFFFL
        val typeBuf = ByteArray(4)
        raf.readFully(typeBuf)
        track.sampleEntry = String(typeBuf, Charsets.US_ASCII)

        val entryEnd = minOf(entryStart + entrySize, boxEnd)
        if (entryStart + 36L <= entryEnd) {
            raf.seek(entryStart + 32L)
            track.width = raf.readUnsignedShort()
            track.height = raf.readUnsignedShort()
        }

        // Scan child config boxes inside VisualSampleEntry (fixed header = 86 bytes).
        var pos = entryStart + 86L
        while (pos + 8L <= entryEnd) {
            raf.seek(pos)
            val childSize = raf.readInt().toLong() and 0xFFFFFFFFL
            raf.readFully(typeBuf)
            val childType = String(typeBuf, Charsets.US_ASCII)
            if (childSize < 8L || pos + childSize > entryEnd) break
            val childPayload = pos + 8L
            val childLen = (childSize - 8L).toInt()
            if (childLen in 1..65536) {
                val data = ByteArray(childLen)
                raf.seek(childPayload)
                raf.readFully(data)
                when (childType) {
                    "avcC" -> parseAvcC(data, track)
                    "hvcC", "av1C", "vpcC" -> track.csd0 = data
                }
            }
            pos += childSize
        }
    }

    private fun parseAvcC(data: ByteArray, track: TrackBuilder) {
        if (data.size < 7) return
        track.avcProfile = data[1].toInt() and 0xFF
        track.avcCompat = data[2].toInt() and 0xFF
        track.avcLevel = data[3].toInt() and 0xFF
        track.nalLengthSize = (data[4].toInt() and 0x03) + 1

        var offset = 5
        val numSps = data[offset++].toInt() and 0x1F
        val spsOut = ByteArrayOutputStream()
        repeat(numSps) {
            if (offset + 2 > data.size) return
            val len = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
            offset += 2
            if (offset + len > data.size) return
            spsOut.write(byteArrayOf(0, 0, 0, 1))
            spsOut.write(data, offset, len)
            offset += len
        }
        if (offset < data.size) {
            val numPps = data[offset++].toInt() and 0xFF
            val ppsOut = ByteArrayOutputStream()
            repeat(numPps) {
                if (offset + 2 > data.size) return
                val len = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                offset += 2
                if (offset + len > data.size) return
                ppsOut.write(byteArrayOf(0, 0, 0, 1))
                ppsOut.write(data, offset, len)
                offset += len
            }
            if (ppsOut.size() > 0) track.csd1 = ppsOut.toByteArray()
        }
        if (spsOut.size() > 0) track.csd0 = spsOut.toByteArray()
    }

    private fun parseStts(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 8L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val count = raf.readInt().coerceIn(0, 100_000)
        repeat(count) {
            if (raf.filePointer + 8L > boxEnd) return
            val sampleCount = raf.readInt()
            val delta = raf.readInt().toLong() and 0xFFFFFFFFL
            track.stts += sampleCount to delta
        }
    }

    private fun parseCtts(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 8L > boxEnd) return
        raf.seek(payloadStart)
        val version = raf.readUnsignedByte()
        raf.seek(payloadStart + 4L)
        val count = raf.readInt().coerceIn(0, 100_000)
        repeat(count) {
            if (raf.filePointer + 8L > boxEnd) return
            val sampleCount = raf.readInt()
            val offset = if (version == 1) {
                raf.readInt().toLong() // signed 32-bit in v1
            } else {
                raf.readInt().toLong() and 0xFFFFFFFFL // unsigned 32-bit in v0
            }
            track.ctts += sampleCount to offset
        }
    }

    private fun parseStsc(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 8L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val count = raf.readInt().coerceIn(0, 100_000)
        repeat(count) {
            if (raf.filePointer + 12L > boxEnd) return
            val firstChunk = raf.readInt()
            val samplesPerChunk = raf.readInt()
            raf.readInt() // sampleDescriptionIndex
            track.stsc += firstChunk to samplesPerChunk
        }
    }

    private fun parseStsz(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 12L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val fixedSize = raf.readInt()
        val count = raf.readInt().coerceIn(0, 200_000)
        if (fixedSize > 0) {
            repeat(count) { track.sampleSizes += fixedSize }
        } else {
            repeat(count) {
                if (raf.filePointer + 4L > boxEnd) return
                track.sampleSizes += raf.readInt()
            }
        }
    }

    private fun parseStco(
        raf: RandomAccessFile,
        payloadStart: Long,
        boxEnd: Long,
        track: TrackBuilder,
        is64Bit: Boolean
    ) {
        if (payloadStart + 8L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val count = raf.readInt().coerceIn(0, 200_000)
        val entryBytes = if (is64Bit) 8L else 4L
        repeat(count) {
            if (raf.filePointer + entryBytes > boxEnd) return
            val offset = if (is64Bit) raf.readLong() else raf.readInt().toLong() and 0xFFFFFFFFL
            track.chunkOffsets += offset
        }
    }

    private fun parseStss(raf: RandomAccessFile, payloadStart: Long, boxEnd: Long, track: TrackBuilder) {
        if (payloadStart + 8L > boxEnd) return
        raf.seek(payloadStart + 4L)
        val count = raf.readInt().coerceIn(0, 100_000)
        repeat(count) {
            if (raf.filePointer + 4L > boxEnd) return
            track.syncSamples += raf.readInt()
        }
    }

    private class TrackBuilder {
        var handlerType = ""
        var hasVmhd = false
        var hasStbl = false
        var sampleEntry = ""
        var width = 0
        var height = 0
        var timescale = 0L
        var duration = 0L
        var avcProfile = -1
        var avcCompat = -1
        var avcLevel = -1
        var nalLengthSize = 4
        var csd0: ByteArray? = null
        var csd1: ByteArray? = null
        val stts = ArrayList<Pair<Int, Long>>()
        val ctts = ArrayList<Pair<Int, Long>>()
        val stsc = ArrayList<Pair<Int, Int>>()
        val sampleSizes = ArrayList<Int>()
        val chunkOffsets = ArrayList<Long>()
        val syncSamples = HashSet<Int>()

        val isVideoLike: Boolean
            get() = hasVmhd || handlerType.equals("vide", ignoreCase = true)

        fun buildSamples(fallbackTimescale: Long): List<Mp4Sample> {
            val totalSamples = sampleSizes.size
            if (totalSamples == 0 || chunkOffsets.isEmpty() || stsc.isEmpty()) return emptyList()
            val ts = timescale.takeIf { it > 0L } ?: fallbackTimescale.takeIf { it > 0L } ?: 1_000L

            // Expand decoding timestamps (DTS) from stts.
            val ptsTicks = LongArray(totalSamples)
            var cursorTicks = 0L
            var sIdx = 0
            for ((count, delta) in stts) {
                repeat(count) {
                    if (sIdx < totalSamples) {
                        ptsTicks[sIdx] = cursorTicks
                        cursorTicks += delta
                        sIdx++
                    }
                }
            }
            val defaultDeltaTicks = if (sIdx > 1) cursorTicks / sIdx else ts / 30L
            while (sIdx < totalSamples) {
                ptsTicks[sIdx] = sIdx * defaultDeltaTicks
                sIdx++
            }

            // Apply composition time offsets (ctts) so B-frames receive true display PTS.
            if (ctts.isNotEmpty()) {
                var cIdx = 0
                for ((count, offset) in ctts) {
                    repeat(count) {
                        if (cIdx < totalSamples) {
                            ptsTicks[cIdx] += offset
                            cIdx++
                        }
                    }
                }
            }

            val minPtsTicks = ptsTicks.minOrNull() ?: 0L
            val ptsList = LongArray(totalSamples) { i ->
                ((ptsTicks[i] - minPtsTicks).coerceAtLeast(0L)) * 1_000_000L / ts
            }

            // Expand chunk -> sample offsets from stsc + stco + stsz.
            val result = ArrayList<Mp4Sample>(totalSamples)
            var sampleIndex = 0
            var stscIndex = 0
            for (chunkIndex in chunkOffsets.indices) {
                val chunkNumber = chunkIndex + 1 // 1-based
                while (stscIndex + 1 < stsc.size && stsc[stscIndex + 1].first <= chunkNumber) {
                    stscIndex++
                }
                val samplesInChunk = stsc[stscIndex].second
                var byteOffset = chunkOffsets[chunkIndex]
                repeat(samplesInChunk) {
                    if (sampleIndex >= totalSamples) return result
                    val sz = sampleSizes[sampleIndex]
                    val isSync = syncSamples.isEmpty() || syncSamples.contains(sampleIndex + 1)
                    if (sz > 0) {
                        result += Mp4Sample(byteOffset, sz, ptsList[sampleIndex], isSync)
                        byteOffset += sz
                    }
                    sampleIndex++
                }
            }
            return result
        }
    }
}
