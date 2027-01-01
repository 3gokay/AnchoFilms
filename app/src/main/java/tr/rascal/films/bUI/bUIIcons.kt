package tr.rascal.films.bUI

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Smooth slightly-bold geometric ImageVector icons for bUI (zero emojis). */
object bUIIcons {
    private fun Build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.Stroke(
        width: Float = 2f,
        body: PathBuilder.() -> Unit,
    ) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = body,
        )
    }

    private fun ImageVector.Builder.Fill(
        strokeWidth: Float = 1.2f,
        body: PathBuilder.() -> Unit,
    ) {
        path(
            fill = SolidColor(Color.Black),
            stroke = if (strokeWidth > 0f) SolidColor(Color.Black) else null,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = body,
        )
    }

    val Search: ImageVector by lazy {
        Build("Search") {
            Stroke {
                moveTo(11f, 4f)
                arcTo(7f, 7f, 0f, true, true, 10.99f, 4f)
                close()
                moveTo(20f, 20f)
                lineTo(16.4f, 16.4f)
            }
        }
    }

    val Home: ImageVector by lazy {
        Build("Home") {
            Stroke {
                moveTo(3.5f, 10.8f)
                lineTo(12f, 3.8f)
                lineTo(20.5f, 10.8f)
                moveTo(5.8f, 9.2f)
                lineTo(5.8f, 19.5f)
                quadTo(5.8f, 20.5f, 6.8f, 20.5f)
                lineTo(17.2f, 20.5f)
                quadTo(18.2f, 20.5f, 18.2f, 19.5f)
                lineTo(18.2f, 9.2f)
                moveTo(9.8f, 20.5f)
                lineTo(9.8f, 14.5f)
                lineTo(14.2f, 14.5f)
                lineTo(14.2f, 20.5f)
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        Build("Bookmark") {
            Stroke {
                moveTo(6.2f, 4f)
                lineTo(17.8f, 4f)
                quadTo(18.5f, 4f, 18.5f, 4.8f)
                lineTo(18.5f, 20.2f)
                lineTo(12f, 15.8f)
                lineTo(5.5f, 20.2f)
                lineTo(5.5f, 4.8f)
                quadTo(5.5f, 4f, 6.2f, 4f)
                close()
            }
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        Build("BookmarkFilled") {
            Fill(strokeWidth = 1.4f) {
                moveTo(6.2f, 4f)
                lineTo(17.8f, 4f)
                quadTo(18.5f, 4f, 18.5f, 4.8f)
                lineTo(18.5f, 20.2f)
                lineTo(12f, 15.8f)
                lineTo(5.5f, 20.2f)
                lineTo(5.5f, 4.8f)
                quadTo(5.5f, 4f, 6.2f, 4f)
                close()
            }
        }
    }

    val User: ImageVector by lazy {
        Build("User") {
            Stroke {
                moveTo(12f, 4.5f)
                arcTo(3.8f, 3.8f, 0f, true, true, 11.99f, 4.5f)
                close()
                moveTo(5f, 20f)
                curveTo(5f, 16.2f, 8.1f, 14.2f, 12f, 14.2f)
                curveTo(15.9f, 14.2f, 19f, 16.2f, 19f, 20f)
            }
        }
    }

    val Play: ImageVector by lazy {
        Build("Play") {
            Fill(strokeWidth = 1.8f) {
                moveTo(7.2f, 5.2f)
                lineTo(18.6f, 12f)
                lineTo(7.2f, 18.8f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        Build("Pause") {
            Fill(strokeWidth = 1.6f) {
                moveTo(7f, 5.2f)
                lineTo(9.8f, 5.2f)
                lineTo(9.8f, 18.8f)
                lineTo(7f, 18.8f)
                close()
                moveTo(14.2f, 5.2f)
                lineTo(17f, 5.2f)
                lineTo(17f, 18.8f)
                lineTo(14.2f, 18.8f)
                close()
            }
        }
    }

    val Back: ImageVector by lazy {
        Build("Back") {
            Stroke(2.1f) {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        Build("ChevronLeft") {
            Stroke(2.1f) {
                moveTo(15f, 18f)
                lineTo(9f, 12f)
                lineTo(15f, 6f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        Build("ChevronRight") {
            Stroke(2.1f) {
                moveTo(9f, 18f)
                lineTo(15f, 12f)
                lineTo(9f, 6f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        Build("ChevronDown") {
            Stroke(2.1f) {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    val Check: ImageVector by lazy {
        Build("Check") {
            Stroke(2.2f) {
                moveTo(20f, 6f)
                lineTo(9f, 17f)
                lineTo(4f, 12f)
            }
        }
    }

    val Close: ImageVector by lazy {
        Build("Close") {
            Stroke(2.1f) {
                moveTo(18f, 6f)
                lineTo(6f, 18f)
                moveTo(6f, 6f)
                lineTo(18f, 18f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        Build("Plus") {
            Stroke(2.1f) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val Minus: ImageVector by lazy {
        Build("Minus") {
            Stroke(2.1f) {
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        Build("Sun") {
            Stroke {
                moveTo(12f, 8f)
                arcTo(4f, 4f, 0f, true, true, 11.99f, 8f)
                close()
                moveTo(12f, 2.5f)
                lineTo(12f, 4.5f)
                moveTo(12f, 19.5f)
                lineTo(12f, 21.5f)
                moveTo(2.5f, 12f)
                lineTo(4.5f, 12f)
                moveTo(19.5f, 12f)
                lineTo(21.5f, 12f)
                moveTo(4.9f, 4.9f)
                lineTo(6.3f, 6.3f)
                moveTo(17.7f, 17.7f)
                lineTo(19.1f, 19.1f)
                moveTo(4.9f, 19.1f)
                lineTo(6.3f, 17.7f)
                moveTo(17.7f, 6.3f)
                lineTo(19.1f, 4.9f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        Build("Moon") {
            Stroke {
                moveTo(20.2f, 14.5f)
                arcTo(8.5f, 8.5f, 0f, false, true, 9.5f, 3.8f)
                arcTo(8.5f, 8.5f, 0f, true, false, 20.2f, 14.5f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        Build("Settings") {
            Stroke(1.9f) {
                moveTo(12f, 3f)
                lineTo(19.8f, 7.5f)
                lineTo(19.8f, 16.5f)
                lineTo(12f, 21f)
                lineTo(4.2f, 16.5f)
                lineTo(4.2f, 7.5f)
                close()
                moveTo(12f, 8.6f)
                arcTo(3.4f, 3.4f, 0f, true, true, 11.99f, 8.6f)
                close()
            }
        }
    }

    val Subtitles: ImageVector by lazy {
        Build("Subtitles") {
            Stroke(1.9f) {
                moveTo(4.5f, 5.5f)
                lineTo(19.5f, 5.5f)
                quadTo(21f, 5.5f, 21f, 7f)
                lineTo(21f, 17f)
                quadTo(21f, 18.5f, 19.5f, 18.5f)
                lineTo(4.5f, 18.5f)
                quadTo(3f, 18.5f, 3f, 17f)
                lineTo(3f, 7f)
                quadTo(3f, 5.5f, 4.5f, 5.5f)
                close()
                moveTo(6.5f, 12.2f)
                lineTo(11f, 12.2f)
                moveTo(13.5f, 12.2f)
                lineTo(17.5f, 12.2f)
                moveTo(6.5f, 15.2f)
                lineTo(14f, 15.2f)
                moveTo(16.2f, 15.2f)
                lineTo(17.5f, 15.2f)
            }
        }
    }

    val VolumeOn: ImageVector by lazy {
        Build("VolumeOn") {
            Stroke(1.9f) {
                moveTo(4f, 9f)
                lineTo(8f, 9f)
                lineTo(12.8f, 5f)
                lineTo(12.8f, 19f)
                lineTo(8f, 15f)
                lineTo(4f, 15f)
                close()
                moveTo(16.2f, 9.2f)
                quadTo(18.2f, 12f, 16.2f, 14.8f)
                moveTo(18.8f, 6.8f)
                quadTo(21.8f, 12f, 18.8f, 17.2f)
            }
        }
    }

    val VolumeOff: ImageVector by lazy {
        Build("VolumeOff") {
            Stroke(1.9f) {
                moveTo(4f, 9f)
                lineTo(8f, 9f)
                lineTo(12.8f, 5f)
                lineTo(12.8f, 19f)
                lineTo(8f, 15f)
                lineTo(4f, 15f)
                close()
                moveTo(16.5f, 9.5f)
                lineTo(21.5f, 14.5f)
                moveTo(21.5f, 9.5f)
                lineTo(16.5f, 14.5f)
            }
        }
    }

    val Forward10: ImageVector by lazy {
        Build("Forward10") {
            Stroke(1.9f) {
                moveTo(12f, 5.5f)
                arcTo(7.5f, 7.5f, 0f, true, false, 19.5f, 13f)
                moveTo(9.5f, 3.2f)
                lineTo(12.4f, 5.5f)
                lineTo(9.5f, 7.8f)
            }
            Stroke(1.55f) {
                moveTo(8.4f, 11.8f)
                lineTo(9.8f, 10.6f)
                lineTo(9.8f, 16.2f)
                moveTo(13.9f, 10.6f)
                curveTo(15.3f, 10.6f, 15.8f, 11.7f, 15.8f, 13.4f)
                curveTo(15.8f, 15.1f, 15.3f, 16.2f, 13.9f, 16.2f)
                curveTo(12.5f, 16.2f, 12f, 15.1f, 12f, 13.4f)
                curveTo(12f, 11.7f, 12.5f, 10.6f, 13.9f, 10.6f)
                close()
            }
        }
    }

    val Replay10: ImageVector by lazy {
        Build("Replay10") {
            Stroke(1.9f) {
                moveTo(12f, 5.5f)
                arcTo(7.5f, 7.5f, 0f, true, true, 4.5f, 13f)
                moveTo(14.5f, 3.2f)
                lineTo(11.6f, 5.5f)
                lineTo(14.5f, 7.8f)
            }
            Stroke(1.55f) {
                moveTo(8.4f, 11.8f)
                lineTo(9.8f, 10.6f)
                lineTo(9.8f, 16.2f)
                moveTo(13.9f, 10.6f)
                curveTo(15.3f, 10.6f, 15.8f, 11.7f, 15.8f, 13.4f)
                curveTo(15.8f, 15.1f, 15.3f, 16.2f, 13.9f, 16.2f)
                curveTo(12.5f, 16.2f, 12f, 15.1f, 12f, 13.4f)
                curveTo(12f, 11.7f, 12.5f, 10.6f, 13.9f, 10.6f)
                close()
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        Build("Shuffle") {
            Stroke(1.9f) {
                moveTo(4f, 7.5f)
                lineTo(7.5f, 7.5f)
                curveTo(10.5f, 7.5f, 13.5f, 16.5f, 16.5f, 16.5f)
                lineTo(20f, 16.5f)
                moveTo(17.5f, 14f)
                lineTo(20f, 16.5f)
                lineTo(17.5f, 19f)
                moveTo(4f, 16.5f)
                lineTo(7.5f, 16.5f)
                curveTo(10.5f, 16.5f, 13.5f, 7.5f, 16.5f, 7.5f)
                lineTo(20f, 7.5f)
                moveTo(17.5f, 5f)
                lineTo(20f, 7.5f)
                lineTo(17.5f, 10f)
            }
        }
    }

    val Star: ImageVector by lazy {
        Build("Star") {
            Fill(strokeWidth = 1.4f) {
                moveTo(12f, 3.2f)
                lineTo(14.35f, 8.96f)
                lineTo(20.56f, 9.42f)
                lineTo(15.80f, 13.44f)
                lineTo(17.29f, 19.48f)
                lineTo(12f, 16.2f)
                lineTo(6.71f, 19.48f)
                lineTo(8.20f, 13.44f)
                lineTo(3.44f, 9.42f)
                lineTo(9.65f, 8.96f)
                close()
            }
        }
    }

    val Film: ImageVector by lazy {
        Build("Film") {
            Stroke(1.9f) {
                moveTo(5f, 4f)
                lineTo(19f, 4f)
                quadTo(20.5f, 4f, 20.5f, 5.5f)
                lineTo(20.5f, 18.5f)
                quadTo(20.5f, 20f, 19f, 20f)
                lineTo(5f, 20f)
                quadTo(3.5f, 20f, 3.5f, 18.5f)
                lineTo(3.5f, 5.5f)
                quadTo(3.5f, 4f, 5f, 4f)
                close()
                moveTo(7.5f, 4f)
                lineTo(7.5f, 20f)
                moveTo(16.5f, 4f)
                lineTo(16.5f, 20f)
                moveTo(3.5f, 8f)
                lineTo(7.5f, 8f)
                moveTo(3.5f, 12f)
                lineTo(20.5f, 12f)
                moveTo(3.5f, 16f)
                lineTo(7.5f, 16f)
                moveTo(16.5f, 8f)
                lineTo(20.5f, 8f)
                moveTo(16.5f, 16f)
                lineTo(20.5f, 16f)
            }
        }
    }

    val Server: ImageVector by lazy {
        Build("Server") {
            Stroke(1.9f) {
                moveTo(5f, 4.5f)
                lineTo(19f, 4.5f)
                quadTo(20.5f, 4.5f, 20.5f, 6f)
                lineTo(20.5f, 9f)
                quadTo(20.5f, 10.5f, 19f, 10.5f)
                lineTo(5f, 10.5f)
                quadTo(3.5f, 10.5f, 3.5f, 9f)
                lineTo(3.5f, 6f)
                quadTo(3.5f, 4.5f, 5f, 4.5f)
                close()
                moveTo(5f, 13.5f)
                lineTo(19f, 13.5f)
                quadTo(20.5f, 13.5f, 20.5f, 15f)
                lineTo(20.5f, 18f)
                quadTo(20.5f, 19.5f, 19f, 19.5f)
                lineTo(5f, 19.5f)
                quadTo(3.5f, 19.5f, 3.5f, 18f)
                lineTo(3.5f, 15f)
                quadTo(3.5f, 13.5f, 5f, 13.5f)
                close()
                moveTo(7.5f, 7.5f)
                lineTo(7.51f, 7.5f)
                moveTo(7.5f, 16.5f)
                lineTo(7.51f, 16.5f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        Build("Sliders") {
            Stroke(1.9f) {
                moveTo(4f, 6.5f)
                lineTo(9.5f, 6.5f)
                moveTo(13.5f, 6.5f)
                lineTo(20f, 6.5f)
                moveTo(11.5f, 4.5f)
                arcTo(2f, 2f, 0f, true, true, 11.49f, 4.5f)
                close()
                moveTo(4f, 12f)
                lineTo(14f, 12f)
                moveTo(18f, 12f)
                lineTo(20f, 12f)
                moveTo(16f, 10f)
                arcTo(2f, 2f, 0f, true, true, 15.99f, 10f)
                close()
                moveTo(4f, 17.5f)
                lineTo(6.5f, 17.5f)
                moveTo(10.5f, 17.5f)
                lineTo(20f, 17.5f)
                moveTo(8.5f, 15.5f)
                arcTo(2f, 2f, 0f, true, true, 8.49f, 15.5f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        Build("Trash") {
            Stroke(1.9f) {
                moveTo(3.5f, 6.5f)
                lineTo(20.5f, 6.5f)
                moveTo(18.5f, 6.5f)
                lineTo(18.5f, 19f)
                quadTo(18.5f, 20.5f, 17f, 20.5f)
                lineTo(7f, 20.5f)
                quadTo(5.5f, 20.5f, 5.5f, 19f)
                lineTo(5.5f, 6.5f)
                moveTo(8.5f, 6.5f)
                lineTo(8.5f, 4f)
                lineTo(15.5f, 4f)
                lineTo(15.5f, 6.5f)
                moveTo(10f, 11f)
                lineTo(10f, 16.5f)
                moveTo(14f, 11f)
                lineTo(14f, 16.5f)
            }
        }
    }

    val Logout: ImageVector by lazy {
        Build("Logout") {
            Stroke(1.9f) {
                moveTo(9.5f, 4f)
                lineTo(6f, 4f)
                quadTo(4.5f, 4f, 4.5f, 5.5f)
                lineTo(4.5f, 18.5f)
                quadTo(4.5f, 20f, 6f, 20f)
                lineTo(9.5f, 20f)
                moveTo(15.5f, 8f)
                lineTo(19.5f, 12f)
                lineTo(15.5f, 16f)
                moveTo(19.5f, 12f)
                lineTo(9.5f, 12f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        Build("Refresh") {
            Stroke(2f) {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 17.3f, 6.7f)
                moveTo(19.5f, 4.2f)
                lineTo(19.5f, 8.2f)
                lineTo(15.5f, 8.2f)
            }
        }
    }

    val Info: ImageVector by lazy {
        Build("Info") {
            Stroke(1.9f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(12f, 11f)
                lineTo(12f, 16.2f)
                moveTo(12f, 7.8f)
                lineTo(12.01f, 7.8f)
            }
        }
    }

    val Globe: ImageVector by lazy {
        Build("Globe") {
            Stroke(1.9f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(3.5f, 12f)
                lineTo(20.5f, 12f)
                moveTo(12f, 3.5f)
                curveTo(14.8f, 6.2f, 15.8f, 9f, 15.8f, 12f)
                curveTo(15.8f, 15f, 14.8f, 17.8f, 12f, 20.5f)
                curveTo(9.2f, 17.8f, 8.2f, 15f, 8.2f, 12f)
                curveTo(8.2f, 9f, 9.2f, 6.2f, 12f, 3.5f)
            }
        }
    }

    val Headphones: ImageVector by lazy {
        Build("Headphones") {
            Stroke(1.9f) {
                moveTo(4f, 15f)
                lineTo(4f, 12f)
                arcTo(8f, 8f, 0f, false, true, 20f, 12f)
                lineTo(20f, 15f)
                moveTo(4f, 14.5f)
                quadTo(4f, 13.5f, 5.2f, 13.5f)
                lineTo(6.8f, 13.5f)
                quadTo(8f, 13.5f, 8f, 14.8f)
                lineTo(8f, 18.2f)
                quadTo(8f, 19.5f, 6.8f, 19.5f)
                lineTo(5.2f, 19.5f)
                quadTo(4f, 19.5f, 4f, 18.2f)
                close()
                moveTo(16f, 14.8f)
                quadTo(16f, 13.5f, 17.2f, 13.5f)
                lineTo(18.8f, 13.5f)
                quadTo(20f, 13.5f, 20f, 14.5f)
                lineTo(20f, 18.2f)
                quadTo(20f, 19.5f, 18.8f, 19.5f)
                lineTo(17.2f, 19.5f)
                quadTo(16f, 19.5f, 16f, 18.2f)
                close()
            }
        }
    }

    val Maximize: ImageVector by lazy {
        Build("Maximize") {
            Stroke(2f) {
                moveTo(4f, 9f)
                lineTo(4f, 4.5f)
                lineTo(8.5f, 4.5f)
                moveTo(15.5f, 4.5f)
                lineTo(20f, 4.5f)
                lineTo(20f, 9f)
                moveTo(20f, 15f)
                lineTo(20f, 19.5f)
                lineTo(15.5f, 19.5f)
                moveTo(8.5f, 19.5f)
                lineTo(4f, 19.5f)
                lineTo(4f, 15f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        Build("Clock") {
            Stroke(1.9f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(12f, 7.2f)
                lineTo(12f, 12.2f)
                lineTo(15.4f, 14f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        Build("CheckCircle") {
            Stroke(1.9f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
                moveTo(8.2f, 12.2f)
                lineTo(10.8f, 14.8f)
                lineTo(15.8f, 9.5f)
            }
        }
    }

    val Alert: ImageVector by lazy {
        Build("Alert") {
            Stroke(1.9f) {
                moveTo(12f, 9f)
                lineTo(12f, 13f)
                moveTo(12f, 16.5f)
                lineTo(12.01f, 16.5f)
                moveTo(12f, 3.8f)
                lineTo(2.4f, 19.5f)
                lineTo(21.6f, 19.5f)
                close()
            }
        }
    }

    val Cast: ImageVector by lazy {
        Build("Cast") {
            Stroke(1.9f) {
                moveTo(2f, 16.2f)
                arcTo(4.8f, 4.8f, 0f, false, true, 5.8f, 20f)
                moveTo(2f, 12.2f)
                arcTo(8.8f, 8.8f, 0f, false, true, 9.8f, 20f)
                moveTo(2f, 8f)
                lineTo(2f, 6f)
                quadTo(2f, 4f, 4f, 4f)
                lineTo(20f, 4f)
                quadTo(22f, 4f, 22f, 6f)
                lineTo(22f, 18f)
                quadTo(22f, 20f, 20f, 20f)
                lineTo(14f, 20f)
                moveTo(2f, 20f)
                lineTo(2.01f, 20f)
            }
        }
    }
}
