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
private val GROUPS = mapOf("legs" to "Ноги", "back" to "Спина", "chest" to "Грудь", "shoulders" to "Плечи", "arms" to "Руки", "abs" to "Пресс")

fun group(m: JSONObject): String {
    val n = m.optString("n").lowercase()
    return when {
        m.optString("t") == "lg" || "присед" in n || "станов" in n || "ног" in n -> "legs"
        "пресс" in n || "скруч" in n || "планк" in n -> "abs"
        "бицепс" in n || "трицепс" in n -> "arms"
        "тяга" in n || "подтяг" in n || "блок" in n -> "back"
        "жим стоя" in n || "развед" in n -> "shoulders"
        else -> "chest"
    }
}

@Composable
fun Home(s: Store) {
    val now = System.currentTimeMillis()
    val visits = s.data.getJSONArray("visits").list()
    val active = visits.find { it.isNull("e") }
    val machines = s.data.getJSONArray("machines").list()
    fun last(m: JSONObject) = m.getJSONArray("e").list().maxOfOrNull { it.optLong("d") } ?: 0L
    val recent = machines.flatMap { m -> m.getJSONArray("e").list().filter { now - it.optLong("d") in 0..172_800_000L }.map { m } }
    val tired = recent.flatMap { musclesOf(it, group(it)) }.toSet()
    val load = minOf(21.0, recent.size * 1.5)
    val next = machines.groupBy(::group).minByOrNull { g -> g.value.maxOf(::last) }
    val trainedToday = visits.any { date(it.optLong("s"), "yyyyMMdd") == date(now, "yyyyMMdd") }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(date(now, "EEEE, d MMMM").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Text(if (active != null) "Тренировка идёт" else if (trainedToday) "Отличная работа" else "Хорошая работа сегодня",
                fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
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

    

    LastWorkoutCard(s)

    Card(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF202226))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ПОСЕЩЕНИЯ ЗАЛА ЗА МЕСЯЦ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = .6.sp)
                Spacer(Modifier.weight(1f))
                Text("${visits.size} посещ.", color = Color(0xFF969BA2), fontSize = 11.sp)
            }
            var monthShift by remember { mutableIntStateOf(0) }
            val month = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, monthShift) }
            val prefix = date(month.timeInMillis, "yyyyMM")
            val days = visits.map { date(it.optLong("s"), "yyyyMMdd") }.toSet()
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { monthShift-- }) { Text("‹") }
                Text(date(month.timeInMillis, "LLLL yyyy").replaceFirstChar { it.uppercase() }, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center)
                TextButton(onClick = { if (monthShift < 0) monthShift++ }, enabled = monthShift < 0) { Text("›") }
            }
            val offset = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val count = month.getActualMaximum(Calendar.DAY_OF_MONTH)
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

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, color = Color(0xFF9DA2A9), fontSize = 9.sp)
    }
}

@Composable
fun NavBar(tab: Int, select: (Int) -> Unit) {
    val items = listOf("🏠" to "Главная", "💪" to "Тренировки", "🏋️" to "Зал", "📏" to "Замеры")
    val panel = Color(0xFF2B3544); val chosen = Color(0xFF3D4D66); val idle = Color(0xFFC3CAD4)
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).background(panel, RoundedCornerShape(26.dp)).padding(4.dp)) {
            items.forEachIndexed { i, (emoji, label) ->
                val selected = tab == i
                Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (selected) chosen else Color.Transparent).clickable { select(i) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(emoji, fontSize = 18.sp)
                    Text(label, color = if (selected) BLUE else idle, fontSize = 10.sp, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        Box(Modifier.padding(start = 8.dp).size(48.dp).background(panel, CircleShape).clickable { select(4) }, Alignment.Center) {
            Text("⚙", color = if (tab == 4) BLUE else idle, fontSize = 22.sp)
        }
    }
}
