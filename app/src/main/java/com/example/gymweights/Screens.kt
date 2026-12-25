package com.example.gymweights

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.*
import kotlin.concurrent.thread

val DEF = mapOf(
    "light" to listOf("#ff5a1f","#ffffff","#f4f5f7","#ffffff","#14171c","#6b7280","#e5e7eb","#16a34a","#ef4444","#d99a00"),
    "dark" to listOf("#ccff33","#000000","#000000","#1c1d20","#f2f3f5","#9aa1ac","#2b3038","#4ade80","#f87171","#facc15"))
val KEYS = listOf("ac","on","bg","card","tx","mu","ln","up","dn","rc")
private val NAMES = listOf("Акцент","Текст на акценте","Фон","Карточки","Текст","Второстепенный текст","Линии","Рост веса","Снижение веса","Рекорд")
private val TYPES = listOf("bar" to "Штанга", "db" to "Гантели", "cb" to "Блок", "lg" to "Ноги", "bw" to "Свой вес")
private val MUSCLE_GROUPS = listOf("chest" to "Грудь", "back" to "Спина", "shoulders" to "Плечи", "arms" to "Руки", "legs" to "Ноги", "core" to "Корпус", "other" to "Другое")

private fun inferMuscleGroup(machine: JSONObject): String {
    val name = machine.optString("n").lowercase().replace("ё", "е")
    return when {
        machine.optString("t") == "lg" -> "legs"
        listOf("жим лежа", "жим гантелей", "кроссовер", "сведение рук", "отжиман").any { it in name } -> "chest"
        listOf("верхний блок", "горизонтальная тяга", "тяга в наклоне", "подтяг", "греб", "широч", "становая тяга").any { it in name } -> "back"
        listOf("жим стоя", "армейский жим", "разведение гантелей", "махи в стороны", "плеч").any { it in name } -> "shoulders"
        listOf("бицепс", "сгибание рук", "трицепс", "предплеч").any { it in name } -> "arms"
        listOf("скруч", "планка", "пресс", "корпус").any { it in name } -> "core"
        else -> "other"
    }
}

private fun muscleLabel(key: String) = MUSCLE_GROUPS.firstOrNull { it.first == key }?.second ?: "Другое"
private val PRESETS = "Жим лёжа:bar,Жим стоя:bar,Приседания:bar,Становая тяга:bar,Тяга в наклоне:bar,Бицепс гантели:db,Жим гантелей:db,Разведение гантелей:db,Верхний блок:cb,Горизонтальная тяга:cb,Кроссовер:cb,Трицепс на блоке:cb,Жим ногами:lg,Разгибание ног:lg,Сгибание ног:lg,Подъём на икры:lg,Подтягивания:bw,Брусья:bw".split(",").map { it.split(":") }

fun color(s: Store, theme: String, key: String): Color {
    val d = DEF.getValue(theme)[KEYS.indexOf(key)]
    val v = s.data.getJSONObject("settings").optJSONObject(theme)?.optString(key).orEmpty()
    return Color(android.graphics.Color.parseColor(if (v.matches(Regex("#[0-9a-fA-F]{6}"))) v else d))
}
private fun fmt(n: Double) = (Math.round(n * 100) / 100.0).toString().removeSuffix(".0").replace('.', ',')
private fun num(t: String) = t.replace(',', '.').toDoubleOrNull()
private fun day(t: Long) = date(t, "yyyy-MM-dd")
private fun dayTitle(key: String) = runCatching {
    java.text.SimpleDateFormat("yyyy-MM-dd", Locale("ru")).parse(key)?.let {
        java.text.SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(it)
    }
}.getOrNull() ?: key
private fun dur(ms: Long) = (ms / 60000).let { if (it >= 60) "${it / 60} ч ${it % 60} мин" else "$it мин" }
private fun value(e: JSONObject, m: String): Double {
    val w = e.optDouble("w"); val r = maxOf(e.optInt("r", 1), 1)
    return when (m) { "e" -> if (r > 1) w * (1 + r / 30.0) else w; "v" -> w * r; else -> w }
}

@Composable
fun Choice(options: List<Pair<String, String>>, current: String, set: (String) -> Unit) =
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (k, n) ->
            val selected = k == current
            Surface(
                onClick = { set(k) },
                shape = RoundedCornerShape(13.dp),
                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .16f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f),
                border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .7f)) else null
            ) {
                Text(
                    n,
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
        }
    }

@Composable
fun DateButton(t: Long, set: (Long) -> Unit) {
    val c = LocalContext.current
    OutlinedButton(
        onClick = {
            val d = Calendar.getInstance().apply { timeInMillis = t }
            DatePickerDialog(c, { _, y, m, n -> set(d.apply { set(y, m, n) }.timeInMillis) },
                d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH)).show()
        },
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 11.dp)
    ) { Text("◷  " + date(t, "d MMMM yyyy"), fontWeight = FontWeight.SemiBold) }
}

@Composable
fun TimeButton(label: String, t: Int?, set: (Int) -> Unit) {
    val c = LocalContext.current
    OutlinedButton(
        onClick = { TimePickerDialog(c, { _, h, m -> set(h * 60 + m) }, (t ?: 1080) / 60, (t ?: 0) % 60, true).show() },
        shape = RoundedCornerShape(14.dp)
    ) { Text(if (t == null) label else "$label  %02d:%02d".format(t / 60, t % 60)) }
}

