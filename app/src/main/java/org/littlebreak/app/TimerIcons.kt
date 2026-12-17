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
    HABIT("M7 5H6Q3 5 3 8V18Q3 21 6 21H18Q21 21 21 18V8Q21 5 18 5H17 M8 3V7 M16 3V7 M8 14L11 17L16 11"),
    CHECK("M4 12L10 18L20 6"),
    SPORT("M3 9V15 M6 6V18 M6 12H18 M18 6V18 M21 9V15"),
    BOOK("M12 6Q8 3 2 5V19Q8 17 12 20Q16 17 22 19V5Q16 3 12 6V20"),
    WATER("M12 2C9 7 5 10 5 14A7 7 0 1 0 19 14C19 10 15 6 12 2Z M9 14Q9 16 11 17"),
    LEAF("M6 18C-1 5 14 7 20 3C21 16 16 22 6 18Z M3 21L14 11"),
    MOON("M20 15A9 9 0 0 1 9 4A9 9 0 1 0 20 15Z M17 4V9 M14.5 6.5H19.5"),
    HEART("M12 21C-8 7 7 0 12 7C17 0 32 7 12 21Z"),
    PREVIOUS("M15 5L8 12L15 19"),
    NEXT("M9 5L16 12L9 19"),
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
