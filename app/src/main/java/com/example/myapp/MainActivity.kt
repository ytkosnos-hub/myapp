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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BG = Color(0xFF121214)
private val CARD = Color(0xFF1C1C1E)
private val NOTE_CARD = Color(0xFF222226)
private val CURRENT = Color(0xFF3B3360)
private val ACCENT = Color(0xFFB39DFF)
private val PAST_TEXT = Color(0xFF7A7A80)
private val PAST_TIME = Color(0xFF5F5F64)
private val TIME_TEXT = Color(0xFFB0B0B8)

private val DarkScheme = darkColorScheme(
    primary = ACCENT, onPrimary = Color(0xFF1C1C1E),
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
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000L); tick++ } }
    val start = when (host) { "notes" -> 1; "schedule" -> 0; else -> autoPage() }
    val pager = rememberPagerState(initialPage = start) { 2 }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = pager.currentPage, containerColor = CARD, contentColor = ACCENT) {
            listOf("Расписание", "Заметки").forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, fontSize = 15.sp) }
                )
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { p ->
            if (p == 0) ScheduleScreen(tick) else NotesScreen()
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
            FilterChip(selected = day == i, onClick = { onPick(i) }, label = { Text(d, fontSize = 15.sp) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(tick: Int) {
    var cls by remember { mutableStateOf("9В") }
    var pick by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val today = if (tick >= 0 && todayIdx() < 5) todayIdx() else 0
    val picked = pick
    val day = if (picked != null && picked.second == today) picked.first else today
    val lessons = lessonsOf(cls, day)
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CLASSES.forEach { c ->
                FilterChip(selected = cls == c, onClick = { cls = c }, label = { Text(c, fontSize = 16.sp) })
            }
        }
        DayChips(day) { pick = it to today }
        if (lessons.isEmpty()) {
            Text("Уроков нет", color = PAST_TEXT, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            items(lessons) { l -> LessonCard(l, day) }
        }
    }
}

@Composable
fun LessonCard(l: Lesson, day: Int) {
    val st = status(day, l.n)
    val textColor = if (st < 0) PAST_TEXT else Color.White
    val timeColor = when { st < 0 -> PAST_TIME; st == 0 -> ACCENT; else -> TIME_TEXT }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (st == 0) CURRENT else CARD),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${l.n}", color = textColor, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    l.subject, color = textColor, fontSize = 17.sp,
                    fontWeight = if (st == 0) FontWeight.Bold else FontWeight.Normal
                )
                Text(
                    BELLS[l.n - 1].replace("-", "–") + (if (st == 0) " · идёт сейчас" else ""),
                    color = timeColor, fontSize = 13.sp
                )
            }
            if (l.room.isNotEmpty()) Text(l.room, color = textColor, fontSize = 17.sp)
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
            modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
        ) { Text("Добавить") }
        LazyColumn {
            itemsIndexed(notes) { i, t ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = NOTE_CARD),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            t, color = Color.White, fontSize = 18.sp,
                            modifier = Modifier.weight(1f)
                                .clickable { editIndex = i; editText = t }
                                .padding(vertical = 12.dp)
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
            title = { Text("Изменить заметку", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = editText, onValueChange = { editText = it },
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
