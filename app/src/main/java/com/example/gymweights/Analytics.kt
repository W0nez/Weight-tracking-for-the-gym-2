package com.example.gymweights

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.util.*

val LEVEL_COLORS = listOf(Color(0xFF4FA8B8), Color(0xFF2FB35A), Color(0xFF9BD94A), Color(0xFFF2D12E), Color(0xFFF28C28), Color(0xFFE5413A))
val LEVEL_NAMES = listOf("есть нагрузка (мало данных для уровня)", "низкая", "умеренная", "повышенная", "высокая", "очень высокая")
private val GRAY = Color(0xFFDADCE0); private val INK = Color(0xFF2A2D31); private val MUTED = Color(0xFF9CA1A8)

private fun n1(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else "%.1f".format(d)

private fun colorsOf(loads: Map<String, MuscleLoad>, levelOf: (String) -> Int) =
    loads.filter { it.value.total > 0 }.mapValues { LEVEL_COLORS[levelOf(it.key)] }

/** Горизонтальная шкала нагрузки: от низкой (зелёный) до очень высокой (красный). */
@Composable
fun Legend(unknown: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(10.dp).background(Brush.horizontalGradient(LEVEL_COLORS.drop(1)), CircleShape))
}

@Composable
fun MuscleDialog(id: String, ml: MuscleLoad?, level: Int, period: String, note: String?, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    confirmButton = { TextButton(onClose) { Text("Закрыть") } },
    title = { Text(MUSCLE_NAMES[id] ?: id) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ml == null || ml.total <= 0) Text("$period мышца не нагружалась по записям.")
            else {
                Text("Уровень: ${LEVEL_NAMES[level]}", fontWeight = FontWeight.Bold)
                if (note != null) Text(note, fontSize = 11.sp, lineHeight = 16.sp, color = MUTED)
                Text("Условная нагрузка: ${n1(ml.total)} (подходы × участие × интенсивность)", fontSize = 12.sp, lineHeight = 17.sp)
                ml.parts.values.sortedByDescending { it.load }.forEach { p ->
                    val share = (p.load / ml.total * 100).toInt()
                    Column {
                        Text(p.exercise, fontWeight = FontWeight.Medium)
                        Text("${p.sets} подх. · ${p.reps} повт." +
                            (if (p.weights.isNotEmpty()) " · вес ${n1(p.weights.first())}" + (if (p.weights.size > 1) "–${n1(p.weights.last())}" else "") + " кг" else "") +
                            (if (p.tonnage > 0) " · объём ${n1(p.tonnage)} кг" else "") + " · вклад $share%", fontSize = 12.sp, lineHeight = 17.sp)
                        Text(p.how, fontSize = 10.sp, lineHeight = 15.sp, color = MUTED)
                    }
                }
            }
        }
    }
)

@Composable
fun LastWorkoutCard(s: Store) {
    val now = System.currentTimeMillis()
    val ws = Load.workouts(s.data, now); val best = Load.bestMap(s.data)
    val shown = ws.lastOrNull { it.active } ?: ws.lastOrNull { !it.active }
    val loads = shown?.let { Load.compute(it.sets, best) } ?: emptyMap()
    val hist = Load.history(ws, best, shown, now)
    val levelOf = { m: String -> Load.level(loads[m]?.total ?: 0.0, hist[m].orEmpty(), 3, Load.SESSION_STEPS) }
    val noteOf = { m: String -> Load.samples(hist[m].orEmpty()).let { n -> if (n >= 3) null else "Оценка предварительная: по общим ориентирам числа эффективных подходов. Личная оценка появится после 3 завершённых тренировок с этой мышцей (сейчас: $n)." } }
    var picked by remember { mutableStateOf<String?>(null) }
    val colors = colorsOf(loads, levelOf)
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF202226))) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (shown?.active == true) "ТЕКУЩАЯ ТРЕНИРОВКА" else "ЧТО ТРЕНИРОВАЛОСЬ ЗА ПОСЛЕДНЮЮ ТРЕНИРОВКУ", color = MUTED, fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(when {
                shown == null -> "Завершённых тренировок пока нет"
                shown.active -> "Записано подходов: ${shown.sets.size}"
                shown.virtual -> "${date(shown.start, "d MMMM")} · записей: ${shown.sets.size} (тренировка не отмечена кнопкой СТАРТ)"
                else -> "${date(shown.start, "d MMMM")} · подходов: ${shown.sets.size}"
            }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp)
            BodyMap(colors, GRAY, INK, onTap = { picked = it })
            Legend()
            Text("Нажмите на мышцу, чтобы увидеть упражнения и вклад каждого.", color = MUTED, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
    picked?.let { MuscleDialog(it, loads[it], levelOf(it), "В последней тренировке", noteOf(it)) { picked = null } }
}

@Composable
fun WeekBlock(s: Store) {
    val now = System.currentTimeMillis()
    val ws = Load.workouts(s.data, now); val best = Load.bestMap(s.data)
    val w0 = Load.weekStart(now)
    val weeks = (0..3).map { Load.forRange(ws, Load.addWeeks(w0, -it), Load.addWeeks(w0, -it + 1), best) }
    val cur = weeks[0]
    val hist = cur.keys.associateWith { m -> weeks.drop(1).map { it[m]?.total ?: 0.0 } }
    val levelOf = { m: String -> Load.level(cur[m]?.total ?: 0.0, hist[m].orEmpty(), 2, Load.WEEK_STEPS) }
    val noteOf = { m: String -> Load.samples(hist[m].orEmpty()).let { n -> if (n >= 2) null else "Оценка предварительная: по общим недельным ориентирам. Личная оценка появится после 2 прошлых недель с нагрузкой на эту мышцу (сейчас: $n)." } }
    val totals = weeks.map { w -> w.values.sumOf { it.total } }
    var picked by remember { mutableStateOf<String?>(null) }
    val colors = colorsOf(cur, levelOf)
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF202226))) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("ЧТО ТРЕНИРОВАЛОСЬ ЗА ПОСЛЕДНЮЮ НЕДЕЛЮ", color = MUTED, fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("${date(w0, "d MMM")} – ${date(Load.addWeeks(w0, 1) - 1, "d MMM")} (с понедельника)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp)
            BodyMap(colors, GRAY, INK, onTap = { picked = it })
            Legend()
            val top = cur.values.sortedByDescending { it.total }.take(5)
            if (top.isNotEmpty()) Text("Больше всего: " + top.joinToString(" · ") { "${MUSCLE_NAMES[it.muscle]} ${n1(it.total)}" }, color = Color(0xFFB4B8BE), fontSize = 12.sp, lineHeight = 17.sp)
            val prev = totals[1]
            Text(when {
                totals[0] <= 0 -> "На этой неделе завершённых тренировок пока нет."
                prev <= 0 -> "Прошлая неделя: тренировок не было. Всего за эту неделю: ${n1(totals[0])}."
                else -> "К прошлой неделе: ${if (totals[0] >= prev) "+" else "−"}${n1(Math.abs(totals[0] - prev) / prev * 100)}% (${n1(prev)} → ${n1(totals[0])})"
            }, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
            Text("Четыре недели: " + totals.mapIndexed { i, t -> "${listOf("эта", "−1", "−2", "−3")[i]}: ${n1(t)}" }.joinToString(" · "), color = MUTED, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
    picked?.let { MuscleDialog(it, cur[it], levelOf(it), "На этой неделе", noteOf(it)) { picked = null } }
}
