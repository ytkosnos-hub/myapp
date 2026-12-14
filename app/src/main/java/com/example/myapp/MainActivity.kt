package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BG = Color(0xFF0F141B)
private val CARD = Color(0xFF1A222D)
private val NOTE_CARD = Color(0xFF1F2937)
private val CURRENT = Color(0xFF264A73)
private val ACCENT = Color(0xFF8CC8FF)
private val PAST_TEXT = Color(0xFF7D7D82)
private val PAST_TIME = Color(0xFF5E5E63)
private val TIME_TEXT = Color(0xFF9FB3CC)

private val DarkScheme = darkColorScheme(
    primary = ACCENT, onPrimary = Color(0xFF0F141B),
    primaryContainer = CURRENT, onPrimaryContainer = Color.White,
    secondaryContainer = CURRENT, onSecondaryContainer = Color.White,
    background = BG, onBackground = Color.White,
    surface = BG, onSurface = Color.White,
    surfaceVariant = CARD, onSurfaceVariant = Color.White,
    outline = PAST_TEXT
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = intent?.data?.host
        setContent {
            MaterialTheme(colorScheme = DarkScheme) {
                Surface(Modifier.fillMaxSize(), color = BG) { App(host) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        scheduleWidgetUpdate(this)
        CoroutineScope(Dispatchers.Default).launch { MyWidget().updateAll(applicationContext) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun App(host: String?) {
    val start = when (host) { "notes" -> 1; "schedule" -> 0; else -> autoPage() }
    val pager = rememberPagerState(initialPage = start) { 2 }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = pager.currentPage, containerColor = CARD, contentColor = ACCENT) {
            listOf("Расписание", "Заметки").forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { p ->
            if (p == 0) ScheduleScreen() else NotesScreen()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayChips(day: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DAYS.forEachIndexed { i, d ->
            FilterChip(
                selected = day == i,
                onClick = { onPick(i) },
                shape = RoundedCornerShape(14.dp),
                label = { Text(d, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
            )
        }
    }
}

// у других классов этот предмет: номер урока и время; ✓ прошёл, ▶ идёт сейчас
private fun compareLine(cls: String, day: Int, subject: String, now: Now): String =
    CLASSES.filter { it != cls }.joinToString("    ") { c ->
        val ls = lessonsOf(c, day).filter { it.subject == subject }
        if (ls.isEmpty()) "$c: —"
        else "$c: " + ls.joinToString(", ") {
            "${it.n} ур. ${BELLS[it.n - 1].substringBefore("-")}" +
                when (statusAt(now, day, it.n)) { -1 -> " ✓"; 0 -> " ▶"; else -> "" }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen() {
    var cls by remember { mutableStateOf("9В") }
    var compare by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(10_000L); tick++ } }
    val now = remember(tick) { nowSnap() }
    val today = if (now.day < 5) now.day else 0
    val picked = pick
    val day = if (picked != null && picked.second == today) picked.first else today
    val lessons = lessonsOf(cls, day)
    val live = liveText(now, cls, day)
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CLASSES.forEach { c ->
                FilterChip(
                    selected = cls == c,
                    onClick = { cls = c },
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(c, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
            FilterChip(
                selected = compare,
                onClick = { compare = !compare },
                shape = RoundedCornerShape(14.dp),
                label = { Text("⇄ Сравнить", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { pick = ((day + 4) % 5) to today }) {
                Text("‹", fontSize = 28.sp, color = ACCENT)
            }
            Text(
                DAY_NAMES[day] + (if (day == now.day) " · сегодня" else ""),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = { pick = ((day + 1) % 5) to today }) {
                Text("›", fontSize = 28.sp, color = ACCENT)
            }
        }
        DayChips(day) { pick = it to today }
        if (live != null) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CURRENT),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    live, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        if (lessons.isEmpty()) {
            Text("Уроков нет", color = PAST_TEXT, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            items(lessons) { l ->
                LessonCard(l, day, now, if (compare) compareLine(cls, day, l.subject, now) else null)
            }
        }
    }
}

@Composable
fun LessonCard(l: Lesson, day: Int, now: Now, compare: String?) {
    val st = statusAt(now, day, l.n)
    val textColor = if (st < 0) PAST_TEXT else Color.White
    val numColor = when { st < 0 -> PAST_TEXT; st == 0 -> Color.White; else -> ACCENT }
    val timeColor = when { st < 0 -> PAST_TIME; st == 0 -> ACCENT; else -> TIME_TEXT }
    val subjW = when { st < 0 -> FontWeight.Normal; st == 0 -> FontWeight.Bold; else -> FontWeight.SemiBold }
    val left = if (st == 0) " · ещё ${(endSec(l.n) - now.sec + 59) / 60} мин" else ""
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = if (st == 0) CURRENT else CARD),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${l.n}", color = numColor, fontSize = 22.sp,
                fontWeight = if (st < 0) FontWeight.Normal else FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(l.subject, color = textColor, fontSize = 17.sp, fontWeight = subjW)
                Text(
                    BELLS[l.n - 1].replace("-", "–") + left,
                    color = timeColor, fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
                if (compare != null) {
                    Text(
                        compare, color = if (st < 0) PAST_TIME else TIME_TEXT,
                        fontSize = 13.sp, fontWeight = FontWeight.Medium
                    )
                }
            }
            if (l.room.isNotEmpty()) {
                Text(l.room, color = textColor, fontSize = 17.sp, fontWeight = subjW)
            }
        }
    }
}

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val notes = remember { mutableStateListOf<String>().also { it.addAll(Notes.load(ctx)) } }
    var draft by remember { mutableStateOf("") }
    var editIndex by remember { mutableIntStateOf(-1) }
    var editText by remember { mutableStateOf("") }
    fun persist() {
        Notes.save(ctx, notes.toList())
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.Default).launch { MyWidget().updateAll(app) }
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            label = { Text("Новая заметка") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CARD, unfocusedContainerColor = CARD
            )
        )
        Button(
            onClick = {
                val t = draft.trim()
                if (t.isNotEmpty()) { notes.add(0, t); draft = ""; persist() }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
        ) { Text("Добавить", fontWeight = FontWeight.SemiBold) }
        LazyColumn {
            itemsIndexed(notes) { i, t ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = NOTE_CARD),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                                .clickable { editIndex = i; editText = t }
                                .padding(vertical = 14.dp)
                        )
                        TextButton(onClick = { notes.removeAt(i); persist() }) { Text("✕", color = PAST_TEXT) }
                    }
                }
            }
        }
    }
    if (editIndex >= 0) {
        AlertDialog(
            onDismissRequest = { editIndex = -1 },
            containerColor = CARD,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Изменить заметку", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = editText, onValueChange = { editText = it },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = editText.trim()
                    if (t.isNotEmpty() && editIndex in notes.indices) { notes[editIndex] = t; persist() }
                    editIndex = -1
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editIndex = -1 }) { Text("Отмена") } }
        )
    }
}
