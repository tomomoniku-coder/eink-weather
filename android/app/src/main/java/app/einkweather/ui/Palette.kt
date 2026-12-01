package app.einkweather.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.einkweather.model.AppStyle
import app.einkweather.model.AppTheme

/**
 * 画面の色・線・文字。配色（カラー／E-ink）はE-inkカレンダーの Palette.kt と同じ値。
 * アイコンと文字が「シンプル」のときは、文字とアイコンを色なしの濃いグレーにし、縦長の書体と細い線のアイコンを使う
 */
@Immutable
data class Palette(
    val eink: Boolean,
    val simple: Boolean,
    val bg: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    /** 予想気温がなく、最高と最低の中間の値を入れた気温 */
    val mid: Color,
    val rule: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val tonal: Color,
    val onTonal: Color,
    val hi: Color,
    val lo: Color,
    val sunday: Color,
    val saturday: Color,
    val sunFill: Color,
    val sunLine: Color,
    val cloudFill: Color,
    val cloudLine: Color,
    val rain: Color,
    /** 雨の傘の布の色 */
    val umbrellaFill: Color,
    val snow: Color,
    val tileSun: Color,
    val tileCloud: Color,
    val tileRain: Color,
    val tileSnow: Color,
    val buttonLine: Dp,
    val sheetLine: Dp,
    val todayLine: Dp,
    val cardRadius: Dp,
    val panelRadius: Dp,
    val font: FontFamily,
    val fontLight: FontFamily,
)

private val Condensed = FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)))
private val CondensedLight = FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed-light", android.graphics.Typeface.NORMAL)))
private val Light = FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)))

private val Gray = Color(0xFF4A4A4A)

fun palette(theme: AppTheme, style: AppStyle): Palette {
    val base = if (theme == AppTheme.EINK) {
        Palette(
            eink = true, simple = false,
            bg = Color.White, card = Color.White, text = Color.Black, sub = Color(0xFF555555), mid = Color(0xFF777777),
            rule = Color.Black, border = Color.Black, accent = Color.Black, onAccent = Color.White,
            tonal = Color.White, onTonal = Color.Black,
            hi = Color.Black, lo = Color.Black, sunday = Color.Black, saturday = Color.Black,
            sunFill = Color.Transparent, sunLine = Color.Black, cloudFill = Color.White, cloudLine = Color.Black,
            rain = Color.Black, umbrellaFill = Color.White, snow = Color.Black,
            tileSun = Color.White, tileCloud = Color.White, tileRain = Color.White, tileSnow = Color.White,
            buttonLine = 1.dp, sheetLine = 1.5.dp, todayLine = 3.dp, cardRadius = 6.dp, panelRadius = 8.dp,
            font = FontFamily.Default, fontLight = Light,
        )
    } else {
        Palette(
            eink = false, simple = false,
            bg = Color(0xFFF4F5F7), card = Color.White, text = Color(0xFF1C1F24), sub = Color(0xFF5F6670), mid = Color(0xFF8A919B),
            rule = Color(0xFFE6E9ED), border = Color(0xFFCDD3DB), accent = Color(0xFF1F6FEB), onAccent = Color.White,
            tonal = Color(0xFFE8DEF8), onTonal = Color(0xFF1D192B),
            hi = Color(0xFFD64545), lo = Color(0xFF1F6FEB), sunday = Color(0xFFD64545), saturday = Color(0xFF1F6FEB),
            sunFill = Color(0xFFF7B23B), sunLine = Color(0xFFE08A00), cloudFill = Color(0xFFD3D9E0), cloudLine = Color(0xFF8A94A0),
            rain = Color(0xFF1F6FEB), umbrellaFill = Color(0xFFA9C8FA), snow = Color(0xFF6CB6F0),
            tileSun = Color(0xFFFFEFC7), tileCloud = Color(0xFFEDEFF2), tileRain = Color(0xFFDCE8FD), tileSnow = Color(0xFFE6F3FC),
            buttonLine = 0.dp, sheetLine = 0.dp, todayLine = 2.dp, cardRadius = 12.dp, panelRadius = 12.dp,
            font = FontFamily.Default, fontLight = Light,
        )
    }
    if (style == AppStyle.STANDARD) return base
    return base.copy(
        simple = true,
        text = Gray, sub = Color(0xFF7A7A7A), mid = Color(0xFFA0A0A0), accent = Gray, onTonal = Gray,
        hi = Gray, lo = Gray, sunday = Gray, saturday = Gray,
        sunFill = Color.Transparent, sunLine = Gray, cloudFill = Color.Transparent, cloudLine = Gray, rain = Gray, umbrellaFill = Color.Transparent, snow = Gray,
        tileSun = base.card, tileCloud = base.card, tileRain = base.card, tileSnow = base.card,
        rule = if (base.eink) Gray else base.rule, border = if (base.eink) Gray else base.border,
        font = Condensed, fontLight = CondensedLight,
    )
}

val LocalPalette = staticCompositionLocalOf { palette(AppTheme.EINK, AppStyle.SIMPLE) }
