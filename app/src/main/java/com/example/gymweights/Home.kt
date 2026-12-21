package com.example.gymweights

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import org.json.JSONObject
import java.util.*

private val TEAL = Color(0xFF2EC4B6)
private val ORANGE = Color(0xFFF59E0B)
private val BLUE = Color(0xFF2EA8E0)
private val GROUPS = mapOf("legs" to "Ноги", "back" to "Спина", "chest" to "Грудь", "shoulders" to "Плечи", "arms" to "Руки")

private fun group(m: JSONObject): String {
    val n = m.optString("n").lowercase()
    return when {
        m.optString("t") == "lg" || "присед" in n || "станов" in n -> "legs"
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
    val recent = machines.flatMap { m -> m.getJSONArray("e").list().filter { now - it.optLong("d") < 172_800_000 }.map { group(m) } }
    val tired = recent.toSet()
    val load = minOf(21.0, recent.size * 1.5)
    val next = machines.groupBy(::group).minByOrNull { g -> g.value.maxOf(::last) }

    Text(date(now, "EEEE, d MMMM"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Title(if (active != null) "Идёт тренировка" else if (visits.any { date(it.optLong("s"), "yyyyMMdd") == date(now, "yyyyMMdd") }) "Отличная работа" else "Пора в зал")
    Block {
        Text(if (active != null) "В зале с ${date(active.getLong("s"), "HH:mm")}" else "Дальше по очереди", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        Text(next?.let { GROUPS[it.key] } ?: "Добавьте тренажёры", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        next?.let { Text(it.value.joinToString(" · ") { m -> m.optString("n") }, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Button({
            if (active == null) s.data.getJSONArray("visits").put(JSONObject().put("id", uid()).put("s", now).put("e", JSONObject.NULL))
            else active.put("e", if (System.currentTimeMillis() - active.getLong("s") > 43_200_000) active.getLong("s") else System.currentTimeMillis())
            s.save()
        }, Modifier.align(Alignment.End)) { Text(if (active == null) "▶  Старт" else "Закончить", fontWeight = FontWeight.Bold) }
    }
    Block {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("%.1f".format(load), fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(start = 12.dp)) {
                Text(if (load < 7) "Свежий" else if (load < 14) "Умеренно" else "Устали", fontWeight = FontWeight.Bold)
                Text("Нагрузка за 48 часов по записям", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(260.dp)) {
            val u = size.height / 100
            body(size.width * .25f, u, false, tired)
            body(size.width * .63f, u, true, tired)
            val x = size.width - 12 * density
            drawLine(Brush.verticalGradient(listOf(Color.Red, ORANGE, TEAL)), Offset(x, 5 * u), Offset(x, 95 * u), 6 * density, StrokeCap.Round)
            val y = 95 * u - (load / 21).toFloat() * 90 * u
            drawCircle(ORANGE, 9 * density, Offset(x, y))
            drawCircle(Color.White, 9 * density, Offset(x, y), style = Stroke(2 * density))
        }
    }
    Block {
        val days = visits.map { date(it.optLong("s"), "yyyyMMdd") }.toSet()
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (shift in -1..0) {
                val m = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, shift) }
                val prefix = date(m.timeInMillis, "yyyyMM")
                val offset = (m.get(Calendar.DAY_OF_WEEK) + 5) % 7
                val count = m.getActualMaximum(Calendar.DAY_OF_MONTH)
                Column(Modifier.weight(1f)) {
                    Text(date(m.timeInMillis, "LLLL"), fontWeight = FontWeight.Bold)
                    val on = MaterialTheme.colorScheme.primary
                    val off = MaterialTheme.colorScheme.outline
                    Canvas(Modifier.fillMaxWidth().aspectRatio(7f / 6f)) {
                        val c = size.width / 7
                        for (d in 1..count) {
                            val i = offset + d - 1
                            drawRoundRect(if (prefix + "%02d".format(d) in days) on else off,
                                Offset(i % 7 * c + c * .1f, i / 7 * c + c * .1f), Size(c * .8f, c * .8f), CornerRadius(c * .25f))
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.body(x: Float, u: Float, back: Boolean, tired: Set<String>) {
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
    drawOval(Color.Gray, Offset(x - 4 * u, 1 * u), Size(8 * u, 11 * u))
    pair(c("shoulders"), 9f,15f, 15f,16f, 17f,24f, 12f,23f)
    if (back) {
        pair(c("back"), .5f,13f, 8.5f,16f, .5f,30f)
        pair(c("back"), 11f,24f, 9f,39f, 1f,46f, 1f,32f)
        pair(c("legs"), .5f,48f, 10f,46f, 11f,56f, 1f,56f)
    } else {
        pair(c("chest"), .5f,17f, 9f,16f, 11.5f,24f, 6f,29f, .5f,27f)
        for (y in listOf(30f, 35f, 40f)) pair(Color.Gray, .5f,y, 6f,y, 5.5f,y + 4, .5f,y + 4)
        pair(Color.Gray, 7f,31f, 10f,27f, 8f,46f, 6.5f,44f)
    }
    pair(c("arms"), 13f,25f, 17f,25f, 19f,37f, 15f,38f)
    pair(c("arms"), 15.5f,39f, 19.5f,38f, 22f,52f, 19.5f,53f)
    pair(c("legs"), 1f,if (back) 57f else 47f, 10.5f,if (back) 57f else 47f, 8f,73f, 3f,73f)
    pair(c("legs"), 3f,76f, 8.5f,76f, 9f,83f, 6f,96f, 4f,96f)
}

@Composable
fun NavBar(tab: Int, select: (Int) -> Unit) = Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface, CircleShape).padding(4.dp)) {
        listOf("Главная", "Веса", "Зал", "Замеры", "Фото").forEachIndexed { i, n ->
            val color = if (tab == i) BLUE else MaterialTheme.colorScheme.onSurface
            Column(Modifier.weight(1f).background(if (tab == i) MaterialTheme.colorScheme.outline else Color.Transparent, CircleShape)
                .clickable { select(i) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(22.dp)) {
                    val u = size.width / 24
                    fun line(a: Float, b: Float, c: Float, d: Float, w: Float = 2.5f) = drawLine(color, Offset(a * u, b * u), Offset(c * u, d * u), w * u, StrokeCap.Round)
                    when (i) {
                        0 -> { line(3f,12f,12f,3f); line(12f,3f,21f,12f); drawRect(color, Offset(6 * u, 11 * u), Size(12 * u, 10 * u)) }
                        1 -> { line(3f,12f,21f,12f); line(6f,6f,6f,18f,3.5f); line(18f,6f,18f,18f,3.5f) }
                        2 -> { drawCircle(color, 9 * u, center, style = Stroke(2.5f * u)); line(12f,7f,12f,12f); line(12f,12f,16f,14f) }
                        3 -> { line(5f,20f,5f,13f,4f); line(12f,20f,12f,4f,4f); line(19f,20f,19f,9f,4f) }
                        else -> { drawRoundRect(color, Offset(3 * u, 6 * u), Size(18 * u, 14 * u), CornerRadius(3 * u), Stroke(2.5f * u)); drawCircle(color, 3 * u, Offset(12 * u, 13 * u)) }
                    }
                }
                Text(n, fontSize = 10.sp, color = color, maxLines = 1)
            }
        }
    }
    FilledTonalButton({ select(5) }, Modifier.padding(start = 6.dp).size(52.dp), contentPadding = PaddingValues(0.dp)) { Text("⚙", fontSize = 22.sp) }
}
