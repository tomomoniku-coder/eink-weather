package app.einkweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.einkweather.WeatherViewModel
import app.einkweather.model.AppStyle
import app.einkweather.model.AppTheme

/** 設定：E-inkカレンダーと同じく下から出るシート。配色、アイコンと文字、登録した地点 */
@Composable
fun SettingsSheet(vm: WeatherViewModel, onRequestLocation: () -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxH = maxHeight
        Box(
            Modifier
                .fillMaxSize()
                .background(if (p.eink) Color.Transparent else Color.Black.copy(alpha = 0.3f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.closeSettings() },
        )
        val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(min = maxH * 0.45f, max = maxH * 0.88f)
                .clip(shape)
                .background(p.bg)
                .then(if (p.sheetLine > 0.dp) Modifier.border(p.sheetLine, p.text, shape) else Modifier)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Text("設定", color = p.text, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
                SectionLabel("配色")
                Panel {
                    Choice("カラー（普通のスマホ向け）", vm.theme == AppTheme.COLOR) { vm.changeTheme(AppTheme.COLOR) }
                    Divider()
                    Choice("E-ink（白黒）", vm.theme == AppTheme.EINK) { vm.changeTheme(AppTheme.EINK) }
                }
                SectionLabel("アイコンと文字")
                Panel {
                    Choice("標準", vm.style == AppStyle.STANDARD) { vm.changeStyle(AppStyle.STANDARD) }
                    Divider()
                    Choice("シンプル", vm.style == AppStyle.SIMPLE) { vm.changeStyle(AppStyle.SIMPLE) }
                }
                SectionLabel("登録した地点")
                Panel {
                    if (vm.registered.isEmpty()) {
                        Text("登録した地点はありません", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
                    }
                    vm.registered.forEachIndexed { i, r ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color = p.text, fontSize = 14.sp)
                                Text(
                                    "${vm.catalog.prefByArea[r.c10]?.full ?: ""} ${vm.catalog.areaByCode[r.c10]?.areaName ?: ""}",
                                    color = p.sub, fontSize = 11.sp,
                                )
                            }
                            RoundIconButton(UiIcons.Trash, "${r.name}を削除", size = 36.dp) { vm.removeRegistered(r) }
                        }
                    }
                }
                PillButton("地点を追加", Modifier.fillMaxWidth().padding(top = 8.dp), icon = UiIcons.Plus) { vm.startSelect() }
                if (!vm.gpsAllowed) {
                    PillButton("現在地を使う（位置情報を許可）", Modifier.fillMaxWidth().padding(top = 8.dp), icon = UiIcons.Pin) { onRequestLocation() }
                }
                Text(
                    "データ：気象庁ホームページ（加工して作成）" + (vm.reportLabel?.let { "　$it" } ?: ""),
                    color = p.sub, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp, top = 12.dp),
                )
            }
            BottomBar {
                Spacer(Modifier.weight(1f))
                RoundIconButton(UiIcons.Close, "閉じる") { vm.closeSettings() }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp))
}

/** 設定の選択肢1行。選んでいるものは輪の中に点を入れる */
@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Box(Modifier.size(18.dp).border(1.5.dp, if (selected) p.accent else p.sub, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(9.dp).clip(CircleShape).background(p.accent))
        }
    }
}
