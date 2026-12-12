package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = if (intent?.data?.host == "notes") 2 else 0
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App(start) } } }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun App(start: Int) {
    val pager = rememberPagerState(initialPage = start) { 3 }
    val scope = rememberCoroutineScope()
    val titles = listOf("Расписание", "Сравнение", "Заметки")
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = pager.currentPage) {
            titles.forEachIndexed { i, t ->
                Tab(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = { Text(t, fontSize = 15.sp) }
                )
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { p ->
            when (p) { 0 -> ScheduleScreen(); 1 -> CompareScreen(); else -> NotesScreen() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayChips(day: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DAYS.forEachIndexed { i, d ->
            FilterChip(selected = day == i, onClick = { onPick(i) }, label = { Text(d, fontSize = 15.sp) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen() {
    var cls by remember { mutableStateOf("9В") }
    var day by remember { mutableIntStateOf(if (todayIdx() >= 5) 0 else todayIdx()) }
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CLASSES.forEach { c ->
                FilterChip(selected = cls == c, onClick = { cls = c }, label = { Text(c, fontSize = 16.sp) })
            }
        }
        DayChips(day) { day = it }
        LazyColumn(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            items(lessonsOf(cls, day)) { l ->
                val st = status(day, l.n)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (st == 0) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).alpha(if (st < 0) 0.45f else 1f)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${l.n}", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
                        Column(Modifier.weight(1f)) {
                            Text(l.subject, fontSize = 17.sp)
                            Text(BELLS[l.n - 1], fontSize = 13.sp)
                        }
                        if (l.room.isNotEmpty()) Text(l.room, fontSize = 17.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CompareScreen() {
    var day by remember { mutableIntStateOf(if (todayIdx() >= 5) 0 else todayIdx()) }
    var sel by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        DayChips(day) { day = it; sel = null }
        Column(Modifier.padding(8.dp)) {
            sel?.let { s ->
                Card(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text(s, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        CLASSES.forEach { c ->
                            val ls = lessonsOf(c, day).filter { it.subject == s }
                            val txt = if (ls.isEmpty()) "нет в этот день"
                            else ls.joinToString("; ") { "${it.n} урок (${BELLS[it.n - 1].substringBefore("-")})" +
                                    when (status(day, it.n)) { -1 -> ", прошёл"; 0 -> ", идёт сейчас"; else -> "" } }
                            Text("$c: $txt", fontSize = 15.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(44.dp))
                CLASSES.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            for (n in 1..8) {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "$n\n${BELLS[n - 1].substringBefore("-")}",
                        Modifier.width(44.dp).align(Alignment.CenterVertically),
                        fontSize = 11.sp, textAlign = TextAlign.Center
                    )
                    CLASSES.forEach { c ->
                        val l = lessonsOf(c, day).firstOrNull { it.n == n }
                        val hl = l != null && l.subject == sel
                        Box(
                            Modifier.weight(1f).height(52.dp).padding(2.dp)
                                .background(
                                    if (hl) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = l != null) { sel = if (sel == l!!.subject) null else l.subject }
                                .padding(6.dp)
                                .alpha(if (l != null && status(day, n) < 0) 0.45f else 1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                if (l == null) "" else short(l.subject),
                                fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (hl) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(Notes.load(ctx)) }
    var draft by remember { mutableStateOf("") }
    fun commit(l: List<String>) {
        notes = l
        Notes.save(ctx, l)
        scope.launch { MyWidget().updateAll(ctx) }
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("Новая заметка") })
        Button(
            onClick = { if (draft.isNotBlank()) { commit(listOf(draft.trim()) + notes); draft = "" } },
            modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
        ) { Text("Добавить") }
        LazyColumn {
            itemsIndexed(notes) { i, t ->
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t, Modifier.weight(1f).padding(vertical = 10.dp), fontSize = 18.sp)
                        TextButton(onClick = { commit(notes.filterIndexed { j, _ -> j != i }) }) { Text("✕") }
                    }
                }
            }
        }
    }
}
