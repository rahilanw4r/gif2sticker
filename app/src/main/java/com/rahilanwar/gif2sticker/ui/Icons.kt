package com.rahilanwar.gif2sticker.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Crisp custom stroke/fill vector icons so no raw Unicode glyphs are used in the UI. */
object StudioIcons {

    val Link: ImageVector by lazy {
        ImageVector.Builder("Link", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 13f)
                arcTo(5f, 5f, 0f, false, false, 17.54f, 13.54f)
                lineTo(20.54f, 10.54f)
                arcTo(5f, 5f, 0f, false, false, 13.47f, 3.47f)
                lineTo(11.75f, 5.18f)
                moveTo(14f, 11f)
                arcTo(5f, 5f, 0f, false, false, 6.46f, 10.46f)
                lineTo(3.46f, 13.46f)
                arcTo(5f, 5f, 0f, false, false, 10.53f, 20.53f)
                lineTo(12.24f, 18.82f)
            }
        }.build()
    }

    val Download: ImageVector by lazy {
        ImageVector.Builder("Download", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(12f, 15f)
                moveTo(7f, 10f)
                lineTo(12f, 15f)
                lineTo(17f, 10f)
                moveTo(4f, 18f)
                lineTo(4f, 19f)
                arcTo(2f, 2f, 0f, false, false, 6f, 21f)
                lineTo(18f, 21f)
                arcTo(2f, 2f, 0f, false, false, 20f, 19f)
                lineTo(20f, 18f)
            }
        }.build()
    }

    val Paste: ImageVector by lazy {
        ImageVector.Builder("Paste", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4f)
                lineTo(15f, 4f)
                arcTo(1f, 1f, 0f, false, true, 16f, 5f)
                lineTo(16f, 6f)
                arcTo(1f, 1f, 0f, false, true, 15f, 7f)
                lineTo(9f, 7f)
                arcTo(1f, 1f, 0f, false, true, 8f, 6f)
                lineTo(8f, 5f)
                arcTo(1f, 1f, 0f, false, true, 9f, 4f)
                close()
                moveTo(16f, 5f)
                lineTo(18f, 5f)
                arcTo(2f, 2f, 0f, false, true, 20f, 7f)
                lineTo(20f, 19f)
                arcTo(2f, 2f, 0f, false, true, 18f, 21f)
                lineTo(6f, 21f)
                arcTo(2f, 2f, 0f, false, true, 4f, 19f)
                lineTo(4f, 7f)
                arcTo(2f, 2f, 0f, false, true, 6f, 5f)
                lineTo(8f, 5f)
            }
        }.build()
    }

    val Sliders: ImageVector by lazy {
        ImageVector.Builder("Sliders", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(10f, 7f)
                moveTo(14f, 7f); lineTo(20f, 7f)
                moveTo(10f, 4.5f); lineTo(10f, 9.5f)
                moveTo(4f, 17f); lineTo(14f, 17f)
                moveTo(18f, 17f); lineTo(20f, 17f)
                moveTo(14f, 14.5f); lineTo(14f, 19.5f)
                moveTo(4f, 12f); lineTo(6f, 12f)
                moveTo(10f, 12f); lineTo(20f, 12f)
                moveTo(6f, 9.5f); lineTo(6f, 14.5f)
            }
        }.build()
    }

    val Sticker: ImageVector by lazy {
        ImageVector.Builder("Sticker", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 20f)
                lineTo(7f, 20f)
                arcTo(3f, 3f, 0f, false, true, 4f, 17f)
                lineTo(4f, 7f)
                arcTo(3f, 3f, 0f, false, true, 7f, 4f)
                lineTo(17f, 4f)
                arcTo(3f, 3f, 0f, false, true, 20f, 7f)
                lineTo(20f, 14f)
                lineTo(14f, 20f)
                close()
                moveTo(14f, 20f)
                lineTo(14f, 16f)
                arcTo(2f, 2f, 0f, false, true, 16f, 14f)
                lineTo(20f, 14f)
            }
        }.build()
    }

    val Grid: ImageVector by lazy {
        ImageVector.Builder("Grid", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
                moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
                moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
                moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
            }
        }.build()
    }

    val Film: ImageVector by lazy {
        ImageVector.Builder("Film", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close()
                moveTo(10f, 9.5f); lineTo(15.5f, 12f); lineTo(10f, 14.5f); close()
            }
        }.build()
    }

    val Image: ImageVector by lazy {
        ImageVector.Builder("Image", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4f)
                lineTo(18f, 4f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                lineTo(20f, 18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                lineTo(6f, 20f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
                moveTo(4f, 15.5f)
                lineTo(9f, 11f)
                lineTo(14f, 15.5f)
                lineTo(16.5f, 13f)
                lineTo(20f, 16.5f)
            }
        }.build()
    }

    val Info: ImageVector by lazy {
        ImageVector.Builder("Info", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 21f)
                arcTo(9f, 9f, 0f, true, false, 12f, 3f)
                arcTo(9f, 9f, 0f, true, false, 12f, 21f)
                close()
                moveTo(12f, 11f); lineTo(12f, 16f)
                moveTo(12f, 8f); lineTo(12.01f, 8f)
            }
        }.build()
    }

    val Upload: ImageVector by lazy {
        ImageVector.Builder("Upload", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 16f); lineTo(12f, 4f)
                moveTo(7f, 9f); lineTo(12f, 4f); lineTo(17f, 9f)
                moveTo(4f, 17f); lineTo(4f, 19f)
                arcTo(2f, 2f, 0f, false, false, 6f, 21f)
                lineTo(18f, 21f)
                arcTo(2f, 2f, 0f, false, false, 20f, 19f)
                lineTo(20f, 17f)
            }
        }.build()
    }

    val ArrowUpRight: ImageVector by lazy {
        ImageVector.Builder("ArrowUpRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 17f); lineTo(17f, 7f)
                moveTo(9f, 7f); lineTo(17f, 7f); lineTo(17f, 15f)
            }
        }.build()
    }

    val Crop: ImageVector by lazy {
        ImageVector.Builder("Crop", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 2f); lineTo(6f, 16f)
                arcTo(2f, 2f, 0f, false, false, 8f, 18f)
                lineTo(22f, 18f)
                moveTo(2f, 6f); lineTo(16f, 6f)
                arcTo(2f, 2f, 0f, false, true, 18f, 8f)
                lineTo(18f, 22f)
            }
        }.build()
    }

    val Fit: ImageVector by lazy {
        ImageVector.Builder("Fit", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
                moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
                moveTo(8.5f, 8.5f); lineTo(15.5f, 8.5f); lineTo(15.5f, 15.5f); lineTo(8.5f, 15.5f); close()
            }
        }.build()
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder("Play", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(7f, 5f)
                lineTo(19f, 12f)
                lineTo(7f, 19f)
                close()
            }
        }.build()
    }
}
