package com.sutstudio.numberedtv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.player.PlayerUi
import kotlinx.coroutines.delay

private fun Tab.icon(): Int = when (this) {
    Tab.Telawat -> R.drawable.ic_nav_telawat
    Tab.Remaining -> R.drawable.ic_nav_remaining
    Tab.Dhikr -> R.drawable.ic_nav_dhikr
    Tab.Pulse -> R.drawable.ic_nav_pulse
    Tab.Live -> R.drawable.ic_nav_live
}

/** شعار القسم الملوّن من الموقع، إن نُزّل وقت البناء (scripts/fetch-site-assets.sh). */
private fun Tab.logoName(): String? = when (this) {
    Tab.Telawat -> "logo_telawat"
    Tab.Remaining -> "logo_remaining"
    Tab.Dhikr -> "logo_dhikr"
    Tab.Pulse -> "logo_pulse"
    Tab.Live -> null
}

@Composable
fun TvApp(
    vm: TvViewModel,
    onExit: () -> Unit,
    onYouTube: (channels: List<LiveChannel>, index: Int) -> Unit
) {
    // مواضع التمرير تبقى محفوظة أثناء فتح المشغّل أو أي شاشة كاملة
    val lists: Map<Tab, LazyListState> = Tab.entries.associateWith { rememberLazyListState() }
    var qr by remember { mutableStateOf<QrContent?>(null) }
    val showQr: (QrContent) -> Unit = { qr = it }

    LaunchedEffect(vm.pendingChannel) {
        vm.pendingChannel?.let { (channels, index) ->
            vm.channelOpened()
            onYouTube(channels, index)
        }
    }

    Box(Modifier.fillMaxSize().background(NColors.Background)) {
        if (vm.showIntro) {
            // تخطيها بالريموت في MainActivity.dispatchKeyEvent
            Intro(vm::introDone)
        } else {
            val overlay = vm.overlay
            BackHandler(enabled = overlay != null) { vm.closeOverlay() }
            when (overlay) {
                null -> MainScreen(vm, lists, onExit, onYouTube, showQr)
                Overlay.Player -> PlayerScreen(vm)
                Overlay.Search -> SearchScreen(vm)
                Overlay.Settings -> SettingsScreen(vm)
                Overlay.Privacy -> PrivacyScreen()
                is Overlay.Post -> PostScreen(vm, overlay.number, showQr)
                is Overlay.Countdown -> CountdownScreen(vm, overlay.millis)
            }
        }
        qr?.let { QrDialog(it) { qr = null } }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MainScreen(
    vm: TvViewModel,
    lists: Map<Tab, LazyListState>,
    onExit: () -> Unit,
    onYouTube: (List<LiveChannel>, Int) -> Unit,
    onQr: (QrContent) -> Unit
) {
    val context = LocalContext.current
    val tab = vm.tab
    val playerState by vm.player.summary.collectAsStateWithLifecycle(vm.player.state.value)
    val tabFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    var sidebarFocused by remember { mutableStateOf(false) }
    var exitArmedAt by remember { mutableLongStateOf(0L) }

    // المرور السريع على القائمة لا يبني كل قسم يمر عليه، بل القسم الذي توقفنا عنده
    var shownTab by remember { mutableStateOf(tab) }
    LaunchedEffect(tab) {
        if (!vm.focusMemory.getValue(tab).pending) delay(90)
        shownTab = tab
    }

    // التركيز عند الظهور: البطاقة التي رجعنا منها، وإلا القسم الحالي في القائمة
    val memory = vm.focusMemory.getValue(tab)
    val restoring = remember { memory.pending || vm.sidebarFocus.pending }
    LaunchedEffect(Unit) {
        if (!restoring) tabFocus.getValue(vm.tab).tryFocus()
    }
    LaunchedEffect(tab, memory.pending) {
        if (memory.pending) {
            delay(400)
            // العنصر لم يعد موجودًا
            if (memory.pending) {
                memory.pending = false
                tabFocus.getValue(tab).tryFocus()
            }
        }
    }

    LaunchedEffect(vm.sidebarFocus.pending) {
        if (vm.sidebarFocus.pending) {
            delay(400)
            if (vm.sidebarFocus.pending) {
                vm.sidebarFocus.pending = false
                tabFocus.getValue(vm.tab).tryFocus()
            }
        }
    }

    // الرجوع: من المحتوى إلى القائمة، ثم إلى «تلاوات»، ثم ضغطتان للخروج
    BackHandler {
        val now = System.currentTimeMillis()
        when {
            !sidebarFocused -> tabFocus.getValue(tab).tryFocus()
            tab != Tab.Telawat -> {
                vm.selectTab(Tab.Telawat)
                tabFocus.getValue(Tab.Telawat).tryFocus()
            }
            now - exitArmedAt < 2_500 -> onExit()
            else -> {
                exitArmedAt = now
                Toast.makeText(context, "اضغط رجوع مرة أخرى للخروج", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Row(Modifier.fillMaxSize()) {
        // ---------- القائمة الجانبية ----------
        Column(
            Modifier
                .width(256.dp)
                .fillMaxHeight()
                .background(NColors.Surface.copy(alpha = 0.6f))
                .onFocusChanged { sidebarFocused = it.hasFocus }
                // الدخول من المحتوى يقف دائمًا على القسم المفتوح، فلا يتبدل القسم بالخطأ
                .focusProperties { enter = {
                        if (vm.sidebarFocus.restoring) FocusRequester.Default else tabFocus.getValue(vm.tab)
                    } }
                .focusGroup()
                .padding(start = 36.dp, end = 22.dp, top = 26.dp, bottom = 24.dp)
        ) {
            AsyncImage(
                R.drawable.tv_logo,
                "معدودات",
                Modifier.fillMaxWidth().height(56.dp),
                contentScale = ContentScale.Fit
            )
            // تتقارب قليلًا فقط عندما تظهر بطاقة «قيد التشغيل»
            val gap by animateDpAsState(if (playerState.hasMedia) 10.dp else 18.dp, label = "gap")
            Spacer(Modifier.height(gap + 8.dp))
            Tab.entries.forEach { t ->
                SidebarItem(
                    tab = t,
                    selected = t == tab,
                    modifier = Modifier
                        .focusRequester(tabFocus.getValue(t))
                        .onFocusChanged { if (it.isFocused) vm.selectTab(t) },
                    onClick = {
                        vm.selectTab(t)
                        if (shownTab == t) contentFocus.tryFocus() else shownTab = t
                    }
                )
                Spacer(Modifier.height(gap))
            }
            Spacer(Modifier.weight(1f))
            if (playerState.hasMedia) {
                NowPlayingCard(playerState, Modifier.remembersFocus(vm.sidebarFocus, "playing")) {
                    vm.open(Overlay.Player, fromSidebar = true)
                }
                Spacer(Modifier.height(10.dp))
            }
            TvButton(
                "الإعدادات",
                { vm.open(Overlay.Settings, fromSidebar = true) },
                Modifier.fillMaxWidth().remembersFocus(vm.sidebarFocus, "settings"),
                icon = R.drawable.ic_settings
            )
        }

        // ---------- المحتوى ----------
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRequester(contentFocus)
                .focusGroup()
        ) {
            val list = lists.getValue(shownTab)
            when (shownTab) {
                Tab.Telawat -> TelawatScreen(vm, playerState, list)
                Tab.Remaining -> RemainingScreen(vm, list)
                Tab.Dhikr -> DhikrScreen(vm, onQr)
                Tab.Pulse -> PulseScreen(vm, list)
                Tab.Live -> LiveScreen(vm, playerState, list, onYouTube)
            }
        }
    }
}

@Composable
private fun SidebarItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val logo = remember(tab) { tab.logoName()?.let { optionalResource(context, it, "drawable") } ?: 0 }
    TvSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp),
        selected = selected,
        shape = RoundedCornerShape(14.dp),
        container = if (selected) NColors.Gold.copy(alpha = 0.16f) else Color.Transparent,
        focusedContainer = NColors.Gold,
        contentAlignment = Alignment.CenterStart
    ) { focused ->
        val tint = when {
            focused -> NColors.Background
            selected -> NColors.Gold
            else -> NColors.Muted
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            // خلفية داكنة خلف الشعار حتى لا يختفي الشعار الأبيض فوق اللون الذهبي
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused && (logo != 0 || tab == Tab.Live)) NColors.Background else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                if (tab == Tab.Live) AnimatedLiveIcon(30.dp)
                else if (logo != 0) AsyncImage(logo, null, Modifier.size(32.dp), contentScale = ContentScale.Fit)
                else Icon(painterResource(tab.icon()), null, Modifier.size(24.dp), tint = tint)
            }
            Spacer(Modifier.width(14.dp))
            Text(tab.title, color = tint, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** ما يعمل الآن؛ الضغط يفتح المشغّل بكل أدوات التحكم. */
@Composable
private fun NowPlayingCard(state: PlayerUi, modifier: Modifier, onClick: () -> Unit) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        selected = true,
        container = NColors.SurfaceHigh,
        contentAlignment = Alignment.CenterStart
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                null,
                Modifier.size(24.dp),
                tint = NColors.Gold
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.wantsToPlay) "قيد التشغيل" else "متوقف مؤقتًا",
                    color = NColors.Gold,
                    fontSize = 11.sp
                )
                Text(
                    state.title,
                    color = NColors.Text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** المقدمة: شعار الموقع المتحرك إن كان مضمّنًا، وإلا شعار معدودات بحركة ظهور. */
@Composable
private fun Intro(onDone: () -> Unit) {
    val context = LocalContext.current
    val gif = remember { optionalResource(context, "splash_intro", "raw") }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(900))
        delay(if (gif != 0) 4_600L else 1_100L)
        onDone()
    }
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            if (gif != 0) gif else R.drawable.tv_logo,
            "معدودات",
            (if (gif != 0) Modifier.fillMaxSize() else Modifier.width(360.dp).clip(RoundedCornerShape(1.dp)))
                .graphicsLayer {
                    alpha = appear.value
                    val s = if (gif != 0) 1f else 0.92f + 0.08f * appear.value
                    scaleX = s
                    scaleY = s
                },
            contentScale = ContentScale.Fit
        )
    }
}
