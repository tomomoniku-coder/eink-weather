package app.einkweather.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.einkweather.data.WxIcons
import app.einkweather.model.WxKind

// アイコンの形は IconSpec.kt にまとめてあり、ここではアプリの画面に出すための ImageVector にする

object UiIcons {
    val Refresh = UiSpecs.Refresh.toImageVector()
    val Prev = UiSpecs.Prev.toImageVector()
    val Next = UiSpecs.Next.toImageVector()
    val Settings = UiSpecs.Settings.toImageVector()
    val Close = UiSpecs.Close.toImageVector()
    val Trash = UiSpecs.Trash.toImageVector()
    val Plus = UiSpecs.Plus.toImageVector()
    val Pin = UiSpecs.Pin.toImageVector()
    val Thermo = UiSpecs.Thermo.toImageVector()
    val Drop = UiSpecs.Drop.toImageVector()
    val Hokkaido = UiSpecs.Hokkaido.toImageVector()
    val Later = UiSpecs.Later.toImageVector()
    val Sometimes = UiSpecs.Sometimes.toImageVector()
}

@Composable
fun UiIcon(v: ImageVector, size: Dp = 22.dp, tint: Color = LocalPalette.current.onTonal) {
    Icon(v, contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

@Composable
fun WxKindIcon(kind: WxKind, size: Dp) {
    val p = LocalPalette.current
    val v = remember(kind, p) { weatherSpec(kind, p).toImageVector() }
    Image(rememberVectorPainter(v), contentDescription = null, modifier = Modifier.size(size))
}

/** 天気コードのアイコン。「晴後曇」のような2つの天気は、矢印（後）か斜線（時々・一時）でつなぐ */
@Composable
fun WxIcon(icons: WxIcons, size: Dp) {
    if (icons.second == null) {
        WxKindIcon(icons.first, size)
        return
    }
    val p = LocalPalette.current
    val small = size * 0.7f
    Row(verticalAlignment = Alignment.CenterVertically) {
        WxKindIcon(icons.first, small)
        Spacer(Modifier.width(1.dp))
        Icon(
            if (icons.later) UiIcons.Later else UiIcons.Sometimes,
            contentDescription = null, tint = p.text,
            modifier = Modifier.size((size.value * 0.22f).coerceAtLeast(8f).dp),
        )
        Spacer(Modifier.width(1.dp))
        WxKindIcon(icons.second, small)
    }
}
