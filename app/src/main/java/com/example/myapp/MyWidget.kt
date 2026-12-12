package com.example.myapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

private val PAGE = intPreferencesKey("page")
private val WHITE = ColorProvider(Color.White)
private val GRAY = ColorProvider(Color(0xFF8E8E93))
private val ACCENT = ColorProvider(Color(0xFFB39DFF))

class FlipAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { p -> p[PAGE] = 1 - (p[PAGE] ?: 0) }
        MyWidget().update(context, glanceId)
    }
}

class MyWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val notes = Notes.load(context)
        val d = widgetDay()
        val lessons = lessonsOf("9В", d)
        val isToday = d == todayIdx()
        provideContent {
            val page = currentState<Preferences>()[PAGE] ?: 0
            val link = if (page == 0) "myapp://schedule" else "myapp://notes"
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(context.packageName)
            Column(
                GlanceModifier.fillMaxSize().background(Color(0xFF1C1C1E)).padding(12.dp)
                    .clickable(actionStartActivity(open))
            ) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (page == 0) "${DAYS[d]} · 9В" + (if (isToday) " · сегодня" else "") else "Заметки",
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(color = ACCENT, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    )
                    Text(
                        if (page == 0) "Заметки ›" else "‹ Расписание",
                        modifier = GlanceModifier.padding(8.dp).clickable(actionRunCallback<FlipAction>()),
                        style = TextStyle(color = WHITE, fontSize = 13.sp)
                    )
                }
                Spacer(GlanceModifier.height(4.dp))
                if (page == 0) {
                    lessons.forEach { l ->
                        val st = if (isToday) status(d, l.n) else 1
                        val room = if (l.room.isEmpty()) "" else "  ${l.room}"
                        Text(
                            (if (st == 0) "▶ " else "") + "${l.n}. ${short(l.subject)}$room",
                            maxLines = 1,
                            style = TextStyle(
                                color = if (st < 0) GRAY else WHITE,
                                fontSize = 14.sp,
                                fontWeight = if (st == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    }
                } else {
                    if (notes.isEmpty()) Text("Пока пусто", style = TextStyle(color = GRAY, fontSize = 14.sp))
                    notes.take(4).forEach { n ->
                        Text(
                            "• $n", maxLines = 3,
                            modifier = GlanceModifier.padding(bottom = 4.dp),
                            style = TextStyle(color = WHITE, fontSize = 14.sp)
                        )
                    }
                }
            }
        }
    }
}

class MyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = MyWidget()
}
