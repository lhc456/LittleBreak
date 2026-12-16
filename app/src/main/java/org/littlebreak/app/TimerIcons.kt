package org.littlebreak.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

// Rounded line icons use the same ink and weight as the illustrations.
internal enum class Control(val path: String) {
    BELL("M10 4Q12 1 14 4 M5.5 10A6.5 6.5 0 0 1 18.5 10Q18.5 14 21 16Q22 18 19 18H5Q2 18 3 16Q5.5 14 5.5 10Z M10 21Q12 23 14 21"),
    WATCH("M10 2H14 M12 2V5 M18 7L20 5 M12 5A8.25 8.25 0 1 1 12 21.5A8.25 8.25 0 1 1 12 5Z M12 9V13L15 15"),
    PLUS("M5 12H19 M12 5V19"),
    RESET("M4 5V10H9 M4 10A8 8 0 1 1 5 16"),
    PLAY("M8 5L19 12L8 19Z"),
    PAUSE("M8 6V18 M16 6V18"),
    MORE("M5 12h.1 M12 12h.1 M19 12h.1")
}

@Composable
internal fun ControlIcon(control: Control, ink: Color, size: Dp = 24.dp) {
    val path = androidx.compose.runtime.remember(control) {
        PathParser.createPathFromPathData(control.path).asComposePath()
    }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24, pivot = Offset.Zero) {
            val width = if (control == Control.PAUSE || control == Control.MORE) 3.4f else 2.2f
            drawPath(path, ink, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (control == Control.PLAY) drawPath(path, ink)
        }
    }
}

@Composable
internal fun TimerIcon(kind: TimerKind, ink: Color, side: Dp = 36.dp) {
    Canvas(Modifier.size(side)) {
        scale(size.width / 36f, pivot = Offset.Zero) {
            val stroke = Stroke(2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Int, y: Int, xx: Int, yy: Int) = drawLine(ink,
                Offset(x.toFloat(), y.toFloat()), Offset(xx.toFloat(), yy.toFloat()),
                stroke.width, StrokeCap.Round)
            fun shape(fill: Color, path: Path) {
                drawPath(path, fill)
                drawPath(path, ink, style = stroke)
            }
            when (kind) {
                TimerKind.POMODORO -> {
                    shape(Color(0xFFFF8174), Path().apply {
                        moveTo(18f, 10f)
                        cubicTo(-2f, 3f, 0f, 34f, 18f, 31f)
                        cubicTo(36f, 34f, 38f, 3f, 18f, 10f)
                        close()
                    })
                    line(18, 10, 16, 4)
                    shape(Color(0xFF8FD18E), Path().apply {
                        moveTo(18f, 10f)
                        quadraticBezierTo(21f, 4f, 28f, 5f)
                        lineTo(23f, 10f)
                        lineTo(26f, 14f)
                        lineTo(18f, 12f)
                        lineTo(11f, 14f)
                        lineTo(13f, 10f)
                        lineTo(9f, 6f)
                        close()
                    })
                    drawCircle(Color.White, 2f, Offset(10f, 19f))
                }
                TimerKind.STOPWATCH -> {
                    line(15, 3, 21, 3)
                    line(18, 3, 18, 7)
                    line(27, 11, 30, 8)
                    drawCircle(Color(0xFF98DEBE), 12.5f, Offset(18f, 20f))
                    drawCircle(ink, 12.5f, Offset(18f, 20f), style = stroke)
                    line(18, 13, 18, 20)
                    line(18, 20, 23, 23)
                }
                TimerKind.COUNTDOWN -> {
                    shape(Color(0xFFBFB0FA), Path().apply {
                        moveTo(8f, 5f)
                        quadraticBezierTo(8f, 14f, 15f, 18f)
                        quadraticBezierTo(8f, 22f, 8f, 31f)
                        lineTo(28f, 31f)
                        quadraticBezierTo(28f, 22f, 21f, 18f)
                        quadraticBezierTo(28f, 14f, 28f, 5f)
                        close()
                    })
                    line(6, 5, 30, 5)
                    line(6, 31, 30, 31)
                    drawPath(Path().apply {
                        moveTo(12f, 28f); lineTo(18f, 23f); lineTo(24f, 28f); close()
                    }, Color.White)
                }
            }
        }
    }
}
