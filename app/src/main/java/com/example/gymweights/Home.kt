package com.example.gymweights

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.json.JSONObject
import java.util.*

private val TEAL = Color(0xFF42D8C2)
private val ORANGE = Color(0xFFFFB52E)
private val LIME = Color(0xFFD4FF32)
private val BLUE = Color(0xFF35BDF2)
private val GROUPS = mapOf("legs" to "Ноги", "back" to "Спина", "chest" to "Грудь", "shoulders" to "Плечи", "arms" to "Руки")

private fun group(m: JSONObject): String {
    val n = m.optString("n").lowercase()
    return when {
        m.optString("t") == "lg" || "присед" in n || "станов" in n || "ног" in n -> "legs"
        "бицепс" in n || "трицепс" in n -> "arms"
        "тяга" in n || "подтяг" in n || "блок" in n -> "back"
        "жим стоя" in n || "развед" in n -> "shoulders"
        else -> "chest"
    }
}

@Composable
fun Home(s: Store, gender: String = "male", appMode: String = "full", onSettings: () -> Unit = {}) {
    val now = System.currentTimeMillis()
    val visits = s.data.getJSONArray("visits").list()
    val active = visits.find { it.isNull("e") }
    val machines = s.data.getJSONArray("machines").list()
    fun last(m: JSONObject) = m.getJSONArray("e").list().maxOfOrNull { it.optLong("d") } ?: 0L
    val recent = machines.flatMap { m -> m.getJSONArray("e").list().filter { now - it.optLong("d") in 0..172_800_000L }.map { group(m) } }
    val tired = recent.toSet()
    val load = minOf(21.0, recent.size * 1.5)
    val next = machines.groupBy(::group).minByOrNull { g -> g.value.maxOf(::last) }
    val trainedToday = visits.any { date(it.optLong("s"), "yyyyMMdd") == date(now, "yyyyMMdd") }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(date(now, "EEEE, d MMMM").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Text(if (active != null) "Тренировка идёт" else if (trainedToday) "Отличная работа" else "Хорошая работа сегодня",
                fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
        }
        Box(Modifier.size(42.dp).background(Color(0xFF2C9BCB), CircleShape).clickable { onSettings() }, Alignment.Center) {
            Text("⚙", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
        }
    }

    Card(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF08090A))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.border(1.dp, LIME, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text(if (active != null) "В ПРОЦЕССЕ" else "ДАЛЬШЕ", color = LIME, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(if (active != null) "Тренировка" else "План на сегодня", color = Color(0xFF777B80), fontSize = 11.sp)
            }
            Text(if (active != null) "Твоя тренировка" else next?.let { GROUPS[it.key] ?: "Следующая тренировка" } ?: "Начни свой дневник",
                color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (active != null) "В зале с ${date(active.optLong("s"), "HH:mm")}" else if (next != null) "${next.value.size} упражнений в дневнике" else "Добавь упражнения и начни отслеживать прогресс",
                color = Color(0xFF9A9DA2), fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(5.dp).background(Color(0xFF303238), CircleShape)) {
                        Box(Modifier.fillMaxWidth(if (active != null) .62f else .52f).fillMaxHeight().background(LIME, CircleShape))
                    }
                    Text(if (active != null) "Тренировка начата" else "Готов к следующему занятию", color = Color(0xFF777B80), fontSize = 10.sp)
                }
                Spacer(Modifier.width(14.dp))
                Button(onClick = {
                    if (active == null) s.data.getJSONArray("visits").put(JSONObject().put("id", uid()).put("s", now).put("e", JSONObject.NULL))
                    else active.put("e", if (System.currentTimeMillis() - active.getLong("s") > 43_200_000) active.getLong("s") else System.currentTimeMillis())
                    s.save()
                }, colors = ButtonDefaults.buttonColors(containerColor = LIME, contentColor = Color.Black),
                    shape = RoundedCornerShape(30.dp), contentPadding = PaddingValues(horizontal = 19.dp, vertical = 12.dp)) {
                    Text(if (active == null) "▶  СТАРТ" else "ЗАВЕРШИТЬ", fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
        }
    }

    Card(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF202226))) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("АКТИВНОСТЬ ЗА 48 ЧАСОВ", color = Color(0xFF9CA1A8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(when { load < 7 -> "Низкая активность"; load < 14 -> "Умеренная активность"; else -> "Высокая активность" },
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("Условный индекс по количеству записей, не оценка восстановления", color = Color(0xFF92969D), fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("%.1f".format(Locale.US, load), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("из 21", color = Color(0xFF8F949B), fontSize = 11.sp)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(220.dp)) {
                val u = size.height / 100f
                body(size.width * .31f, u, false, tired, gender)
                body(size.width * .67f, u, true, tired, gender)
                val x = size.width - 9 * density
                drawLine(Brush.verticalGradient(listOf(Color(0xFFFF5B55), ORANGE, TEAL)), Offset(x, 5 * u), Offset(x, 95 * u), 5 * density, StrokeCap.Round)
                val y = 95 * u - (load / 21).toFloat() * 90 * u
                drawCircle(ORANGE, 8 * density, Offset(x, y))
                drawCircle(Color(0xFFFFE6A1), 8 * density, Offset(x, y), style = Stroke(2 * density))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(TEAL, "Нет записей"); LegendDot(ORANGE, "Есть записи"); LegendDot(Color(0xFF747B84), "Без оценки")
            }
        }
    }

    Card(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF202226))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ТВОЯ АКТИВНОСТЬ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = .6.sp)
                Spacer(Modifier.weight(1f))
                Text("${visits.size} посещ.", color = Color(0xFF969BA2), fontSize = 11.sp)
            }
            val days = visits.map { date(it.optLong("s"), "yyyyMMdd") }.toSet()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (shift in -1..0) {
                    val m = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, shift) }
                    val prefix = date(m.timeInMillis, "yyyyMM")
                    val offset = (m.get(Calendar.DAY_OF_WEEK) + 5) % 7
                    val count = m.getActualMaximum(Calendar.DAY_OF_MONTH)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(date(m.timeInMillis, "LLLL yyyy").replaceFirstChar { it.uppercase() }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Row { listOf("П","В","С","Ч","П","С","В").forEach { Text(it, Modifier.weight(1f), color = Color(0xFF777D85), fontSize = 9.sp, textAlign = TextAlign.Center) } }
                        (List(offset) { 0 } + (1..count).toList()).chunked(7).forEach { week ->
                            Row {
                                (week + List(7 - week.size) { 0 }).forEach { d ->
                                    val marked = d > 0 && "${prefix}%02d".format(d) in days
                                    Box(Modifier.weight(1f).aspectRatio(1f).padding(1.dp).background(if (marked) LIME else Color(0xFF30343A), RoundedCornerShape(4.dp)), Alignment.Center) {
                                        if (d > 0) Text("$d", fontSize = 8.sp, color = if (marked) Color.Black else Color(0xFFB6BBC2))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, color = Color(0xFF9DA2A9), fontSize = 9.sp)
    }
}

private fun DrawScope.body(x: Float, u: Float, back: Boolean, tired: Set<String>, gender: String) {
    fun c(g: String) = if (g in tired) ORANGE else TEAL
    fun pair(color: Color, vararg p: Float) {
        for (k in listOf(-1f, 1f)) {
            val path = Path()
            for (i in p.indices step 2) {
                val px = x + k * p[i] * u; val py = p[i + 1] * u
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close(); drawPath(path, color)
        }
    }
    drawOval(Color(0xFF8C929A), Offset(x - 4.2f * u, 1 * u), Size(8.4f * u, 11 * u))
    drawLine(Color(0xFF8C929A), Offset(x - 2.5f * u, 12 * u), Offset(x - 2.5f * u, 15 * u), 1.2f * u)
    drawLine(Color(0xFF8C929A), Offset(x + 2.5f * u, 12 * u), Offset(x + 2.5f * u, 15 * u), 1.2f * u)
    pair(c("shoulders"), 9f,15f, 15f,16f, 17f,24f, 12f,23f)
    if (back) {
        pair(c("back"), .5f,13f, 8.5f,16f, .5f,30f)
        pair(c("back"), 11f,24f, 9f,39f, 1f,46f, 1f,32f)
        pair(c("legs"), .5f,48f, 10f,46f, 11f,56f, 1f,56f)
    } else {
        pair(c("chest"), .5f,17f, 9f,16f, 11.5f,24f, 6f,29f, .5f,27f)
        if (gender == "female") pair(c("chest"), 1f,19f, 5f,19f, 5.5f,24f, 1f,25f)
        for (y in listOf(30f, 35f, 40f)) pair(Color(0xFF59616B), .5f,y, 6f,y, 5.5f,y + 4, .5f,y + 4)
        pair(Color(0xFF59616B), 7f,31f, 10f,27f, 8f,46f, 6.5f,44f)
    }
    pair(c("arms"), 13f,25f, 17f,25f, 19f,37f, 15f,38f)
    pair(c("arms"), 15.5f,39f, 19.5f,38f, 22f,52f, 19.5f,53f)
    pair(c("legs"), 1f,if (back) 57f else 47f, 10.5f,if (back) 57f else 47f, 8f,73f, 3f,73f)
    if (!back) {
        drawLine(Color(0xFF59616B), Offset(x, 29 * u), Offset(x, 46 * u), 1.2f * u)
        drawLine(Color(0xFF59616B), Offset(x - 5 * u, 34 * u), Offset(x + 5 * u, 34 * u), .8f * u)
        drawLine(Color(0xFF59616B), Offset(x - 5 * u, 40 * u), Offset(x + 5 * u, 40 * u), .8f * u)
    }
    pair(c("legs"), 3f,76f, 8.5f,76f, 9f,83f, 6f,96f, 4f,96f)
}

@Composable
fun NavBar(tab: Int, select: (Int) -> Unit) {
    val items = listOf("Главная", "Тренировка", "Зал", "Замеры", "Фото")
    val symbols = listOf("⌂", "Ⅱ", "◷", "▥", "▧")
    Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp).background(Color(0xFF202226), RoundedCornerShape(30.dp)).padding(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, label ->
            val selected = tab == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (selected) Color(0xFF30343A) else Color.Transparent)
                .clickable { select(i) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(symbols[i], color = if (selected) BLUE else Color(0xFFB4BAC2), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(label, color = if (selected) BLUE else Color(0xFFB4BAC2), fontSize = 9.sp, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            }
        }
        Box(Modifier.padding(start = 4.dp).size(43.dp).clip(CircleShape).background(if (tab == 5) LIME else Color(0xFF30343A)).clickable { select(5) }, Alignment.Center) {
            Text("⚙", color = if (tab == 5) Color.Black else Color.White, fontSize = 21.sp)
        }
    }
}
