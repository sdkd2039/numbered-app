package com.sutstudio.numberedapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sutstudio.numberedapp.LiveActivity
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.AppUpdate
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.player.PlayerConnection
import com.sutstudio.numberedapp.player.PlayerUi

/** شعار القسم في الشريط السفلي (نفس صور الموقع). */
private fun Tab.icon(): Int = when (this) {
    Tab.Telawat -> R.drawable.logo_telawat
    Tab.Remaining -> R.drawable.logo_remaining
    Tab.Dhikr -> R.drawable.logo_dhikr
    Tab.Pulse -> R.drawable.logo_pulse
    Tab.Live -> R.drawable.ic_nav_live_site
}

@Composable
fun NumberedApp(
    vm: MainViewModel,
    fullscreen: FullscreenController,
    onDownload: (Telawa) -> Unit,
    onDownloadImage: (String) -> Unit,
    showIntroAtStart: Boolean = true
) {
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
    val live by vm.live.collectAsStateWithLifecycle()

    // لكل قسم موضع تمرير خاص به
    val lists: Map<Tab, LazyListState> = Tab.entries.associateWith { rememberLazyListState() }

    // التنقل بين الأقسام بالسحب يمين ويسار (مثل الآيفون)، والشريط السفلي يتبعه
    val pager = rememberPagerState(initialPage = tab.ordinal) { Tab.entries.size }
    LaunchedEffect(tab) {
        if (pager.currentPage != tab.ordinal) pager.scrollToPage(tab.ordinal)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { vm.setTab(Tab.entries[it]) }
    }

    // الضغط على القسم الحالي مرة ثانية يرجع لأعلى القائمة
    LaunchedEffect(scrollToTop) {
        if (scrollToTop > 0) lists[tab]?.animateScrollToItem(0)
    }

    // مقدمة التطبيق مرة عند كل فتح
    var showIntro by rememberSaveable { mutableStateOf(showIntroAtStart && com.sutstudio.numberedapp.AppSettings.showIntro(context)) }

    // زر الرجوع: من أي قسم إلى «تلاوات» أولًا، ثم الخروج
    BackHandler(enabled = tab != Tab.Telawat) { vm.selectTab(Tab.Telawat) }
    // ملء الشاشة يُغلق أولًا (مسجّل بعد السابق فله الأولوية)
    BackHandler(enabled = fullscreen.isActive) { fullscreen.exit() }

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
        HorizontalPager(
            state = pager,
            // التنقل بين الأقسام من الشريط السفلي فقط (لمسة أو ضغط مطوّل وسحب)
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize().padding(padding),
            key = { Tab.entries[it].name }
        ) { page ->
            val t = Tab.entries[page]
            when (t) {
                Tab.Telawat -> TelawatScreen(
                    telawat, playerState, vm.player, lists.getValue(t), vm::refreshTelawat, onDownload
                )
                Tab.Remaining -> RemainingScreen(occasions, lists.getValue(t))
                Tab.Dhikr -> DhikrScreen(dhikr, counts, vm.counter, vm::refreshDhikr)
                Tab.Pulse -> PulseScreen(pulse, lists.getValue(t), vm::refreshPulse, onDownloadImage)
                Tab.Live -> LiveScreen(playerState, vm.player, lists.getValue(t), live) { ch ->
                    // البث يفتح في شاشة مشاهدة مستقلة (تعرض الصورة والصوت)
                    vm.player.pause()
                    context.startActivity(LiveActivity.intent(context, ch))
                }
            }
        }
    }

    // التلاوة المرئية بملء الشاشة (أفقي)
    if (fullscreen.videoFullscreen) {
        val mediaPlayer by vm.player.player.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VideoSurface(
                player = mediaPlayer,
                attached = true,
                onFullscreen = fullscreen::toggleVideo,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showIntro) SplashIntro(onDone = { showIntro = false })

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
        Box(
            Modifier.fillMaxWidth().height(64.dp).padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(targetState = tab, label = "logo") { t ->
                if (t == Tab.Live) {
                    LiveHeaderMark()
                } else {
                    Image(
                        painter = painterResource(t.icon()),
                        contentDescription = t.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxHeight().width(170.dp)
                    )
                }
            }
            // الإعدادات (يسار الرأس)
            val context = LocalContext.current
            IconButton(
                onClick = { context.startActivity(android.content.Intent(context, com.sutstudio.numberedapp.SettingsActivity::class.java)) },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(painterResource(com.sutstudio.numberedapp.R.drawable.ic_settings), "الإعدادات", tint = NColors.Muted, modifier = Modifier.size(22.dp))
            }
        }
        HorizontalDivider(color = NColors.Border)
    }
}

/** رأس قسم البث: أيقونة البث الحمراء يمينًا وكلمة «بث مباشر» يسارًا، بحجم صغير مكان الشعار. */
@Composable
private fun LiveHeaderMark() {
    Row(
        Modifier.fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedLiveIcon(28.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            "بث مباشر",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = NColors.Text,
            maxLines = 1
        )
    }
}

/**
 * الشريط السفلي: لمسة تفتح القسم، أو ضغط مطوّل ثم سحب الإصبع بين الأقسام (مثل الآيفون).
 */
@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(NColors.Surface)) {
        HorizontalDivider(color = NColors.Border)
        PressDragSelector(
            count = Tab.entries.size,
            selected = selected.ordinal,
            onSelect = { onSelect(Tab.entries[it]) },
            indicatorColor = NColors.Gold.copy(alpha = 0.14f),
            activeIndicatorColor = NColors.Gold.copy(alpha = 0.28f),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(74.dp)
        ) { i, highlighted ->
            val t = Tab.entries[i]
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (t == Tab.Live) {
                    AnimatedLiveIcon(30.dp)
                } else {
                    Image(
                        painter = painterResource(t.icon()),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    t.title,
                    maxLines = 1,
                    color = if (highlighted) NColors.Gold else NColors.Muted,
                    fontWeight = if (highlighted) FontWeight.Bold else null,
                    style = MaterialTheme.typography.labelMedium
                )
            }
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
                IconButton(onClick = { player.seekBy(10_000) }) {
                    Icon(painterResource(R.drawable.ic_forward), "تقديم 10 ثواني", tint = NColors.Muted)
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
