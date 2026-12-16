package org.littlebreak.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal val pets = listOf("奶油小猫", "薄荷小蛙", "莓果手帐", "自选色")
internal val thumbnails = listOf(
    R.drawable.thumb_0, R.drawable.thumb_1, R.drawable.thumb_2, R.drawable.thumb_3
)
private val illustrations = listOf(
    listOf(R.drawable.scene_0_0_0, R.drawable.scene_0_0_1, R.drawable.scene_0_1_0, R.drawable.scene_0_1_1),
    listOf(R.drawable.scene_1_0_0, R.drawable.scene_1_0_1, R.drawable.scene_1_1_0, R.drawable.scene_1_1_1),
    listOf(R.drawable.scene_2_0_0, R.drawable.scene_2_0_1, R.drawable.scene_2_1_0, R.drawable.scene_2_1_1)
)
internal fun scene(pet: Int, night: Boolean, active: Boolean) =
    illustrations[pet][(if (night) 2 else 0) + (if (active) 1 else 0)]

internal data class Palette(
    val paper: Color, val ink: Color, val sky: Color, val wash: Color,
    val soft: Color, val accent: Color, val on: Color, val edge: Color
)

private val day = listOf(
    Palette(Color(0xFFFFF8EB), Color(0xFF532D23), Color(0xFFFFE9C3), Color(0xFFFFDAAF),
        Color(0xFFFFEBD0), Color(0xFFFF9957), Color(0xFF431D11), Color(0xFFD97138)),
    Palette(Color(0xFFF0FBF5), Color(0xFF163F3A), Color(0xFFD6F5F4), Color(0xFFAFE9DF),
        Color(0xFFD0F0E4), Color(0xFF69D6AC), Color(0xFF0D3C35), Color(0xFF37A580)),
    Palette(Color(0xFFFFF8FB), Color(0xFF472B46), Color(0xFFEEE0FF), Color(0xFFFFDAEB),
        Color(0xFFF9E3F3), Color(0xFFFA96B5), Color(0xFF48223E), Color(0xFFB76197))
)
private val evening = listOf(
    day[0].copy(paper=Color(0xFF2B211F), ink=Color(0xFFFFE5CD), sky=Color(0xFF453035),
        wash=Color(0xFF674335), soft=Color(0xFF4C352E)),
    day[1].copy(paper=Color(0xFF132C2C), ink=Color(0xFFDDFFF4), sky=Color(0xFF18373F),
        wash=Color(0xFF28625A), soft=Color(0xFF254940)),
    day[2].copy(paper=Color(0xFF2A2034), ink=Color(0xFFFFE6F2), sky=Color(0xFF382642),
        wash=Color(0xFF654356), soft=Color(0xFF523349))
)

internal fun palette(pet: Int, night: Boolean, hue: Float?): Palette {
    val base = if (night) evening[pet] else day[pet]
    if (hue == null) return base
    val tint = Color.hsl(hue, 0.8f, 0.70f)
    return base.copy(
        sky = lerp(base.paper, tint, 0.22f),
        wash = lerp(base.paper, tint, 0.38f),
        soft = lerp(base.paper, tint, 0.17f),
        accent = tint,
        on = if (tint.luminance() > 0.179) Color.Black else Color.White,
        edge = lerp(tint, Color.Black, 0.25f)
    )
}
