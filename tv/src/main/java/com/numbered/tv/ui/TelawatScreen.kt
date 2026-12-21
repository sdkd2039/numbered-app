package com.sutstudio.numberedtv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.player.PlayerUi

val ScreenPadding = PaddingValues(start = 22.dp, end = 40.dp, top = 28.dp, bottom = 36.dp)

@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = NColors.Gold)
    }
}

@Composable
fun TelawatScreen(vm: TvViewModel, playerState: PlayerUi, listState: LazyListState) {
    val section by vm.telawat.collectAsStateWithLifecycle()
    val memory = vm.focusMemory.getValue(Tab.Telawat)
    val readers = remember(section.items) {
        section.items.map { it.reader }.filter { it.isNotBlank() }.distinct()
    }
    val reader = vm.readerFilter?.takeIf { it in readers }
    val shown = remember(section.items, reader) {
        if (reader == null) section.items else section.items.filter { it.reader == reader }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle("التلاوات", Modifier.weight(1f))
                TvButton("بحث", { vm.open(Overlay.Search) }, icon = R.drawable.ic_search)
                Spacer(Modifier.width(10.dp))
                TvButton(
                    if (section.loading) "جارٍ التحديث" else "تحديث",
                    { vm.refreshTelawat() },
                    icon = R.drawable.ic_refresh
                )
            }
        }
        // تصفية سريعة بالقارئ بدل الكتابة بالريموت
        if (readers.size > 1) item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) {
                item { TvButton("كل القراء", { vm.readerFilter = null }, selected = reader == null) }
                items(readers) { r -> TvButton(r, { vm.readerFilter = r }, selected = r == reader) }
            }
        }
        when {
            section.items.isEmpty() && section.loading -> item { Box(Modifier.height(240.dp)) { Loading() } }
            section.items.isEmpty() -> item {
                Box(Modifier.height(280.dp)) {
                    EmptyState(section.error ?: "لا توجد تلاوات متاحة حاليًا") { vm.refreshTelawat() }
                }
            }
            else -> items(shown.chunked(COLUMNS)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { t ->
                        TelawaCard(
                            t,
                            isCurrent = playerState.mediaId == t.id,
                            isPlaying = playerState.isPlaying,
                            modifier = Modifier.weight(1f).remembersFocus(memory, t.id)
                        ) { vm.playTelawa(shown, t) }
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val COLUMNS = 3

@Composable
private fun TelawaCard(
    telawa: Telawa,
    isCurrent: Boolean,
    isPlaying: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.height(156.dp),
        selected = isCurrent,
        shape = RoundedCornerShape(18.dp),
        contentAlignment = Alignment.TopStart
    ) { focused ->
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Brush.verticalGradient(listOf(NColors.SurfaceHigh, Color.Black))),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (focused || isCurrent) NColors.Gold else NColors.Gold.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(if (isCurrent && isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        null,
                        Modifier.size(26.dp),
                        tint = NColors.Background
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(
                    telawa.title,
                    color = NColors.Text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isCurrent) "قيد التشغيل" else telawa.reader,
                    color = NColors.Gold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- البحث

/** لوحة عربية كبيرة بالريموت، لأن كثيرًا من التلفزيونات لا تتوفر فيها لوحة عربية. */
private val KEY_ROWS = listOf(
    "ا ب ت ث ج ح",
    "خ د ذ ر ز س",
    "ش ص ض ط ظ ع",
    "غ ف ق ك ل م",
    "ن ه و ي ء ئ"
).map { it.split(" ") }

@Composable
fun SearchScreen(vm: TvViewModel) {
    val context = LocalContext.current
    val section by vm.telawat.collectAsStateWithLifecycle()
    val playerState by vm.player.state.collectAsStateWithLifecycle()
    val firstKey = remember { FocusRequester() }
    val query = vm.searchQuery
    val results = remember(section.items, query) {
        val q = normalizeArabic(query)
        if (q.isEmpty()) emptyList() else section.items.filter {
            normalizeArabic(it.title).contains(q) || normalizeArabic(it.reader).contains(q)
        }
    }

    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "قل اسم القارئ أو السورة")
    }
    val hasVoice = remember { voiceIntent.resolveActivity(context.packageManager) != null }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                ?.let { vm.searchQuery = it }
        }
    }

    LaunchedEffect(Unit) { if (!vm.searchFocus.pending) firstKey.tryFocus() }

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp, vertical = 28.dp)
            // لوحة مفاتيح حقيقية أو تطبيق ريموت بالجوال
            .onPreviewKeyEvent { e ->
                if (!e.isDown) return@onPreviewKeyEvent false
                val ch = e.nativeKeyEvent.unicodeChar
                when {
                    e.key == Key.Backspace -> {
                        vm.searchQuery = query.dropLast(1)
                        true
                    }
                    ch > ' '.code && !e.isOk -> {
                        vm.searchQuery = query + ch.toChar()
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(Modifier.width(360.dp)) {
            ScreenTitle("ابحث عن قارئ أو سورة")
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NColors.SurfaceHigh)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    query.ifEmpty { "اكتب بالأسهم وزر موافق" },
                    color = if (query.isEmpty()) NColors.Muted else NColors.Text,
                    fontSize = 19.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(14.dp))
            KEY_ROWS.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { i, letter ->
                        TvSurface(
                            onClick = { vm.searchQuery = query + letter },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .then(if (r == 0 && i == 0) Modifier.focusRequester(firstKey) else Modifier),
                            shape = RoundedCornerShape(10.dp),
                            focusedContainer = NColors.Gold
                        ) { focused ->
                            Text(
                                letter,
                                color = if (focused) NColors.Background else NColors.Text,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvButton("مسافة", { if (query.isNotEmpty()) vm.searchQuery = "$query " }, Modifier.weight(1f))
                TvButton("حذف", { vm.searchQuery = query.dropLast(1) }, Modifier.weight(1f))
                TvButton("مسح", { vm.searchQuery = "" }, Modifier.weight(1f))
            }
            if (hasVoice) {
                Spacer(Modifier.height(8.dp))
                TvButton(
                    "بحث صوتي",
                    { runCatching { voice.launch(voiceIntent) } },
                    Modifier.fillMaxWidth(),
                    icon = R.drawable.ic_mic
                )
            }
        }
        Spacer(Modifier.width(28.dp))
        Box(Modifier.weight(1f)) {
            when {
                query.isBlank() -> EmptyState("ستظهر النتائج هنا أثناء الكتابة")
                results.isEmpty() -> EmptyState("لا توجد نتائج لـ «$query»")
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(6.dp)
                ) {
                    items(results) { t ->
                        TvSurface(
                            onClick = { vm.playTelawa(results, t) },
                            modifier = Modifier.fillMaxWidth().height(64.dp).remembersFocus(vm.searchFocus, t.id),
                            selected = playerState.mediaId == t.id,
                            focusScale = 1.02f,
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Column(Modifier.padding(horizontal = 18.dp)) {
                                Text(t.title, color = NColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(t.reader, color = NColors.Gold, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
