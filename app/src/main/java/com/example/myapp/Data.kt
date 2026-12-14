package com.example.myapp

import java.util.Calendar

val DAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт")
val DAY_NAMES = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница")
val CLASSES = listOf("9В", "9А", "9Б")
val BELLS = listOf("8:20-9:00", "9:15-9:55", "10:15-10:55", "11:05-11:45",
    "12:05-12:45", "13:00-13:40", "13:50-14:30", "14:40-15:20")

data class Lesson(val n: Int, val subject: String, val room: String)

private val RAW = """
9В|Пн|В/Д Разговоры о важном / Математика@;Геометрия@;Алгебра@223;География@323;Физика@331;Биология@334;Иностранный язык@320;В/Д Культура речи@323
9В|Вт|Иностранный язык@320;История@225;Русский язык@220;Литература@220;Физическая культура@БЗ;Информатика@227/230;Алгебра@223;В/Д Обществознание@
9В|Ср|Русский язык@220;Геометрия@223;Литература@220;География@323;Химия@329;Обществознание@322;Физика@331;В/Д Практическая география@323
9В|Чт|Физика@331;Алгебра@223;Иностранный язык@320;История@225;Физическая культура@БЗ;Литература@220;В/Д Россия - мои горизонты@220
9В|Пт|Труд@230;ОБЗР@322;История@225;Химия@329;Русский язык@220;Биология@334;Вероятность и статистика@223
9А|Пн|В/Д Разговоры о важном@;Геометрия@222;Обществознание@322;Информатика@227/230;Химия@329;Русский язык@220;Физическая культура@БЗ;В/Д Физкультура@322
9А|Вт|Алгебра@222;Вероятность и статистика@222;История@225;География@323;Русский язык@220;Литература@220;В/Д Русский язык@;В/Д Информатика@230
9А|Ср|Труд@230;Иностранный язык@225;Физика@331;Русский язык@220;Биология@334;Геометрия@222;Литература@220;В/Д Химия@329
9А|Чт|Иностранный язык@329;Химия@329;История@225;География@323;Физика@331;Алгебра@222;ОБЗР@322;В/Д Россия - мои горизонты@
9А|Пт|Иностранный язык@219;Физика@331;Физическая культура@БЗ;Литература@220;Биология@334;История@225;Алгебра@222
9Б|Пн|В/Д Разговоры о важном@;История@225;Информатика@227/230;Физика@331;Русский язык@219;Литература@219;Геометрия@222;В/Д Русский язык@219
9Б|Вт|История@225;География@323;Физика@331;Литература@219;Биология@334;Физическая культура@БЗ;Вероятность и статистика@222
9Б|Ср|Обществознание@322;ОБЗР@322;Русский язык@219;Алгебра@222;Геометрия@222;Химия@329;Иностранный язык@342;В/Д Обществознание@322
9Б|Чт|Биология@334;Труд@230;Литература@219;Алгебра@222;География@323;Иностранный язык@321;В/Д Россия - мои горизонты@219
9Б|Пт|Алгебра@222;Русский язык@219;Физика@331;Иностранный язык@320;История@225;Химия@329;Физическая культура@БЗ;В/Д Физическая культура@
"""

private val TABLE: Map<Pair<String, Int>, List<Lesson>> by lazy {
    RAW.lines().filter { it.isNotBlank() }.associate { line ->
        val p = line.trim().split("|")
        val ls = p[2].split(";").mapIndexed { i, s ->
            val q = s.split("@")
            Lesson(i + 1, q[0], q.getOrElse(1) { "" })
        }
        (p[0] to DAYS.indexOf(p[1])) to ls
    }
}

fun lessonsOf(cls: String, day: Int): List<Lesson> = TABLE[cls to day] ?: emptyList()

private fun mins(t: String): Int { val a = t.split(":"); return a[0].toInt() * 60 + a[1].toInt() }
fun startMin(n: Int) = mins(BELLS[n - 1].substringBefore("-"))
fun endMin(n: Int) = mins(BELLS[n - 1].substringAfter("-"))
fun startSec(n: Int) = startMin(n) * 60
fun endSec(n: Int) = endMin(n) * 60

