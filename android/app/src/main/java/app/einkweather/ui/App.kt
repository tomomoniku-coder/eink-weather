package app.einkweather.ui

import android.Manifest
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.einkweather.WeatherViewModel

@Composable
fun App(vm: WeatherViewModel) {
    val p = remember(vm.theme, vm.style) { palette(vm.theme, vm.style) }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        window.statusBarColor = p.card.toArgb()
        window.navigationBarColor = p.card.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }
    val ctx = LocalContext.current
    LaunchedEffect(vm.toast) {
        vm.toast?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onLocationPermissionResult() }
    LaunchedEffect(Unit) { if (!vm.gpsAllowed) launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
    BackHandler(enabled = vm.settingsOpen || vm.showingNational || vm.temp != null) { vm.back() }

    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = lightColorScheme(primary = p.accent)) {
            CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = p.font, color = p.text)) {
                Box(Modifier.fillMaxSize().background(p.card).safeDrawingPadding()) {
                    Column(Modifier.fillMaxSize()) {
                        if (vm.showingNational) NationalScreen(vm, Modifier.weight(1f)) else LocalScreen(vm, Modifier.weight(1f))
                        BottomBar {
                            RoundIconButton(UiIcons.Settings, "設定") { vm.openSettings() }
                            Gap()
                            // 押したときに切り替わる先のアイコン：地点を表示中は北海道（全国へ）、全国を表示中はピン（地点へ）
                            if (vm.showingNational) {
                                RoundIconButton(UiIcons.Pin, "地点の天気に切り替える", enabled = !vm.select) { vm.toggle() }
                            } else {
                                RoundIconButton(UiIcons.Hokkaido, "全国の天気に切り替える") { vm.toggle() }
                            }
                            Spacer(Modifier.weight(1f))
                            RoundIconButton(UiIcons.Prev, "前へ", enabled = vm.canPrev) { vm.prev() }
                            Gap()
                            RoundIconButton(UiIcons.Next, "次へ", enabled = vm.canNext) { vm.next() }
                            Spacer(Modifier.width(24.dp))
                            RoundIconButton(UiIcons.Refresh, "更新") { vm.refresh() }
                        }
                    }
                    if (vm.settingsOpen) SettingsSheet(vm) { launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                }
            }
        }
    }
}
