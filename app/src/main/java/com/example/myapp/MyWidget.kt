package com.example.myapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.util.Calendar

private val OV = intPreferencesKey("ov")
private val PH = stringPreferencesKey("ph")
private val DV = intPreferencesKey("dv")
private val DK = stringPreferencesKey("dk")

private val WG_BG = Color(0xFF1B2330)
private val WG_PILL = Color(0xFF2B3B55)
private val WG_NOW_BG = Color(0xFF2A5384)
private val WG_PURE = ColorProvider(Color.White)
private val WG_WHITE = ColorProvider(Color(0xFFEAF2FF))
private val WG_TIME = ColorProvider(Color(0xFF9FB3CC))
private val WG_GRAY = ColorProvider(Color(0xFF7D7D82))
private val WG_ACCENT = ColorProvider(Color(0xFF8CC8FF))

// 0 = расписание, 1 = заметки
private fun effectivePage(p: Preferences): Int {
    val ov = p[OV]
    return if (ov != null && p[PH] == phaseKey()) ov else autoPage()
}

// день, который показан в виджете (листается стрелками, до полуночи)
private fun viewedDay(p: Preferences): Int {
    val v = p[DV]
    return if (v != null && p[DK] == dateKey()) v else widgetDay()
}

private fun notesWord(n: Int): String {
    val m100 = n % 100
    val m10 = n % 10
    return if (m100 in 11..14) "заметок" else when (m10) {
        1 -> "заметка"
        2, 3, 4 -> "заметки"
        else -> "заметок"
    }
}

// (подпись, миллисекунд до события) или null, если отсчёт не нужен
private fun countdown(): Pair<String, Long>? {
    val t = todayIdx()
    if (t >= 5) return null
    val c = Calendar.getInstance()
    val nowMs = ((c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)) * 60L +
        c.get(Calendar.SECOND)) * 1000L + c.get(Calendar.MILLISECOND)
    for ((i, l) in lessonsOf("9В", t).withIndex()) {
        val s = startSec(l.n) * 1000L
        val e = endSec(l.n) * 1000L
        if (nowMs < s) {
            return if (i > 0) "перемена" to (s - nowMs)
            else if (s - nowMs <= 3_600_000L) "до урока" to (s - nowMs)
            else null
        }
        if (nowMs < e) return "до конца" to (e - nowMs)
    }
    return null
}

fun scheduleWidgetUpdate(context: Context) {
    val app = context.applicationContext
    val ids = AppWidgetManager.getInstance(app)
        .getAppWidgetIds(ComponentName(app, MyWidgetReceiver::class.java))
    val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(app, MyWidgetReceiver::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    val pi = PendingIntent.getBroadcast(
        app, 7, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (ids.isEmpty()) { am.cancel(pi); return }
    am.set(AlarmManager.RTC_WAKEUP, nextBoundaryMillis(), pi)
}

private suspend fun shiftDay(context: Context, id: GlanceId, delta: Int) {
    updateAppWidgetState(context, id) { p ->
        val cur = viewedDay(p)
        p[DV] = (cur + delta + 5) % 5
        p[DK] = dateKey()
        p[OV] = 0
        p[PH] = phaseKey()
    }
    MyWidget().update(context, id)
}

class PrevDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        shiftDay(context, glanceId, -1)
    }
}

class NextDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        shiftDay(context, glanceId, 1)
    }
}

class FlipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { p ->
            val cur = effectivePage(p)
            p[OV] = 1 - cur
            p[PH] = phaseKey()
        }
        MyWidget().update(context, glanceId)
    }
}

class MyWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        scheduleWidgetUpdate(context)
        val notes = Notes.load(context)
        provideContent {
            val prefs = currentState<Preferences>()
            val page = effectivePage(prefs)
            val d = viewedDay(prefs)
            val lessons = lessonsOf("9В", d)
            val isToday = d == todayIdx()
            val cdViews: RemoteViews? = if (isToday) {
                countdown()?.let { (label, ms) ->
                    RemoteViews(context.packageName, R.layout.countdown).apply {
                        setChronometerCountDown(R.id.cd, true)
                        setChronometer(R.id.cd, SystemClock.elapsedRealtime() + ms, "$label %s", true)
                    }
                }
            } else null
            val link = if (page == 0) "myapp://schedule" else "myapp://notes"
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(context.packageName)
            val title = if (page == 0) "${DAYS[d]} · 9В" else "Заметки"
            val sub = when {
                isToday -> "  сегодня"
                d == (todayIdx() + 1) % 7 -> "  завтра"
                else -> ""
            }
            Column(
                GlanceModifier.fillMaxSize().background(WG_BG).cornerRadius(26.dp).padding(10.dp)
                    .clickable(actionStartActivity(open))
            ) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (page == 0) {
                        Box(
                            modifier = GlanceModifier.padding(horizontal = 7.dp)
                                .clickable(actionRunCallback<PrevDayAction>()),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "‹",
                                style = TextStyle(color = WG_ACCENT, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            )
                        }
                    }
                    Text(
                        title,
                        style = TextStyle(color = WG_ACCENT, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    )
                    if (page == 0) {
                        Box(
                            modifier = GlanceModifier.padding(horizontal = 7.dp)
                                .clickable(actionRunCallback<NextDayAction>()),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "›",
                                style = TextStyle(color = WG_ACCENT, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            )
                        }
                    }
                    if (page == 0 && cdViews == null && sub.isNotEmpty()) {
                        Text(
                            sub,
                            style = TextStyle(color = WG_TIME, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        )
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    if (page == 0 && cdViews != null) {
                        AndroidRemoteViews(
                            remoteViews = cdViews,
                            modifier = GlanceModifier.padding(end = 8.dp)
                        )
                    }
                    Box(
                        modifier = GlanceModifier
                            .background(WG_PILL)
                            .cornerRadius(16.dp)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clickable(actionRunCallback<FlipAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (page == 0) "Заметки ›" else "‹ Расписание",
                            style = TextStyle(color = WG_PURE, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        )
                    }
                }
                Spacer(GlanceModifier.height(5.dp))
                if (page == 0) {
                    lessons.forEach { l ->
                        val st = if (isToday) status(d, l.n) else 1
                        val mainC = when { st < 0 -> WG_GRAY; st == 0 -> WG_PURE; else -> WG_WHITE }
                        val timeC = when { st < 0 -> WG_GRAY; st == 0 -> WG_PURE; else -> WG_TIME }
                        val fwMain = if (st < 0) FontWeight.Normal else FontWeight.Bold
                        val fwTime = when { st < 0 -> FontWeight.Normal; st == 0 -> FontWeight.Bold; else -> FontWeight.Medium }
                        val rowMod = if (st == 0)
                            GlanceModifier.fillMaxWidth().background(WG_NOW_BG).cornerRadius(9.dp)
                                .padding(horizontal = 6.dp)
                        else
                            GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp)
                        val mainStyle = TextStyle(color = mainC, fontSize = 13.sp, fontWeight = fwMain)
                        val timeStyle = TextStyle(color = timeC, fontSize = 13.sp, fontWeight = fwTime)
                        Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
                            Text("${l.n}", modifier = GlanceModifier.width(16.dp), style = timeStyle)
                            Text(
                                BELLS[l.n - 1].replace("-", "–"),
                                modifier = GlanceModifier.width(88.dp), maxLines = 1, style = timeStyle
                            )
                            Text(short(l.subject), modifier = GlanceModifier.defaultWeight(), maxLines = 1, style = mainStyle)
                            Text(l.room, maxLines = 1, style = mainStyle)
                        }
                    }
                } else {
                    if (notes.isEmpty()) {
                        Text(
                            "Пока пусто",
                            style = TextStyle(color = WG_GRAY, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                    notes.take(4).forEach { n ->
                        Row(GlanceModifier.fillMaxWidth().padding(bottom = 5.dp, start = 4.dp)) {
                            Text(
                                "•", modifier = GlanceModifier.width(14.dp),
                                style = TextStyle(color = WG_ACCENT, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                n, modifier = GlanceModifier.defaultWeight(), maxLines = 2,
                                style = TextStyle(color = WG_WHITE, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                    if (notes.size > 4) {
                        val rest = notes.size - 4
                        Text(
                            "ещё $rest ${notesWord(rest)} ›",
                            modifier = GlanceModifier.padding(start = 4.dp),
                            style = TextStyle(color = WG_ACCENT, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

class MyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MyWidget()
}
