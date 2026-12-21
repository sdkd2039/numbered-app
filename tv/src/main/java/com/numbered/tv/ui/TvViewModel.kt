package com.sutstudio.numberedtv.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.ContentRepository
import com.sutstudio.numberedapp.data.Dhikr
import com.sutstudio.numberedapp.data.DhikrCounter
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedapp.data.LiveLineup
import com.sutstudio.numberedapp.data.LiveResolver
import com.sutstudio.numberedapp.data.Occasion
import com.sutstudio.numberedapp.data.PulsePost
import com.sutstudio.numberedapp.data.RadioStation
import com.sutstudio.numberedapp.data.Section
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedtv.TvSettings
import com.sutstudio.numberedtv.channels.HomeChannels
import com.sutstudio.numberedtv.player.MediaKind
import com.sutstudio.numberedtv.player.PlayItem
import com.sutstudio.numberedtv.player.TvPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class Tab(val title: String) {
    Telawat("تلاوات"),
    Remaining("المتبقي"),
    Dhikr("الذكر"),
    Pulse("نبض العدة"),
    Live("بث مباشر")
}

/** شاشة كاملة فوق الأقسام. زر الرجوع يغلقها. */
sealed interface Overlay {
    data object Player : Overlay
    data object Search : Overlay
    data object Settings : Overlay
    data object Privacy : Overlay
    data class Post(val number: Int) : Overlay
    data class Countdown(val millis: Long) : Overlay
}

class TvViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ContentRepository(app)
    private val liveResolver = LiveResolver(app)
    val counter = DhikrCounter(app)
    val player = TvPlayer(app)

    private val _telawat = MutableStateFlow(Section<Telawa>(loading = true))
    val telawat: StateFlow<Section<Telawa>> = _telawat.asStateFlow()

    private val _dhikr = MutableStateFlow(Section<Dhikr>(loading = true))
    val dhikr: StateFlow<Section<Dhikr>> = _dhikr.asStateFlow()

    private val _pulse = MutableStateFlow(Section<PulsePost>(loading = true))
    val pulse: StateFlow<Section<PulsePost>> = _pulse.asStateFlow()

    private val _occasions = MutableStateFlow<List<Occasion>>(emptyList())
    val occasions: StateFlow<List<Occasion>> = _occasions.asStateFlow()

    private val _live = MutableStateFlow(Config.defaultLineup)
    val live: StateFlow<LiveLineup> = _live.asStateFlow()

    // ---------- حالة التنقل ----------

    var tab by mutableStateOf(Tab.Telawat)
        private set

    /** الشاشات المفتوحة فوق القسم بالترتيب (مثلًا: بحث ← مشغّل). */
    private var overlays by mutableStateOf<List<Overlay>>(emptyList())
    val overlay: Overlay? get() = overlays.lastOrNull()
    var showIntro by mutableStateOf(TvSettings.intro)
        private set
    var dhikrCategory by mutableStateOf(defaultCategory())

    var searchQuery by mutableStateOf("")

    /** آخر بطاقة كان عليها التركيز في كل قسم. */
    val focusMemory: Map<Tab, FocusMemory> = Tab.entries.associateWith { FocusMemory() }
    val searchFocus = FocusMemory()

    /** الأزرار السفلية في القائمة: «قيد التشغيل» و«الإعدادات». */
    val sidebarFocus = FocusMemory()
    private var openedFromSidebar = false
    val settingsFocus = FocusMemory()

    /** قناة يوتيوب مطلوبة من بطاقة الشاشة الرئيسية؛ تفتحها الواجهة ثم تصفّرها. */
    var pendingChannel by mutableStateOf<Pair<List<LiveChannel>, Int>?>(null)
        private set

    fun channelOpened() {
        pendingChannel = null
    }

    private var lastLiveCheck = 0L
    private var lastRefresh = 0L

    init {
        player.connect()
        viewModelScope.launch { _occasions.value = repo.occasions() }
        viewModelScope.launch {
            _live.value = withContext(Dispatchers.IO) { liveResolver.cachedLineup() }
            while (true) {
                refreshLive()
                delay(15 * 60_000L)
            }
        }
        refreshAll()
        scheduleMidnightReset()
    }

    fun selectTab(t: Tab) {
        if (tab == t) return
        tab = t
        if (t == Tab.Live && System.currentTimeMillis() - lastLiveCheck > 2 * 60_000L) {
            viewModelScope.launch { refreshLive() }
        }
    }

    fun open(o: Overlay, fromSidebar: Boolean = false) {
        if (overlays.isEmpty()) openedFromSidebar = fromSidebar
        if (overlay != o) overlays = overlays + o
    }

    fun closeOverlay() {
        overlays = overlays.dropLast(1)
        // نرجع إلى البطاقة نفسها التي فتحنا منها
        val memory = when {
            overlay == Overlay.Search -> searchFocus
            overlay == Overlay.Settings -> settingsFocus
            openedFromSidebar -> sidebarFocus
            else -> focusMemory.getValue(tab)
        }
        memory.pending = true
    }

    fun introDone() {
        showIntro = false
    }

    /** بطاقات «معدودات» في الشاشة الرئيسية لـ Android TV. */
    fun openDeepLink(type: String, id: String) {
        when (type) {
            HomeChannels.CONTENT_TYPE_DHIKR -> {
                selectTab(Tab.Dhikr)
                if (id in Config.dhikrCategories) dhikrCategory = id
                overlays = emptyList()
                focusMemory.getValue(Tab.Dhikr).apply {
                    key = DHIKR_COUNTER
                    pending = true
                }
            }
            HomeChannels.CONTENT_TYPE_REMAINING -> {
                selectTab(Tab.Remaining)
                openedFromSidebar = false
                overlays = listOfNotNull(id.substringBefore(':').toLongOrNull()?.let { Overlay.Countdown(it) })
            }
            HomeChannels.CONTENT_TYPE_LIVE -> {
                selectTab(Tab.Live)
                openedFromSidebar = false
                overlays = emptyList()
                viewModelScope.launch { startLive(id) }
            }
            else -> return
        }
        showIntro = false
    }

    // ---------- التشغيل ----------

    fun playTelawa(list: List<Telawa>, t: Telawa) {
        player.play(list.map { PlayItem(it.id, it.title, it.reader, it.url) }, list.indexOf(t))
        open(Overlay.Player)
    }

    /** بطاقة «البث المباشر» في الشاشة الرئيسية: تشغيل فوري بالرابط الموجود في الورقة. */
    private suspend fun startLive(id: String) {
        val lineup = withContext(Dispatchers.IO) { liveResolver.cachedLineup() }
        val name = id.substringAfter(':')
        val memory = focusMemory.getValue(Tab.Live)
        if (id.startsWith(HomeChannels.LIVE_RADIO)) {
            val s = lineup.radios.firstOrNull { it.name == name } ?: return
            memory.key = "radio:" + s.url
            player.play(radioItems(lineup.radios), lineup.radios.indexOf(s))
            open(Overlay.Player)
        } else {
            val index = lineup.channels.indexOfFirst { it.name == name }
            if (index < 0) return
            memory.key = "ch:$name"
            player.pause()
            pendingChannel = lineup.channels to index
        }
    }

    private fun radioItems(radios: List<RadioStation>) = radios.map {
        PlayItem(MediaKind.Radio.prefix + it.url, it.name, "بث مباشر", it.url, it.logo.ifBlank { null })
    }

    fun playRadio(s: RadioStation) {
        val radios = _live.value.radios
        val id = MediaKind.Radio.prefix + s.url
        val state = player.state.value
        if (state.mediaId == id && state.wantsToPlay && state.error == null) {
            player.pause()
            return
        }
        player.play(radioItems(radios), radios.indexOf(s))
    }

    // ---------- التحديث ----------

    fun refreshAll() {
        lastRefresh = System.currentTimeMillis()
        refreshTelawat()
        refreshDhikr()
        refreshPulse()
    }

    /** التلفزيون يبقى مفتوحًا أيامًا: نحدّث المحتوى عند الرجوع بعد نصف ساعة. */
    fun onResume() {
        counter.resetIfNewDay()
        if (System.currentTimeMillis() - lastRefresh > 30 * 60_000L) refreshAll()
    }

    private suspend fun refreshLive() {
        lastLiveCheck = System.currentTimeMillis()
        val fresh = liveResolver.refresh(_live.value)
        if (fresh != _live.value) {
            _live.value = fresh
            // إذاعة أو قناة جديدة في الورقة: نحدّث بطاقات الشاشة الرئيسية
            HomeChannels.scheduleSync(getApplication())
        }
    }

    fun refreshTelawat() = viewModelScope.launch {
        if (_telawat.value.items.isEmpty()) {
            repo.cachedTelawat()?.let { _telawat.value = Section(it, loading = true, fromCache = true) }
        }
        _telawat.value = _telawat.value.copy(loading = true, error = null)
        _telawat.value = try {
            Section(repo.fetchTelawat())
        } catch (_: Exception) {
            _telawat.value.copy(loading = false, error = OFFLINE)
        }
    }

    fun refreshDhikr() = viewModelScope.launch {
        if (_dhikr.value.items.isEmpty()) {
            _dhikr.value = Section(repo.cachedDhikr(), loading = true, fromCache = true)
        }
        _dhikr.value = try {
            val fresh = repo.fetchDhikr()
            if (fresh.isEmpty()) _dhikr.value.copy(loading = false) else Section(fresh)
        } catch (_: Exception) {
            _dhikr.value.copy(loading = false, error = if (_dhikr.value.items.isEmpty()) OFFLINE else null)
        }
    }

    fun refreshPulse() = viewModelScope.launch {
        if (_pulse.value.items.isEmpty()) {
            repo.cachedPulse()?.let { _pulse.value = Section(it, loading = true, fromCache = true) }
        }
        _pulse.value = _pulse.value.copy(loading = true, error = null)
        _pulse.value = try {
            Section(repo.fetchPulse())
        } catch (_: Exception) {
            _pulse.value.copy(loading = false, error = OFFLINE)
        }
    }

    /** تصفير عدّادات الأذكار عند منتصف الليل حتى لو بقي التطبيق مفتوحًا. */
    private fun scheduleMidnightReset() = viewModelScope.launch {
        while (true) {
            val now = Calendar.getInstance()
            val midnight = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            delay(midnight.timeInMillis - now.timeInMillis + 500)
            counter.resetIfNewDay()
        }
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }

    companion object {
        /** مفتاح التركيز لبطاقة عدّاد الذكر. */
        const val DHIKR_COUNTER = "dhikr-counter"
        const val OFFLINE = "تعذر الاتصال بالإنترنت"

        /** الصباح من الفجر تقريبًا إلى العصر، وبعده المساء (مثل الجوال). */
        private fun defaultCategory(): String =
            if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 3..14) "الصباح" else "المساء"
    }
}