@Composable
fun Confirm(label: String, action: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    TextButton({ if (armed) { armed = false; action() } else armed = true }) {
        Text(if (armed) "Точно? Нажмите ещё раз" else label, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun Photo(s: Store, id: String, modifier: Modifier, full: Boolean = false) {
    val image = remember(id, full) {
        val thumb = s.photo("${id}_t")
        val f = if (!full && thumb.exists()) thumb else s.photo(id)
        val o = BitmapFactory.Options().apply { inSampleSize = if (full || f == thumb) 1 else 4 }
        BitmapFactory.decodeFile(f.path, o)?.asImageBitmap()
    }
    if (image != null) Image(image, null, modifier, contentScale = if (full) ContentScale.Fit else ContentScale.Crop)
    else Box(modifier.background(Color.Gray))
}

@Composable
fun PhotoButtons(s: Store, max: Int, done: (String) -> Unit) {
    val c = LocalContext.current
    val file = File(c.cacheDir, "camera.jpg")
    val uri = FileProvider.getUriForFile(c, "com.example.gymweights.files", file)
    fun add(u: Uri) { s.addImage(u, max)?.let(done) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { ok -> if (ok) add(uri) }
    val gallery = rememberLauncherForActivityResult(GetContent()) { u -> if (u != null) add(u) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ runCatching { camera.launch(uri) } }) { Text("Снять") }
        OutlinedButton({ gallery.launch("image/*") }) { Text("Из галереи") }
    }
}

@Composable
fun Train(s: Store, open: (String) -> Unit) {
    Title("Упражнения")
    val all = s.data.getJSONArray("machines")
    var search by remember { mutableStateOf("") }
    OutlinedTextField(
        value = search,
        onValueChange = { search = it.take(50) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Поиск упражнений") },
        placeholder = { Text("Название упражнения") },
        leadingIcon = { Text("⌕", fontSize = 22.sp) },
        trailingIcon = {
            if (search.isNotEmpty()) TextButton({ search = "" }) { Text("Очистить") }
        }
    )
    val visibleMachines = all.list()
        .filter { it.optString("n").contains(search.trim(), ignoreCase = true) }
        .sortedBy { it.optString("n").lowercase() }
    if (visibleMachines.isEmpty()) {
        Text(if (search.isBlank()) "Упражнений пока нет." else "Ничего не найдено. Можно создать новое упражнение ниже.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    visibleMachines.forEach { m ->
        val es = m.getJSONArray("e").list().sortedBy { it.optLong("d") }
        val work = es.filter { it.optString("k") != "r" }
        val last = work.lastOrNull() ?: es.lastOrNull()
        Card(onClick = { open(m.getString("id")) }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!m.isNull("ph")) Photo(s, m.getString("ph"), Modifier.padding(end = 10.dp).size(48.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) { Text(m.optString("n"), fontWeight = FontWeight.Bold); Text("${es.size} зап.") }
                Column(horizontalAlignment = Alignment.End) {
                    Text(last?.let { "${fmt(it.optDouble("w"))} кг" } ?: "—", fontWeight = FontWeight.Bold)
                    if (work.size > 1) {
                        val d = value(work.last(), "e") - value(work[work.size - 2], "e")
                        val theme = if (MaterialTheme.colorScheme.background == color(s, "dark", "bg")) "dark" else "light"
                        Text(if (d > 0) "▲ рост" else if (d < 0) "▼ спад" else "= без изменений",
                            color = if (d > 0) color(s, theme, "up") else if (d < 0) color(s, theme, "dn") else Color.Gray)
                    }
                    es.filter { it.optString("k") == "r" }.maxOfOrNull { it.optDouble("w") }?.let { Text("🏆 ${fmt(it)}") }
                }
            }
        }
    }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("bar") }
    Block {
        Text("Новый тренажёр")
        Choice(PRESETS.map { it[0] to it[0] }, name) { n -> name = n; type = PRESETS.first { it[0] == n }[1] }
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Название") })
        Choice(TYPES, type) { type = it }
        Button({
            val id = uid()
            all.put(JSONObject().put("id", id).put("n", name.trim()).put("t", type).put("ph", JSONObject.NULL).put("e", JSONArray()))
            s.save(); open(id)
        }, enabled = name.isNotBlank()) { Text("Добавить") }
    }
}

@Composable
fun Chart(v: List<Double>, times: List<Long>, record: Double? = null) {
    if (v.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), Alignment.Center) {
            Text("Пока нет записей", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val line = MaterialTheme.colorScheme.primary
    val gold = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = .18f)
    val all = v + listOfNotNull(record)
    val lo = all.min(); val hi = all.max()
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text("ТЕКУЩАЯ ДИНАМИКА", fontSize = 10.sp, letterSpacing = 1.1.sp,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(fmt(v.last()), fontSize = 27.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("Максимум", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(fmt(hi), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(170.dp).padding(top = 12.dp, bottom = 6.dp)) {
        fun y(a: Double) = (size.height - 12.dp.toPx()) * (1 - (a - lo) / span).toFloat() + 6.dp.toPx()
        repeat(4) { i ->
            val yy = size.height * i / 3f
            drawLine(grid, Offset(0f, yy), Offset(size.width, yy), 1.dp.toPx())
        }
        val p = v.mapIndexed { i, a ->
            Offset(if (v.size == 1) size.width / 2 else size.width * i / (v.size - 1), y(a))
        }
        val area = Path().apply {
            moveTo(p.first().x, size.height); p.forEach { lineTo(it.x, it.y) }
            lineTo(p.last().x, size.height); close()
        }
        drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = .24f), line.copy(alpha = .01f))))
        if (p.size > 1) {
            val path = Path().apply { moveTo(p.first().x, p.first().y); p.drop(1).forEach { quadraticTo(it.x, it.y, it.x, it.y) } }
            drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        p.forEachIndexed { i, point ->
            if (i == p.lastIndex) {
                drawCircle(line.copy(alpha = .18f), 10.dp.toPx(), point)
                drawCircle(line, 5.dp.toPx(), point)
            } else drawCircle(line.copy(alpha = .7f), 3.dp.toPx(), point)
        }
        record?.let {
            drawLine(gold.copy(alpha = .8f), Offset(0f, y(it)), Offset(size.width, y(it)),
                1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(date(times.first()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(date(times.last()), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Machine(s: Store, m: JSONObject, back: () -> Unit) {
    val es = m.getJSONArray("e").list().sortedBy { it.optLong("d") }
    val work = es.filter { it.optString("k") != "r" }
    val recs = es.filter { it.optString("k") == "r" }
    val record = recs.ifEmpty { es }.maxOfOrNull { it.optDouble("w") }
    var filter by remember { mutableStateOf("a") }
    var metric by remember { mutableStateOf("w") }
    var kind by remember { mutableStateOf("w") }
    var w by remember { mutableStateOf(work.lastOrNull()?.optDouble("w")?.let(::fmt) ?: "") }
    var r by remember { mutableStateOf(work.lastOrNull()?.optString("r") ?: "") }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var rest by remember { mutableIntStateOf(0) }
    LaunchedEffect(rest) {
        if (rest > 0) {
            kotlinx.coroutines.delay(1000)
            rest -= 1
        }
    }
    val activeVisit = s.data.getJSONArray("visits").list().lastOrNull { it.isNull("e") }
    val activeVisitId = activeVisit?.optString("id")
    val sessionSets = if (activeVisitId != null) work.filter { it.optString("v") == activeVisitId } else emptyList()
    TextButton(back) { Text("← Назад") }
    Title(m.optString("n"))
    Block {
        Text("ГРУППА МЫШЦ", fontSize = 10.sp, fontWeight = FontWeight.Bold,
            letterSpacing = .8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choice(MUSCLE_GROUPS, m.optString("mg").takeIf { it.isNotBlank() } ?: inferMuscleGroup(m)) { group ->
            m.put("mg", group); s.save()
        }
        Text("Используется в аналитике нагрузки. Можно изменить вручную.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    fun setPhoto(id: String?) {
        if (!m.isNull("ph")) s.delPhoto(m.getString("ph"))
        m.put("ph", id ?: JSONObject.NULL); s.save()
    }
    if (!m.isNull("ph")) { Photo(s, m.getString("ph"), Modifier.fillMaxWidth().height(180.dp)); Confirm("Убрать фото") { setPhoto(null) } }
    PhotoButtons(s, 900) { setPhoto(it) }
    Block {
        Choice(listOf("a" to "Все", "w" to "Рабочие", "r" to "Рекордные"), filter) { filter = it }
        Choice(listOf("w" to "Вес", "e" to "1ПМ", "v" to "Объём"), metric) { metric = it }
        val shown = when (filter) { "w" -> work; "r" -> recs; else -> es }
        Chart(shown.map { value(it, metric) }, shown.map { it.optLong("d") }, record.takeIf { metric == "w" })
        Text("Рабочий: ${work.lastOrNull()?.let { fmt(it.optDouble("w")) } ?: "—"} · Рекорд: ${record?.let(::fmt) ?: "—"} · 1ПМ: ${work.maxOfOrNull { value(it, "e") }?.let(::fmt) ?: "—"}")
    }
    val sessions = work.groupBy { entry ->
        entry.optString("v").takeIf { it.isNotBlank() } ?: day(entry.optLong("d"))
    }.values.map { entries ->
        entries.sortedBy { it.optLong("d") }
    }.sortedBy { it.lastOrNull()?.optLong("d") ?: 0L }
    val bestSet = work.maxByOrNull { value(it, "e") }
    val latestSession = sessions.lastOrNull().orEmpty()
    val previousSession = sessions.getOrNull(sessions.lastIndex - 1).orEmpty()
    val latestBest = latestSession.maxOfOrNull { value(it, "e") }
    val previousBest = previousSession.maxOfOrNull { value(it, "e") }
    val sessionDelta = if (latestBest != null && previousBest != null) latestBest - previousBest else null
    Block {
        Text("ПРОГРЕСС УПРАЖНЕНИЯ", fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = .9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(bestSet?.let { fmt(it.optDouble("w")) } ?: "—", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("лучший вес, кг", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(bestSet?.let { it.optInt("r").takeIf { n -> n > 0 }?.toString() ?: "—" } ?: "—",
                    fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("повторений в лучшем подходе", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text("${work.size}", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("подходов с весом", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Сравнение с предыдущей тренировкой", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        if (sessionDelta == null) {
            Text("Для сравнения нужно минимум две тренировки с этим упражнением.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val deltaPct = previousBest?.takeIf { it > 0.0 }?.let { sessionDelta / it * 100.0 } ?: 0.0
            val sign = if (sessionDelta > 0.0001) "+" else ""
            Text("${sign}${fmt(sessionDelta)} кг к расчётному 1ПМ (${sign}${fmt(deltaPct)}%)",
                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = if (sessionDelta > 0.0001) MaterialTheme.colorScheme.primary
                    else if (sessionDelta < -0.0001) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface)
            Text("Последняя тренировка: ${latestSession.size} подходов · предыдущая: ${previousSession.size}.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("1ПМ — расчётная оценка по формуле Эпли, а не фактически проверенный максимум.",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (recs.isNotEmpty()) {
        val recordByWeight = recs.maxByOrNull { it.optDouble("w") }
        val recordByEstimate = recs.maxByOrNull { value(it, "e") }
        val chronologicalRecords = recs.sortedBy { it.optLong("d") }
        Block {
            Text("ЛИЧНЫЕ РЕКОРДЫ", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                letterSpacing = .9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(recordByWeight?.let { "${fmt(it.optDouble("w"))} кг" } ?: "—",
                        fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.tertiary)
                    Text("максимальный вес", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text(recordByEstimate?.let { "${fmt(value(it, "e"))} кг" } ?: "—",
                        fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text("лучший расчётный 1ПМ", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("${recs.size} ${if (recs.size == 1) "запись" else "записей"} рекорда",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var previousWeight = 0.0
            var previousEstimate = 0.0
            chronologicalRecords.forEachIndexed { index, entry ->
                val weight = entry.optDouble("w")
                val estimate = value(entry, "e")
                val weightDelta = if (index > 0) weight - previousWeight else null
                val estimateDelta = if (index > 0) estimate - previousEstimate else null
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${fmt(weight)} кг" +
                            (entry.optInt("r").takeIf { it > 0 }?.let { " × $it" } ?: ""),
                            fontWeight = FontWeight.SemiBold)
                        Text(date(entry.optLong("d"), if (entry.has("tm")) "d MMM yyyy, HH:mm" else "d MMMM yyyy"),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (weightDelta == null) "Первый рекорд"
                            else (if (weightDelta > 0.0001) "+" else "") + "${fmt(weightDelta)} кг",
                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = if ((weightDelta ?: 0.0) > 0.0001) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (estimateDelta != null && entry.has("r")) {
                            Text("1ПМ ${if (estimateDelta > 0.0001) "+" else ""}${fmt(estimateDelta)} кг",
                                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                previousWeight = weight
                previousEstimate = estimate
            }
            Text("Изменение сравнивается с предыдущей записью рекорда. Расчётный 1ПМ — оценка, а не проверенный максимум.",
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Block {
        Text(if (activeVisitId != null) "ТЕКУЩАЯ ТРЕНИРОВКА · ПОДХОД ${sessionSets.size + 1}" else "ЗАПИСЬ УПРАЖНЕНИЯ",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
        if (activeVisitId != null) {
            Text("${sessionSets.size} подходов уже записано", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        }
        Choice(listOf("w" to "Рабочий вес", "r" to "Рекордный вес"), kind) { kind = it }
        Number(w, "Вес, кг") { w = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-2.5 to "−2,5", 2.5 to "+2,5").forEach { (d, n) -> OutlinedButton({ w = fmt(maxOf(0.0, (num(w) ?: 0.0) + d)) }) { Text(n) } }
        }
        Number(r, "Повторения") { r = it }
        DateButton(time) { time = it }
        val kg = num(w)
        Button({
            val today = day(time) == day(System.currentTimeMillis())
            val noon = Calendar.getInstance().apply { timeInMillis = time; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }
            val o = JSONObject().put("i", uid()).put("d", if (today) System.currentTimeMillis() else noon.timeInMillis).put("w", kg)
            if (today) o.put("tm", 1)
            if (kind == "r") o.put("k", "r")
            r.toIntOrNull()?.takeIf { it > 0 }?.let { o.put("r", it) }
            if (kind != "r" && activeVisitId != null) {
                o.put("v", activeVisitId)
                o.put("set", sessionSets.size + 1)
            }
            m.getJSONArray("e").put(o); s.save()
            if (kind != "r" && activeVisitId != null) rest = 90
        }, enabled = kg != null && kg >= 0) { Text(if (kind == "r") "Сохранить рекорд" else "Сохранить подход") }
        if (rest > 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ОТДЫХ МЕЖДУ ПОДХОДАМИ", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    Text("%d:%02d".format(rest / 60, rest % 60), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton({ rest = 0 }) { Text("Сбросить") }
            }
        } else {
            Text("Таймер отдыха", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 90, 120).forEach { seconds ->
                    OutlinedButton({ rest = seconds }) { Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}") }
                }
            }
        }
        if (sessionSets.isNotEmpty()) {
            Text("Подходы этой тренировки", fontWeight = FontWeight.Bold)
            sessionSets.forEachIndexed { index, set ->
                Text("${index + 1}. ${fmt(set.optDouble("w"))} кг × ${set.optInt("r")} повт.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
    var best = -1.0
    val grown = work.filterIndexed { i, e -> val v = value(e, "e"); val up = i > 0 && v > best + 1e-9; best = maxOf(best, v); up }
    es.reversed().forEach { e ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${fmt(e.optDouble("w"))} кг" + (if (e.has("r")) " × ${e.optInt("r")} · 1ПМ ${fmt(value(e, "e"))}" else "") +
                    (if (e.optString("k") == "r") " 🏆" else "") + (if (grown.any { it === e }) " ↑ рост" else ""))
                Text(date(e.optLong("d"), if (e.has("tm")) "d MMMM yyyy, HH:mm" else "d MMMM yyyy"), fontSize = 12.sp)
            }
            TextButton({ m.put("e", JSONArray(es.filter { it !== e })); s.save() }) { Text("✕") }
        }
    }
    Confirm("Удалить тренажёр и записи") {
        if (!m.isNull("ph")) s.delPhoto(m.getString("ph"))
        s.data.put("machines", JSONArray(s.data.getJSONArray("machines").list().filter { it !== m })); s.save(); back()
    }
}

@Composable
fun History(s: Store) {
    Title("История тренировок")
    WeekBlock(s)
    val visits = s.data.getJSONArray("visits").list().sortedByDescending { it.optLong("s") }
    val machines = s.data.getJSONArray("machines").list()
    val now = System.currentTimeMillis()
    val done = visits.filter { it.optLong("e") > it.optLong("s") }
    Text("За 7 дней: ${visits.count { it.optLong("s") > now - 604_800_000 }} · Всего: ${visits.size} · Средняя длительность: " +
        if (done.isEmpty()) "—" else dur(done.sumOf { it.optLong("e") - it.optLong("s") } / done.size))

    fun setsFor(visit: JSONObject): List<Pair<JSONObject, JSONObject>> {
        val start = visit.optLong("s")
        val end = visit.optLong("e")
        val visitId = visit.optString("id")
        val sameDayCount = visits.count { day(it.optLong("s")) == day(start) }
        return machines.flatMap { machine ->
            machine.getJSONArray("e").list().filter { entry ->
                if (entry.optString("k") == "r") return@filter false
                if (entry.has("v")) entry.optString("v") == visitId
                else if (entry.optInt("tm") == 1 && end > start) entry.optLong("d") in start..end
                else sameDayCount == 1 && day(entry.optLong("d")) == day(start)
            }.map { machine to it }
        }.sortedBy { it.second.optLong("d") }
    }
    fun volume(sets: List<Pair<JSONObject, JSONObject>>) = sets.sumOf {
        it.second.optDouble("w") * maxOf(0, it.second.optInt("r"))
    }

    val currentWeek = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
    }
    val weekStarts = (7 downTo 0).map { offset ->
        (currentWeek.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, -offset) }.timeInMillis
    }
    val weeklyVolume = weekStarts.map { start ->
        val end = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.WEEK_OF_YEAR, 1) }.timeInMillis
        visits.filter { it.optLong("s") >= start && it.optLong("s") < end }.sumOf { volume(setsFor(it)) }
    }
    var shift by remember { mutableIntStateOf(0) }
    val month = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, shift)
    }
    val periodStart = month.timeInMillis
    val nextPeriodStart = (month.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
    val previousPeriodStart = (month.clone() as Calendar).apply { add(Calendar.MONTH, -1) }.timeInMillis
    val monthVisits = visits.filter { it.optLong("s") >= periodStart && it.optLong("s") < nextPeriodStart }
    val previousVisits = visits.filter { it.optLong("s") >= previousPeriodStart && it.optLong("s") < periodStart }
    val monthSets = monthVisits.flatMap(::setsFor)
    val previousSets = previousVisits.flatMap(::setsFor)
    val previousVolume = volume(previousSets)
    fun changeLabel(current: Double, previous: Double, unit: String): String {
        val delta = current - previous
        val sign = if (delta > 0) "+" else ""
        val percent = if (previous > 0.0) " (${if (delta > 0) "+" else ""}${fmt(delta / previous * 100)}%)" else ""
        return "$sign${fmt(delta)} $unit$percent"
    }
    fun muscle(machine: JSONObject): String {
        val saved = machine.optString("mg")
        val key = saved.takeIf { value -> MUSCLE_GROUPS.any { it.first == value } } ?: inferMuscleGroup(machine)
        return muscleLabel(key)
    }
    val muscleVolume = monthSets.groupBy { muscle(it.first) }
        .mapValues { (_, entries) -> volume(entries) }
        .toList().sortedByDescending { it.second }
    val monthVolume = volume(monthSets)
    val averageSessionVolume = if (monthVisits.isNotEmpty()) monthVolume / monthVisits.size else 0.0
    val personalRecords = machines.flatMap { machine ->
        machine.getJSONArray("e").list()
            .filter { it.optString("k") == "r" }
            .map { machine to it }
    }
    val bestPersonalRecord = personalRecords.maxByOrNull { it.second.optDouble("w") }

    Block {
        Text("СТАТИСТИКА ЗАЛА", fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = .9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ shift-- }) { Text("‹") }
            Text(date(month.timeInMillis, "LLLL yyyy"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            TextButton({ if (shift < 0) shift++ }) {
                Text("›", color = if (shift < 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${monthVisits.size}", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("посещений зала за месяц", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text("${monthSets.size}", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("подходов с весом", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(fmt(monthVolume), fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("общий объём, кг за месяц", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(fmt(averageSessionVolume), fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("средний объём за тренировку, кг", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("СРАВНЕНИЕ С ПРОШЛЫМ МЕСЯЦЕМ", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                letterSpacing = .7.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Тренировки: ${changeLabel(monthVisits.size.toDouble(), previousVisits.size.toDouble(), "шт.")}",
                fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("Рабочие подходы: ${changeLabel(monthSets.size.toDouble(), previousSets.size.toDouble(), "шт.")}",
                fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("Объём: ${changeLabel(monthVolume, previousVolume, "кг")}",
                fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (previousVisits.isEmpty()) {
                Text("За предыдущий месяц тренировок не найдено — сравнение начнётся после появления данных.",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${personalRecords.size}", fontSize = 23.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary)
                Text("записей личных рекордов", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(bestPersonalRecord?.let { fmt(it.second.optDouble("w")) + " кг" } ?: "—",
                    fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(bestPersonalRecord?.first?.optString("n", "Лучший результат") ?: "лучший рекорд",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2)
            }
        }
        Text("Сколько килограммов поднято за неделю", fontWeight = FontWeight.SemiBold)
        Chart(weeklyVolume, weekStarts)
        Text("Какие группы мышц тренировались в этом месяце",
            fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        if (muscleVolume.isEmpty()) {
            Text("Добавляй рабочие подходы — здесь появится статистика.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        } else {
            val maxMuscle = muscleVolume.maxOf { it.second }.coerceAtLeast(1.0)
            muscleVolume.forEach { (name, amount) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("${fmt(amount)} кг", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(Modifier.fillMaxWidth().height(7.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))) {
                        Box(Modifier.fillMaxWidth((amount / maxMuscle).toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)))
                    }
                }
            }
        }
        Text("Группа задаётся в карточке упражнения. Для старых записей используется осторожное предположение по названию и типу; нераспознанные упражнения попадают в «Другое».",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val prefix = date(month.timeInMillis, "yyyy-MM")
    val dailyStats = visits.groupBy { day(it.optLong("s")) }.mapValues { (_, dayVisits) ->
        val daySets = dayVisits.flatMap(::setsFor)
        dayVisits.size to volume(daySets)
    }
    val marked = dailyStats.keys
    var selectedDay by remember { mutableStateOf<String?>(null) }
    var exerciseFilter by remember { mutableStateOf("all") }
    val exerciseOptions = machines.map { machine ->
        val id = machine.optString("id")
        val name = machine.optString("n", "Упражнение")
        (id.ifBlank { "name:$name" }) to name
    }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    fun matchesExercise(pair: Pair<JSONObject, JSONObject>): Boolean {
        if (exerciseFilter == "all") return true
        val machine = pair.first
        val key = machine.optString("id").ifBlank { "name:${machine.optString("n", "Упражнение")}" }
        return key == exerciseFilter
    }
    val visibleVisits = visits.filter { visit ->
        (selectedDay == null || day(visit.optLong("s")) == selectedDay) &&
            (exerciseFilter == "all" || setsFor(visit).any { matchesExercise(it) })
    }
    val monthMaxVolume = dailyStats.filterKeys { it.startsWith(prefix) }
        .values.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    val selectedDayVisits = selectedDay?.let { key ->
        visits.filter { day(it.optLong("s")) == key }
    }.orEmpty()
    val selectedDaySets = selectedDayVisits.flatMap(::setsFor)
    val selectedDayDuration = selectedDayVisits.filter { it.optLong("e") > it.optLong("s") }
        .sumOf { it.optLong("e") - it.optLong("s") }
    Block {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ shift-- }) { Text("‹") }
            Text(date(month.timeInMillis, "LLLL yyyy"), Modifier.weight(1f))
            TextButton({ shift++ }) { Text("›") }
        }
        val offset = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val cells = listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс") + List(offset) { "" } + (1..month.getActualMaximum(Calendar.DAY_OF_MONTH)).map { "$it" }
        cells.chunked(7).forEach { week ->
            Row {
                (week + List(7 - week.size) { "" }).forEach { d ->
                    val dateKey = d.toIntOrNull()?.let { "$prefix-%02d".format(it) }
                    val stats = dateKey?.let { dailyStats[it] }
                    val selected = dateKey != null && dateKey == selectedDay
                    Column(
                        Modifier.weight(1f).padding(vertical = 2.dp)
                            .height(58.dp)
                            .border(
                                width = if (dateKey == day(now)) 2.dp else 0.dp,
                                color = if (dateKey == day(now)) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(11.dp)
                            )
                            .background(
                                when {
                                    selected -> MaterialTheme.colorScheme.tertiary
                                    stats != null -> MaterialTheme.colorScheme.primary.copy(
                                        alpha = (0.12 + 0.38 * (stats.second / monthMaxVolume)).toFloat()
                                            .coerceIn(0.12f, 0.5f)
                                    )
                                    else -> Color.Transparent
                                }, RoundedCornerShape(11.dp)
                            )
                            .clickable { if (dateKey != null) selectedDay = dateKey },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(d, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            color = when {
                                selected -> MaterialTheme.colorScheme.onTertiary
                                dateKey == day(now) -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            })
                        if (stats != null) {
                            Text("${stats.first} тр.", fontSize = 8.sp,
                                color = if (selected) MaterialTheme.colorScheme.onTertiary
                                    else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold)
                            if (stats.second > 0) Text("${fmt(stats.second)} кг", fontSize = 7.sp,
                                color = if (selected) MaterialTheme.colorScheme.onTertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Занятия отмечены цветом", fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Число — тренировки · кг — рабочий объём",
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    selectedDay?.let { selected ->
        AlertDialog(
            onDismissRequest = { selectedDay = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(dayTitle(selected), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    if (selected == day(now)) Text("Сегодня", color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                if (selectedDayVisits.isEmpty()) {
                    Text("В этот день тренировок нет.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("${selectedDayVisits.size}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("тренировок", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${selectedDaySets.size}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("подходов", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${fmt(volume(selectedDaySets))}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("объём, кг", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (selectedDayDuration > 0) {
                            Text("Длительность: ${dur(selectedDayDuration)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ selectedDay = null }) { Text("Закрыть") } }
        )
    }

    var time by remember { mutableLongStateOf(now) }
    var from by remember { mutableStateOf<Int?>(null) }
    var to by remember { mutableStateOf<Int?>(null) }
    Block {
        Text("Добавить посещение вручную")
        DateButton(time) { time = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { TimeButton("Пришёл", from) { from = it }; TimeButton("Ушёл", to) { to = it } }
        Button({
            fun at(min: Int) = Calendar.getInstance().apply {
                timeInMillis = time; set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60); set(Calendar.SECOND, 0)
            }.timeInMillis
            val start = at(from!!)
            s.data.getJSONArray("visits").put(JSONObject().put("id", uid()).put("s", start).put("e", maxOf(start, to?.let(::at) ?: start)))
            from = null; to = null; s.save()
        }, enabled = from != null) { Text("Добавить") }
    }

    Block {
        Text("ФИЛЬТР ПО УПРАЖНЕНИЮ", fontSize = 10.sp, fontWeight = FontWeight.Bold,
            letterSpacing = .8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choice(listOf("all" to "Все упражнения") + exerciseOptions, exerciseFilter) { exerciseFilter = it }
        if (selectedDay != null || exerciseFilter != "all") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Найдено тренировок: ${visibleVisits.size}", Modifier.weight(1f),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ selectedDay = null; exerciseFilter = "all" }) { Text("Сбросить фильтры") }
            }
        }
    }
    if (exerciseFilter != "all") {
        val exerciseHistory = visits.asReversed().mapNotNull { visit ->
            val exerciseSets = setsFor(visit).filter { matchesExercise(it) }
            if (exerciseSets.isEmpty()) null else Triple(
                visit.optLong("s"),
                exerciseSets.maxOfOrNull { value(it.second, "e") } ?: 0.0,
                volume(exerciseSets)
            )
        }
        Block {
            Text("ДИНАМИКА УПРАЖНЕНИЯ", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                letterSpacing = .9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(exerciseOptions.firstOrNull { it.first == exerciseFilter }?.second ?: "Выбранное упражнение",
                fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (exerciseHistory.isEmpty()) {
                Text("Недостаточно данных для графика.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val best = exerciseHistory.maxOf { it.second }
                val latest = exerciseHistory.last()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(fmt(latest.second), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("расчётный 1ПМ, кг", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(fmt(latest.third), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("объём последней тренировки, кг", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Динамика расчётного 1ПМ · кг", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Chart(exerciseHistory.map { it.second }, exerciseHistory.map { it.first }, best)
                Text("Объём по тренировкам · кг", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Chart(exerciseHistory.map { it.third }, exerciseHistory.map { it.first })
                Text("1ПМ рассчитывается по рабочим подходам и не является фактически проверенным максимумом.",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (visibleVisits.isEmpty()) {
        Text(if (selectedDay != null) "За выбранную дату подходящих тренировок нет." else "Тренировок с этим упражнением пока нет.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    visibleVisits.forEach { visit ->
        val index = visits.indexOf(visit)
        val start = visit.optLong("s")
        val allSets = setsFor(visit)
        val sets = allSets.filter { matchesExercise(it) }
        val totalVolume = volume(sets)
        val previousData = visits.drop(index + 1).firstNotNullOfOrNull { candidate ->
            val candidateSets = setsFor(candidate).filter { matchesExercise(it) }
            candidateSets.takeIf { it.isNotEmpty() }?.let { candidate to it }
        }
        val previousSets = previousData?.second
        val previousVolume = previousSets?.let(::volume)
        var expanded by remember(visit.optString("id").ifBlank { start.toString() }) { mutableStateOf(index == 0) }
        Block {
            Text(date(start, "d MMMM yyyy"), fontWeight = FontWeight.Bold)
            Text(date(start, "HH:mm") + when {
                visit.isNull("e") -> " · идёт"
                visit.optLong("e") > start -> " – ${date(visit.optLong("e"), "HH:mm")} · ${dur(visit.optLong("e") - start)}"
                else -> ""
            }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("${sets.size}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("подходов", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text("${fmt(totalVolume)} кг", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("объём", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text("${sets.map { it.first.optString("id").ifBlank { it.first.optString("n") } }.distinct().size}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("упражнений", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Свернуть детали  ↑" else "Упражнения и сравнение  ↓")
            }
            if (expanded) {
                if (previousSets != null && sets.isNotEmpty()) {
                    val previousDate = previousData?.first?.optLong("s") ?: 0L
                    val delta = totalVolume - (previousVolume ?: 0.0)
                    val percent = if ((previousVolume ?: 0.0) > 0) delta / (previousVolume ?: 1.0) * 100 else null
                    Text("К предыдущей тренировке (${date(previousDate, "d MMM")}): ${if (delta > 0) "+" else ""}${fmt(delta)} кг" +
                        (percent?.let { " (${if (it > 0) "+" else ""}${fmt(it)}%)" } ?: ""),
                        color = if (delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontSize = 12.sp)
                }
                if (sets.isEmpty()) {
                    Text("Подходы для этого посещения не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                } else {
                    sets.groupBy { it.first.optString("id").ifBlank { it.first.optString("n", "Упражнение") } }.values.forEach { exerciseSets ->
                        val machine = exerciseSets.first().first
                        val name = machine.optString("n", "Упражнение")
                        val machineId = machine.optString("id")
                        val previousExerciseSets = previousSets.orEmpty().filter { pair ->
                            val previousMachine = pair.first
                            if (machineId.isNotBlank()) previousMachine.optString("id") == machineId
                            else previousMachine.optString("n") == name
                        }
                        val currentBest = exerciseSets.maxOfOrNull { value(it.second, "e") }
                        val previousExerciseBest = previousExerciseSets.maxOfOrNull { value(it.second, "e") }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val exerciseVolume = volume(exerciseSets)
                            val previousExerciseVolume = if (previousExerciseSets.isNotEmpty()) volume(previousExerciseSets) else null
                            Text(name, fontWeight = FontWeight.SemiBold)
                            Text("${exerciseSets.size} подходов · объём ${fmt(exerciseVolume)} кг",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            if (previousExerciseVolume != null) {
                                val volumeDelta = exerciseVolume - previousExerciseVolume
                                val volumePercent = if (previousExerciseVolume > 0) volumeDelta / previousExerciseVolume * 100 else null
                                Text("Объём к прошлой тренировке: ${if (volumeDelta > 0) "+" else ""}${fmt(volumeDelta)} кг" +
                                    (volumePercent?.let { " (${if (it > 0) "+" else ""}${fmt(it)}%)" } ?: ""),
                                    color = if (volumeDelta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    fontSize = 11.sp)
                            }
                            if (currentBest != null && previousExerciseBest != null && previousExerciseBest > 0.0) {
                                val change = currentBest - previousExerciseBest
                                val percent = change / previousExerciseBest * 100.0
                                Text("Расчётный 1ПМ: ${fmt(currentBest)} кг · к прошлой тренировке: ${if (change > 0) "+" else ""}${fmt(change)} кг (${if (percent > 0) "+" else ""}${fmt(percent)}%)",
                                    color = if (change >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    fontSize = 11.sp)
                            }
                            exerciseSets.forEachIndexed { setIndex, pair ->
                                val entry = pair.second
                                Text("${setIndex + 1}. ${fmt(entry.optDouble("w"))} кг × ${entry.optInt("r")} повт.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            Confirm("Удалить посещение") {
                s.data.put("visits", JSONArray(visits.filter { it !== visit }))
                s.save()
            }
        }
    }
}

@Composable
fun Stats(s: Store) {
    Title("Замеры тела")
    val body = s.data.getJSONObject("body")
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DateButton(time) { time = it }
    fun list(k: String) = (body.optJSONArray(k) ?: JSONArray()).list().sortedBy { it.optLong("d") }
    val w = list("bw").lastOrNull()?.optDouble("v"); val h = list("ht").lastOrNull()?.optDouble("v")
    if (w != null && h != null && h > 0) {
        val b = w / (h / 100) / (h / 100)
        Block { Text("Индекс массы тела: ${fmt(b)} — ${if (b < 18.5) "ниже нормы" else if (b < 25) "норма" else if (b < 30) "выше нормы" else "ожирение"}") }
    }
    listOf("bw" to "Вес тела, кг", "ht" to "Рост, см", "arm" to "Руки, см", "fa" to "Предплечья, см", "sh" to "Плечи, см",
        "ch" to "Грудь, см", "wa" to "Талия, см", "lg" to "Ноги, см", "cf" to "Икры, см").forEach { (k, title) ->
        key(k) {
            val es = list(k)
            var v by remember { mutableStateOf("") }
            var history by remember { mutableStateOf(false) }
            Block {
                val delta = if (es.size > 1) es.last().optDouble("v") - es[0].optDouble("v") else null
                Text("$title: ${es.lastOrNull()?.let { fmt(it.optDouble("v")) } ?: "—"}" + (delta?.let { " (с начала ${if (it > 0) "+" else ""}${fmt(it)})" } ?: ""), fontWeight = FontWeight.Bold)
                if (es.isNotEmpty()) Chart(es.map { it.optDouble("v") }, es.map { it.optLong("d") })
                Number(v, "Новое значение") { v = it }
                Row {
                    val n = num(v)
                    Button({
                        val a = body.optJSONArray(k) ?: JSONArray().also { body.put(k, it) }
                        a.put(JSONObject().put("i", uid()).put("d", time).put("v", n)); v = ""; s.save()
                    }, enabled = n != null && n > 0) { Text("Сохранить") }
                    TextButton({ history = !history }) { Text("История (${es.size})") }
                }
                if (history) es.reversed().forEach { e ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${date(e.optLong("d"), "d MMMM yyyy")}: ${fmt(e.optDouble("v"))}", Modifier.weight(1f))
                        TextButton({ body.put(k, JSONArray(es.filter { it !== e })); s.save() }) { Text("✕") }
                    }
                }
            }
        }
    }
}

@Composable
fun Photos(s: Store) {
    Title("Фото")
    val photos = s.data.getJSONArray("photos").list().sortedByDescending { it.optLong("d") }
    var view by remember { mutableStateOf<String?>(null) }
    PhotoButtons(s, 1600) { s.data.getJSONArray("photos").put(JSONObject().put("id", it).put("d", System.currentTimeMillis())); s.save() }
    photos.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p ->
                Column(Modifier.weight(1f).clickable { view = p.getString("id") }) {
                    Photo(s, p.getString("id"), Modifier.fillMaxWidth().aspectRatio(.75f))
                    Text(date(p.optLong("d"), "dd.MM.yy HH:mm"), fontSize = 11.sp)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    photos.find { it.optString("id") == view }?.let { p ->
        Dialog({ view = null }) {
            Block {
                Photo(s, p.getString("id"), Modifier.fillMaxWidth().height(420.dp), true)
                Text(date(p.optLong("d"), "d MMMM yyyy, HH:mm"))
                TextButton({ view = null }) { Text("Закрыть") }
                Confirm("Удалить фото") {
                    s.delPhoto(p.getString("id")); s.data.put("photos", JSONArray(photos.filter { it !== p })); view = null; s.save()
                }
            }
        }
    }
}

@Composable
fun Settings(s: Store) {
    val c = LocalContext.current
    val st = s.data.getJSONObject("settings")
    var msg by remember { mutableStateOf("") }
    var apk by remember { mutableStateOf<String?>(null) }
    var withPhotos by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    var theme by remember { mutableStateOf("dark") }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { u ->
        if (u != null) msg = runCatching { s.export(u, withPhotos) }
            .fold({ "Копия сохранена" }, { it.message?.takeIf(String::isNotBlank) ?: "Ошибка сохранения" })
    }
    val pick = rememberLauncherForActivityResult(OpenDocument()) { u -> if (u != null) msg = s.import(u) }
    val storage = s.diagnostics()
    Title("Настройки")
    Block {
        Text("Тема")
        Choice(listOf("auto" to "Авто", "light" to "Светлая", "dark" to "Тёмная"), st.optString("mode", "dark")) { st.put("mode", it); s.save() }
    }
    Block {
        Text("Цвета")
        Choice(listOf("light" to "Светлая", "dark" to "Тёмная"), theme) { theme = it }
        fun put(t: String, k: String, v: String) { (st.optJSONObject(t) ?: JSONObject().also { st.put(t, it) }).put(k, v); s.save() }
        Text("Быстрый выбор акцента")
        Choice(listOf("#ff5a1f" to "Оранжевый", "#2563eb" to "Синий", "#16a34a" to "Зелёный", "#7c3aed" to "Фиолетовый", "#db2777" to "Розовый", "#0d9488" to "Бирюзовый"), "") {
            put("light", "ac", it); put("dark", "ac", it)
        }
        KEYS.forEachIndexed { i, k ->
            key(theme, k, color(s, theme, k)) {
                var v by remember { mutableStateOf(st.optJSONObject(theme)?.optString(k)?.ifEmpty { null } ?: DEF.getValue(theme)[i]) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 8.dp).size(28.dp).background(color(s, theme, k), CircleShape).border(1.dp, Color.Gray, CircleShape))
                    OutlinedTextField(v, { v = it.take(7); if (v.matches(Regex("#[0-9a-fA-F]{6}"))) put(theme, k, v) }, label = { Text(NAMES[i]) }, singleLine = true)
                }
            }
        }
        Confirm("Сбросить цвета этой темы") { st.remove(theme); s.save() }
    }
    Block {
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(withPhotos, { withPhotos = it }); Text("Включить фотографии") }
        Button({ save.launch("gym-backup.json") }) { Text("Экспорт копии") }
        Button({ pick.launch(arrayOf("*/*")) }) { Text("Импорт из файла (заменит данные)") }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Или вставьте текст копии") }, maxLines = 4)
        Button({ msg = s.importText(text) }, enabled = text.isNotBlank()) { Text("Импорт из текста") }
        Confirm("Вернуть настройки по умолчанию") { s.data.put("settings", JSONObject()); s.save() }
        Confirm("Удалить все данные") { s.wipe() }
    }
    Block {
        Text("СОСТОЯНИЕ ХРАНИЛИЩА", fontWeight = FontWeight.Bold, fontSize = 11.sp,
            letterSpacing = .8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Файл gym-weights.json: ${if (storage.dataFileFound) "найден" else "не найден"}")
        Text("Файлы фотографий: ${storage.photoFiles}")
        Text("Ссылки на фотографии: ${storage.referencedPhotos}")
        Text("Отсутствующие или повреждённые фотографии: ${storage.missingPhotos}",
            color = if (storage.missingPhotos > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        if (storage.dataBroken) {
            Text("Хранилище помечено как повреждённое. Сохранение заблокировано до успешного импорта копии.",
                color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        Text("Диагностика ниже показывает нативные файлы. При первом запуске приложение отдельно пытается безопасно перенести данные из старого WebView localStorage и IndexedDB; исходное хранилище при этом не удаляется.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
    Block {
        Text("Weight Tracking for the Gym", fontWeight = FontWeight.Bold)
        Text("Версия ${BuildConfig.VERSION_NAME}")
        Text("Номер сборки: ${BuildConfig.VERSION_CODE}")
        Text("Дата сборки: ${BuildConfig.BUILD_DATE}")
        Button({
            msg = "Проверяю GitHub…"
            apk = null
            thread {
                val result = runCatching {
                    val connection = (java.net.URL("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest").openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "GymWeights-Android")
                    }
                    val json = connection.inputStream.bufferedReader().use { it.readText() }.let(::JSONObject)
                    connection.disconnect()
                    val tag = json.optString("tag_name").removePrefix("v")
                    val parts = tag.split(".")
                    require(parts.size == 3 && parts.all { it.toIntOrNull() != null }) { "Некорректная версия релиза" }
                    val releaseCode = parts[0].toInt() * 10000 + parts[1].toInt() * 100 + parts[2].toInt()
                    val assets = json.optJSONArray("assets") ?: JSONArray()
                    val download = (0 until assets.length()).map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                        ?.optString("browser_download_url")
                        ?.takeIf { it.startsWith("https://") }
                    Triple(tag, releaseCode, download)
                }.getOrNull()
                apk = result?.takeIf { it.second > BuildConfig.VERSION_CODE }?.third
                msg = when {
                    result == null -> "Не удалось проверить релиз GitHub"
                    result.second <= BuildConfig.VERSION_CODE -> "Установлена последняя версия"
                    result.third == null -> "Релиз найден, но APK отсутствует"
                    else -> "Доступна версия ${result.first}"
                }
            }
        }) { Text("Проверить обновление") }
        apk?.let { url -> Button({ c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text("Скачать APK") } }
    }
    Text(msg)
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        OutlinedButton(
            onClick = {
                c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/W0nez")))
            },
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("◉  GitHub", fontWeight = FontWeight.SemiBold)
        }
    }
}