fun todayIdx(): Int = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7
fun nowMin(): Int { val c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) }

fun dateKey(): String {
    val c = Calendar.getInstance()
    return "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
}

// снимок времени: день недели (0 = Пн) и секунды с начала суток
class Now(val day: Int, val sec: Int)

fun nowSnap(): Now {
    val c = Calendar.getInstance()
    return Now(
        (c.get(Calendar.DAY_OF_WEEK) + 5) % 7,
        c.get(Calendar.HOUR_OF_DAY) * 3600 + c.get(Calendar.MINUTE) * 60 + c.get(Calendar.SECOND)
    )
}

// -1 прошёл, 0 идёт сейчас, 1 будет
fun statusAt(now: Now, day: Int, n: Int): Int {
    if (now.day >= 5 || day > now.day) return 1
    if (day < now.day) return -1
    return when {
        now.sec >= endSec(n) -> -1
        now.sec >= startSec(n) -> 0
        else -> 1
    }
}

fun status(day: Int, n: Int): Int = statusAt(nowSnap(), day, n)

// текст про текущий урок или перемену (только для сегодняшнего дня)
fun liveText(now: Now, cls: String, day: Int): String? {
    if (now.day >= 5 || day != now.day) return null
    for ((i, l) in lessonsOf(cls, day).withIndex()) {
        val s = startSec(l.n)
        val e = endSec(l.n)
        if (now.sec < s) {
            return if (i == 0) null
            else "Перемена · до ${l.n}-го урока ещё ${(s - now.sec + 59) / 60} мин"
        }
        if (now.sec < e) return "Идёт ${l.n}-й урок · ещё ${(e - now.sec + 59) / 60} мин"
    }
    return null
}

// какой день показывать в виджете по умолчанию: сегодня, а после уроков следующий учебный
fun widgetDay(): Int {
    val t = todayIdx()
    if (t >= 5) return 0
    val last = lessonsOf("9В", t).lastOrNull()?.n ?: 0
    return if (last == 0 || nowMin() >= endMin(last)) (if (t == 4) 0 else t + 1) else t
}

// 0 = расписание, 1 = заметки (выходные и время после уроков)
fun autoPage(): Int {
    val t = todayIdx()
    if (t >= 5) return 1
    val last = lessonsOf("9В", t).lastOrNull()?.n ?: return 1
    return if (nowMin() >= endMin(last)) 1 else 0
}

fun phaseKey(): String = "${dateKey()}-${autoPage()}"

// время следующего обновления виджета: ближайший звонок или полночь
fun nextBoundaryMillis(): Long {
    val c = Calendar.getInstance()
    val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    val marks = BELLS.flatMap { listOf(mins(it.substringBefore("-")), mins(it.substringAfter("-"))) }
    val next = if (todayIdx() >= 5) null else marks.filter { it > now }.minOrNull()
    c.set(Calendar.SECOND, 5)
    c.set(Calendar.MILLISECOND, 0)
    if (next != null) {
        c.set(Calendar.HOUR_OF_DAY, next / 60)
        c.set(Calendar.MINUTE, next % 60)
    } else {
        c.add(Calendar.DAY_OF_YEAR, 1)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 1)
    }
    return c.timeInMillis
}

fun short(s: String): String = when (s) {
    "Физическая культура" -> "Физ-ра"
    "Иностранный язык" -> "Ин. язык"
    "Вероятность и статистика" -> "Вер. и стат."
    "Обществознание" -> "Общество"
    "Информатика" -> "Информ."
    "Литература" -> "Литер."
    "В/Д Россия - мои горизонты" -> "В/Д Горизонты"
    "В/Д Разговоры о важном" -> "В/Д Разговоры"
    "В/Д Разговоры о важном / Математика" -> "Разговоры + Матем."
    "В/Д Практическая география" -> "В/Д Практ. геогр."
    else -> s
}
