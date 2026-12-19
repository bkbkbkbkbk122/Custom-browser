package com.loxry.browser.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.data.EngineType
import com.loxry.browser.data.ThemeMode
import com.loxry.browser.search.SearchEngines
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.components.BrandMark
import com.loxry.browser.ui.components.WallpaperBackground
import com.loxry.browser.ui.theme.LocalLoxry

@Composable
fun Onboarding(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    var step by remember { mutableIntStateOf(0) }
    val bridge = LocalBridge.current
    val x = LocalLoxry.current
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        WallpaperBackground("aurora")
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(5) { i ->
                    Box(Modifier.padding(3.dp).height(4.dp).width(if (i == step) 28.dp else 12.dp).clip(CircleShape)
                        .background(if (i <= step) Color.White else Color.White.copy(alpha = 0.25f)))
                }
            }
            AnimatedContent(step, transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() }, label = "onboarding", modifier = Modifier.weight(1f)) { st ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    when (st) {
                        0 -> {
                            val pulse = rememberInfiniteTransition(label = "pulse")
                            val sc by pulse.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
                            BrandMark(112.dp, Modifier.scale(sc))
                            Spacer(Modifier.height(28.dp))
                            Title("Welcome to Loxry")
                            Body("A fast, private browser with two engines, built-in ad blocking and a homepage that's all yours.")
                        }
                        1 -> {
                            Title("Choose your engine")
                            Body("Loxry has two engines built in. You can switch any time, even per tab.")
                            Spacer(Modifier.height(16.dp))
                            Option("Chromium — like Chrome & Brave, best site compatibility", s.engine == EngineType.CHROMIUM) { vm.set(K.engine, EngineType.CHROMIUM.name) }
                            Option("Gecko — Firefox's engine, supports extensions", s.engine == EngineType.GECKO) { vm.set(K.engine, EngineType.GECKO.name) }
                        }
                        2 -> {
                            Title("Pick your search engine")
                            Spacer(Modifier.height(16.dp))
                            SearchEngines.builtIn.forEach { e ->
                                Option(e.name, s.searchEngine == e.id) { vm.set(K.searchEngine, e.id) }
                            }
                        }
                        3 -> {
                            Title("Loxry Shield")
                            Body("Choose how hard Loxry blocks ads and trackers. You can change this any time.")
                            Spacer(Modifier.height(16.dp))
                            Option("Standard — blocks ads and trackers, keeps sites working", s.shieldLevel == ShieldLevel.STANDARD) { vm.set(K.shieldLevel, ShieldLevel.STANDARD.name) }
                            Option("Aggressive — stricter, may break some sites", s.shieldLevel == ShieldLevel.AGGRESSIVE) { vm.set(K.shieldLevel, ShieldLevel.AGGRESSIVE.name) }
                        }
                        else -> {
                            Title("Make it yours")
                            Spacer(Modifier.height(16.dp))
                            Option("Follow system theme", s.theme == ThemeMode.SYSTEM) { vm.set(K.theme, ThemeMode.SYSTEM.name) }
                            Option("OLED black", s.theme == ThemeMode.OLED) { vm.set(K.theme, ThemeMode.OLED.name) }
                            Option("Light", s.theme == ThemeMode.LIGHT) { vm.set(K.theme, ThemeMode.LIGHT.name) }
                            Spacer(Modifier.height(12.dp))
                            if (bridge != null && !bridge.isDefaultBrowser()) {
                                TextButton(onClick = { bridge.requestDefaultBrowser() }) { Text("Set Loxry as default browser", color = Color.White) }
                            }
                        }
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(x.brand)
                    .clickable { if (step < 4) step++ else vm.set(K.onboardingDone, true) },
                contentAlignment = Alignment.Center,
            ) { Text(if (step < 4) "Continue" else "Start browsing", color = Color.White, style = MaterialTheme.typography.titleMedium) }
            if (step < 4) TextButton(onClick = { vm.set(K.onboardingDone, true) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Skip", color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun Title(t: String) = Text(t, style = MaterialTheme.typography.headlineMedium, color = Color.White, textAlign = TextAlign.Center)

@Composable
private fun Body(t: String) = Text(t, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).border(2.dp, Color.White, CircleShape).padding(4.dp).clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.bodyLarge)
    }
}
