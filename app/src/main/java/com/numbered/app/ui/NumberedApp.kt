package com.sutstudio.numberedapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.AppUpdate
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.player.PlayerConnection
import com.sutstudio.numberedapp.player.PlayerUi

private fun Tab.icon(): Int = when (this) {
    Tab.Telawat -> R.drawable.ic_nav_telawat
    Tab.Remaining -> R.drawable.ic_nav_remaining
    Tab.Dhikr -> R.drawable.ic_nav_dhikr
    Tab.Pulse -> R.drawable.ic_nav_pulse
    Tab.Live -> R.drawable.ic_nav_live
}

@Composable
fun NumberedApp(vm: MainViewModel, onDownload: (Telawa) -> Unit) {
    val context = LocalContext.current
    val tab by vm.tab.collectAsStateWithLifecycle()
    val telawat by vm.telawat.collectAsStateWithLifecycle()
    val dhikr by vm.dhikr.collectAsStateWithLifecycle()
    val pulse by vm.pulse.collectAsStateWithLifecycle()
    val occasions by vm.occasions.collectAsStateWithLifecycle()
    val counts by vm.counter.counts.collectAsStateWithLifecycle()
    val playerState by vm.player.state.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val scrollToTop by vm.scrollToTop.collectAsStateWithLifecycle()

    // لكل قسم موضع تمرير خاص به
    val lists: Map<Tab, LazyListState> = Tab.entries.associateWith { rememberLazyListState() }

    // الضغط على القسم الحالي مرة ثانية يرجع لأعلى القائمة
    LaunchedEffect(scrollToTop) {
        if (scrollToTop > 0) lists[tab]?.animateScrollToItem(0)
    }

    // زر الرجوع: من أي قسم إلى «تلاوات» أولًا، ثم الخروج
    BackHandler(enabled = tab != Tab.Telawat) { vm.selectTab(Tab.Telawat) }

    Scaffold(
        containerColor = NColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { Header(tab) },
        bottomBar = {
            Column {
                AnimatedVisibility(
                    visible = playerState.hasMedia,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    MiniPlayer(playerState, vm.player)
                }
                BottomBar(tab, vm::selectTab)
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Crossfade(targetState = tab, label = "tab") { t ->
                when (t) {
                    Tab.Telawat -> TelawatScreen(
                        telawat, playerState, vm.player, lists.getValue(t), vm::refreshTelawat, onDownload
                    )
                    Tab.Remaining -> RemainingScreen(occasions, lists.getValue(t))
                    Tab.Dhikr -> DhikrScreen(dhikr, counts, vm.counter, vm::refreshDhikr)
                    Tab.Pulse -> PulseScreen(pulse, lists.getValue(t), vm::refreshPulse)
                    Tab.Live -> LiveScreen(playerState, vm.player, lists.getValue(t))
                }
            }
        }
    }

    update?.let { u ->
        UpdateDialog(
            update = u,
            onUpdate = { openUrl(context, u.url); if (!u.required) vm.dismissUpdate() },
            onLater = vm::dismissUpdate
        )
    }
}

@Composable
private fun Header(tab: Tab) {
    Column(Modifier.background(NColors.Background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.numbered),
                contentDescription = "معدودات",
                modifier = Modifier.size(38.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                tab.title,
                style = MaterialTheme.typography.headlineSmall,
                color = NColors.Text
            )
        }
        HorizontalDivider(color = NColors.Border)
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = NColors.Surface, tonalElevation = 0.dp) {
        Tab.entries.forEach { t ->
            NavigationBarItem(
                selected = t == selected,
                onClick = { onSelect(t) },
                icon = { Icon(painterResource(t.icon()), contentDescription = null) },
                label = { Text(t.title, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = NColors.Background,
                    selectedTextColor = NColors.Gold,
                    indicatorColor = NColors.Gold,
                    unselectedIconColor = NColors.Muted,
                    unselectedTextColor = NColors.Muted
                )
            )
        }
    }
}

/** المشغّل المصغّر فوق الشريط السفلي، مثل تطبيقات الصوتيات. */
@Composable
private fun MiniPlayer(state: PlayerUi, player: PlayerConnection) {
    Column(Modifier.fillMaxWidth().background(NColors.SurfaceHigh)) {
        if (!state.isLive && state.durationMs > 0) {
            LinearProgressIndicator(
                progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = NColors.Gold,
                trackColor = NColors.Border,
                drawStopIndicator = {}
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    state.title,
                    color = NColors.Text,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (state.isLive) "بث مباشر" else state.subtitle,
                    color = if (state.isLive) NColors.Red else NColors.Gold,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
            if (!state.isLive) {
                IconButton(onClick = { player.seekBy(-10_000) }) {
                    Icon(painterResource(R.drawable.ic_forward), "رجوع 10 ثواني", tint = NColors.Muted)
                }
            }
            IconButton(onClick = player::toggle) {
                if (state.isBuffering) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = NColors.Gold, strokeWidth = 2.dp)
                } else {
                    Icon(
                        painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        if (state.isPlaying) "إيقاف مؤقت" else "تشغيل",
                        tint = NColors.Gold
                    )
                }
            }
            IconButton(onClick = player::stop) {
                Icon(painterResource(R.drawable.ic_close), "إغلاق المشغل", tint = NColors.Muted)
            }
        }
    }
}

@Composable
private fun UpdateDialog(update: AppUpdate, onUpdate: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!update.required) onLater() },
        containerColor = NColors.Surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "تحديث جديد متوفر",
                style = MaterialTheme.typography.titleLarge,
                color = NColors.Gold
            )
        },
        text = {
            Column {
                if (update.versionName.isNotBlank()) {
                    Text("الإصدار ${update.versionName}", color = NColors.Text, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                }
                update.notes.forEach { Text("• $it", color = NColors.Muted) }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdate,
                colors = ButtonDefaults.buttonColors(containerColor = NColors.Gold, contentColor = NColors.Background)
            ) { Text("تحديث الآن") }
        },
        dismissButton = if (update.required) null else {
            { TextButton(onClick = onLater) { Text("لاحقًا", color = NColors.Muted) } }
        }
    )
}
