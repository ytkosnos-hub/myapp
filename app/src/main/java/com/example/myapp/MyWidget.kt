package com.example.myapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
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

private val OV = intPreferencesKey("ov")
private val PH = stringPreferencesKey("ph")
private val WG_WHITE = ColorProvider(Color.White)
private val WG_GRAY = ColorProvider(Color(0xFF7A7A80))
private val WG_ACCENT = ColorProvider(Color(0xFFB39DFF))

// 0 = расписание, 1 = заметки
private fun effectivePage(p: Preferences): Int {
    if (todayIdx() >= 5) return 1
    val ov = p[OV]
    return if (ov != null && p[PH] == phaseKey()) ov else autoPage()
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

class FlipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { p ->
            if (todayIdx() < 5) {
                val cur = effectivePage(p)
                p[OV] = 1 - cur
                p[PH] = phaseKey()
            }
        }
        MyWidget().update(context, glanceId)
    }
}

class MyWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        scheduleWidgetUpdate(context)
        val notes = Notes.load(context)
        val d = widgetDay()
        val lessons = lessonsOf("9В", d)
        val isToday = d == todayIdx()
        provideContent {
            val page = effectivePage(currentState<Preferences>())
            val weekday = todayIdx() < 5
            val link = if (page == 0) "myapp://schedule" else "myapp://notes"
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(context.packageName)
            val title = if (page == 0)
                "${DAYS[d]} · 9В" + (if (isToday) " · сегодня" else " · далее")
            else "Заметки"
            Column(
                GlanceModifier.fillMaxSize().background(Color(0xFF1C1C1E)).padding(10.dp)
                    .clickable(actionStartActivity(open))
            ) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(color = WG_ACCENT, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    )
                    if (weekday) {
                        Text(
                            if (page == 0) "Заметки ›" else "‹ Расписание",
                            modifier = GlanceModifier.padding(4.dp).clickable(actionRunCallback<FlipAction>()),
                            style = TextStyle(color = WG_WHITE, fontSize = 13.sp)
                        )
                    }
                }
                Spacer(GlanceModifier.height(4.dp))
                if (page == 0) {
                    lessons.forEach { l ->
                        val st = if (isToday) status(d, l.n) else 1
                        val color = when { st < 0 -> WG_GRAY; st == 0 -> WG_ACCENT; else -> WG_WHITE }
                        val fw = if (st == 0) FontWeight.Bold else FontWeight.Normal
                        val style = TextStyle(color = color, fontSize = 12.sp, fontWeight = fw)
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text("${l.n}", modifier = GlanceModifier.width(14.dp), style = style)
                            Text(
                                BELLS[l.n - 1].replace("-", "–"),
                                modifier = GlanceModifier.width(62.dp), maxLines = 1, style = style
                            )
                            Text(short(l.subject), modifier = GlanceModifier.defaultWeight(), maxLines = 1, style = style)
                            Text(l.room, maxLines = 1, style = style)
                        }
                    }
                } else {
                    if (notes.isEmpty()) {
                        Text("Пока пусто", style = TextStyle(color = WG_GRAY, fontSize = 14.sp))
                    }
                    notes.take(4).forEach { n ->
                        Text(
                            "• $n", maxLines = 3,
                            modifier = GlanceModifier.padding(bottom = 4.dp),
                            style = TextStyle(color = WG_WHITE, fontSize = 14.sp)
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
