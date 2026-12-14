package com.sutstudio.numberedapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sutstudio.numberedapp.BuildConfig
import com.sutstudio.numberedapp.RemainingWidgets
import com.sutstudio.numberedapp.data.AppUpdate
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedapp.data.LiveLineup
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.LiveResolver
import com.sutstudio.numberedapp.data.ContentRepository
import com.sutstudio.numberedapp.data.Dhikr
import com.sutstudio.numberedapp.data.DhikrCounter
import com.sutstudio.numberedapp.data.Occasion
import com.sutstudio.numberedapp.data.PulsePost
import com.sutstudio.numberedapp.data.Section
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.data.UpdateChecker
import com.sutstudio.numberedapp.player.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

enum class Tab(val title: String) {
    Telawat("تلاوات"),
    Remaining("المتبقي"),
    Dhikr("الذكر"),
    Pulse("نبض العدة"),
    Live("بث مباشر")
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ContentRepository(app)
    private val updates = UpdateChecker(app)
    private val liveResolver = LiveResolver(app)
    val counter = DhikrCounter(app)
    val player = PlayerConnection(app)

    private val _tab = MutableStateFlow(Tab.Telawat)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _telawat = MutableStateFlow(Section<Telawa>(loading = true))
    val telawat: StateFlow<Section<Telawa>> = _telawat.asStateFlow()

    private val _dhikr = MutableStateFlow(Section<Dhikr>(loading = true))
    val dhikr: StateFlow<Section<Dhikr>> = _dhikr.asStateFlow()

    private val _pulse = MutableStateFlow(Section<PulsePost>(loading = true))
    val pulse: StateFlow<Section<PulsePost>> = _pulse.asStateFlow()

    private val _occasions = MutableStateFlow<List<Occasion>>(emptyList())
    val occasions: StateFlow<List<Occasion>> = _occasions.asStateFlow()

    /** الإذاعات والقنوات من ورقة «بث مباشر»، مع رقم البث الجاري لكل قناة. */
    private val _live = MutableStateFlow(Config.defaultLineup)
    val live: StateFlow<LiveLineup> = _live.asStateFlow()
    private var lastLiveCheck = 0L

    private val _update = MutableStateFlow<AppUpdate?>(null)
    val update: StateFlow<AppUpdate?> = _update.asStateFlow()

    /** يزيد كلما ضُغط على القسم الحالي مرة ثانية، فترجع قائمته لأعلى. */
    private val _scrollToTop = MutableStateFlow(0)
    val scrollToTop: StateFlow<Int> = _scrollToTop.asStateFlow()

    init {
        player.connect()
        refreshOccasions()
        refreshTelawat()
        refreshDhikr()
        refreshPulse()
        viewModelScope.launch { _update.value = updates.check(BuildConfig.VERSION_CODE) }
        scheduleMidnightReset()
        viewModelScope.launch {
            _live.value = withContext(Dispatchers.IO) { liveResolver.cachedLineup() }
            while (true) {
                refreshLive()
                delay(15 * 60_000L)
            }
        }
    }

    private suspend fun refreshLive() {
        lastLiveCheck = System.currentTimeMillis()
        val fresh = liveResolver.refresh(_live.value)
        if (fresh != _live.value) _live.value = fresh
    }

    /** تصفير عدّادات الأذكار عند الساعة 12 ص (بداية يوم جديد) حتى لو كان التطبيق مفتوحًا. */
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

    /** عند السحب بين الأقسام. */
    fun setTab(t: Tab) {
        _tab.value = t
        // عند فتح قسم البث: تحقق سريع إن تغيّر البث (مرة كل دقيقتين كحد أقصى)
        if (t == Tab.Live && System.currentTimeMillis() - lastLiveCheck > 2 * 60_000L) {
            viewModelScope.launch { refreshLive() }
        }
    }

    fun selectTab(t: Tab) {
        if (_tab.value == t) _scrollToTop.value++ else setTab(t)
    }

    fun onResume() {
        counter.resetIfNewDay()
    }

    /** المواعيد المحفوظة فورًا، ثم ورقة «المتبقي» من الشيت، ثم تحديث ويدجت المتبقي. */
    fun refreshOccasions() = viewModelScope.launch {
        _occasions.value = repo.occasions()
        try {
            val fresh = repo.fetchOccasions()
            if (fresh.isNotEmpty() && fresh != _occasions.value) {
                _occasions.value = fresh
                RemainingWidgets.refreshAll(getApplication<Application>())
            }
        } catch (_: Exception) {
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

    fun dismissUpdate() {
        _update.value?.let { if (!it.required) updates.skip(it.versionCode) }
        _update.value = null
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }

    companion object {
        const val OFFLINE = "تعذر الاتصال بالإنترنت"
    }
}
