package com.example.gymweights

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

/** Упражнение единой базы. muscles: id мышцы -> коэффициент участия K. */
data class Ex(val id: String, val name: String, val alts: List<String>, val muscles: Map<String, Double>, val type: String)
class Resolved(val ex: Ex?, val muscles: Map<String, Double>, val how: String)

object ExerciseDb {
    // id|название|альтернативные названия|мышца:K,...|тип
    private const val RAW = """
bench|Жим штанги лёжа|жим лёжа;жим штанги;жим от груди|chest:1,triceps:.5,delt_f:.4,serratus:.2|bar
dbpress|Жим гантелей лёжа|жим гантелей;жим гантели|chest:1,triceps:.45,delt_f:.4,serratus:.2|db
incline|Жим штанги под углом|жим на наклонной скамье;жим на наклонной|chest:.9,delt_f:.6,triceps:.45|bar
fly|Разведение гантелей лёжа|разведение гантелей;разводка гантелей|chest:1,delt_f:.3,serratus:.2|db
cross|Кроссовер|сведение рук в кроссовере;сведение на блоках|chest:1,delt_f:.3,serratus:.25|cb
pec|Сведение рук в тренажёре|бабочка;пек дек|chest:1,delt_f:.3|cb
dips|Отжимания на брусьях|брусья|chest:.7,triceps:.8,delt_f:.5|bw
pushup|Отжимания|отжимания от пола|chest:.8,triceps:.5,delt_f:.4,serratus:.3|bw
ohp|Жим штанги стоя|армейский жим;жим стоя|delt_f:1,triceps:.5,delt_r:.3,trap:.3|bar
dbohp|Жим гантелей сидя|жим гантелей над головой|delt_f:1,triceps:.45,delt_r:.3,trap:.25|db
lateral|Махи гантелей в стороны|махи в стороны|delt_f:.6,delt_r:.4,trap:.3|db
reardelt|Разведение гантелей в наклоне|задние дельты;обратные разведения|delt_r:1,rotator:.4,trap:.4|db
shrug|Шраги|шраги с гантелями;шраги со штангой|trap:1,neck:.3,forearm:.3|db
pullup|Подтягивания|подтягивания широким хватом|lats:1,biceps:.6,rotator:.4,delt_r:.3,forearm:.4|bw
latpull|Верхний блок|тяга верхнего блока;тяга сверху|lats:1,biceps:.5,rotator:.35,delt_r:.3,forearm:.3|cb
row|Тяга штанги в наклоне|тяга в наклоне;тяга штанги|lats:.8,rotator:.6,trap:.5,delt_r:.5,biceps:.5,lowback:.4|bar
cablerow|Горизонтальная тяга|тяга нижнего блока;горизонтальный блок|lats:.8,rotator:.6,trap:.5,delt_r:.4,biceps:.5|cb
dbrow|Тяга гантели одной рукой|тяга гантели в наклоне|lats:.9,rotator:.5,trap:.4,delt_r:.4,biceps:.5|db
deadlift|Становая тяга|становая|hamstrings:.8,glutes:.9,lowback:.9,trap:.5,lats:.4,forearm:.5,quads:.4|bar
rdl|Румынская тяга|румынка|hamstrings:1,glutes:.8,lowback:.6,forearm:.3|bar
squat|Приседания со штангой|приседания;присед;присед со штангой|quads:1,glutes:.8,adductors:.5,hamstrings:.3,lowback:.4,abs:.3|bar
legpress|Жим ногами в тренажёре|жим ногами;жим платформы|quads:1,glutes:.7,adductors:.4,hamstrings:.2|lg
legpress45|Жим ногами под углом 45 градусов|жим ногами 45;жим ногами под углом|quads:1,glutes:.7,adductors:.4,hamstrings:.2|lg
legpresshor|Горизонтальный жим ногами|жим ногами горизонтальный|quads:1,glutes:.6,adductors:.4,hamstrings:.2|lg
lunge|Выпады|выпады с гантелями;болгарские выпады|quads:.9,glutes:.9,adductors:.4,hamstrings:.4|db
legext|Разгибание ног|разгибание ног в тренажёре|quads:1|lg
legcurl|Сгибание ног|сгибание ног лёжа;сгибание ног в тренажёре|hamstrings:1,calves:.3|lg
calf|Подъём на икры|икры;подъём на носки;икры стоя|calves:1,soleus:.6|lg
adduct|Сведение ног в тренажёре|приведение ног|adductors:1|lg
abduct|Разведение ног в тренажёре|отведение ног|glutes:1|lg
hipthrust|Ягодичный мостик|мостик|glutes:1,hamstrings:.4,adductors:.2|bar
hyper|Гиперэкстензия|гиперэкстензия на лавке|lowback:1,glutes:.6,hamstrings:.5|bw
curl|Подъём штанги на бицепс|бицепс со штангой;сгибание рук со штангой|biceps:1,forearm:.4,delt_f:.15|bar
dbcurl|Сгибание рук с гантелями|бицепс гантели;подъём гантелей на бицепс|biceps:1,forearm:.4|db
hammer|Молотки|сгибание рук молотком|biceps:.7,forearm:.7|db
tricep|Разгибание рук на блоке|трицепс на блоке;трицепс блок|triceps:1,forearm:.2|cb
french|Французский жим|французский жим лёжа|triceps:1,delt_f:.2|bar
crunch|Скручивания|пресс;скручивания на пресс|abs:1,obliques:.4,serratus:.2|bw
plank|Планка|планка на локтях|abs:.8,obliques:.5,lowback:.4,delt_f:.2|bw
legraise|Подъём ног в висе|подъём ног;пресс в висе|abs:1,obliques:.4,forearm:.2|bw
wrist|Сгибание кистей|предплечья|forearm:1|db
"""
    val builtin: List<Ex> = RAW.lines().filter { it.isNotBlank() }.map { line ->
        val p = line.split("|")
        Ex(p[0], p[1], p[2].split(";").filter { it.isNotBlank() },
            p[3].split(",").associate { kv -> kv.split(":").let { it[0] to it[1].toDouble() } }, p[4])
    }

    fun norm(s: String) = s.lowercase().replace('ё', 'е').replace(Regex("[^a-zа-я0-9]+"), " ").trim()

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    /** Похожесть названий 0..1: учитывает опечатки, общие слова и вложенность. */
    fun similarity(a: String, b: String): Double {
        val x = norm(a); val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val full = 1.0 - lev(x, y).toDouble() / maxOf(x.length, y.length)
        val tx = x.split(' ').toSet(); val ty = y.split(' ').toSet()
        val tok = tx.intersect(ty).size.toDouble() / tx.union(ty).size * 0.95
        val contain = if (minOf(x.length, y.length) >= 8 && (x.contains(y) || y.contains(x))) 0.9 else 0.0
        return maxOf(full, tok, contain)
    }

    /** Список похожих упражнений для подсказок при вводе названия. */
    fun search(query: String, limit: Int = 5): List<Pair<Ex, Double>> =
        builtin.map { ex -> ex to (listOf(ex.name) + ex.alts).maxOf { similarity(query, it) } }
            .filter { it.second >= 0.45 }.sortedByDescending { it.second }.take(limit)

    /** Какие мышцы и с какими коэффициентами работают в упражнении пользователя. */
    fun resolve(m: JSONObject, group: String): Resolved {
        m.optJSONObject("mu")?.let { mu ->
            val map = mu.keys().asSequence().associateWith { mu.optDouble(it, 0.0) }.filter { it.value > 0 }
            if (map.isNotEmpty()) return Resolved(null, map, "коэффициенты заданы вручную")
        }
        val name = m.optString("n")
        search(name, 1).firstOrNull()?.takeIf { it.second >= 0.85 }?.let { (ex, score) ->
            return Resolved(ex, ex.muscles, if (score >= 0.999) "точное совпадение с базой" else "похоже на «${ex.name}»")
        }
        val ids = musclesOf(m, group).toList()
        return Resolved(null, ids.mapIndexed { i, id -> id to if (i == 0) 1.0 else 0.5 }.toMap(), "оценка по ключевым словам")
    }
}

class SetRec(val machine: JSONObject, val entry: JSONObject)
class Workout(val id: String, val start: Long, val end: Long, val active: Boolean, val sets: List<SetRec>, val virtual: Boolean = false)
class Part(val exercise: String) {
    var sets = 0; var reps = 0; var tonnage = 0.0; var load = 0.0; var how = ""
    val weights = sortedSetOf<Double>()
}
class MuscleLoad(val muscle: String) { var total = 0.0; val parts = LinkedHashMap<String, Part>() }

object Load {
    fun dayKey(t: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(t))

    /** Начало календарной недели (понедельник 00:00 по местному времени). */
    fun weekStart(t: Long): Long = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY; timeInMillis = t
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addWeeks(t: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = t; add(Calendar.DAY_OF_YEAR, 7 * n) }.timeInMillis

    /** Тренировки = посещения. Не закрытое посещение считается текущей сессией, а не завершённой тренировкой. */
    fun workouts(data: JSONObject, now: Long = System.currentTimeMillis()): List<Workout> {
        val visits = data.getJSONArray("visits").list().sortedBy { it.optLong("s") }
        val pairs = data.getJSONArray("machines").list().flatMap { m ->
            m.getJSONArray("e").list().filter { it.optString("k") != "r" && it.has("w") && it.optDouble("w", -1.0) >= 0 }.map { m to it }
        }
        val lastOfDay = visits.groupBy { dayKey(it.optLong("s")) }.mapValues { it.value.last() }
        val tracked = visits.map { v ->
            val s = v.optLong("s"); val active = v.isNull("e")
            val e = if (active) now else v.optLong("e")
            val own = pairs.filter { (_, en) ->
                val d = en.optLong("d")
                if (en.has("tm")) d in (s - 60_000)..(e + 60_000) else dayKey(d) == dayKey(s) && lastOfDay[dayKey(s)] === v
            }
            Workout(v.optString("id"), s, e, active, own.map { SetRec(it.first, it.second) })
        }
        // Записи, не попавшие ни в одно посещение (например, внесённые без кнопки СТАРТ), группируем по дням.
        val claimed = tracked.flatMap { w -> w.sets.map { it.entry } }.toSet()
        val loose = pairs.filter { it.second !in claimed }.groupBy { dayKey(it.second.optLong("d")) }.map { (k, list) ->
            Workout("day-$k", list.minOf { it.second.optLong("d") }, list.maxOf { it.second.optLong("d") }, false,
                list.map { SetRec(it.first, it.second) }, virtual = true)
        }
        return (tracked + loose).sortedBy { it.start }
    }

    /** Лучший расчётный 1ПМ по упражнению (нужно не менее трёх записей), для оценки интенсивности. */
    fun bestMap(data: JSONObject): Map<String, Double> = data.getJSONArray("machines").list().mapNotNull { m ->
        val v = m.getJSONArray("e").list().filter { it.optString("k") != "r" && it.optDouble("w", 0.0) > 0 && it.optInt("r", 0) > 0 }
            .map { it.optDouble("w") * (1 + it.optInt("r") / 30.0) }
        if (v.size >= 3) m.optString("id") to v.max() else null
    }.toMap()

    /** E: по RPE/RIR, иначе по доле от личного лучшего 1ПМ, иначе нейтральный 1,0. */
    fun intensity(en: JSONObject, best: Double?): Double {
        val rpe = when { en.has("rpe") -> en.optDouble("rpe"); en.has("rir") -> 10 - en.optDouble("rir"); else -> Double.NaN }
        if (!rpe.isNaN()) return 0.8 + 0.4 * ((rpe - 5) / 5).coerceIn(0.0, 1.0)
        val w = en.optDouble("w", 0.0); val r = en.optInt("r", 0)
        if (best != null && w > 0 && r > 0) return 0.8 + 0.4 * (w * (1 + r / 30.0) / best).coerceIn(0.0, 1.0)
        return 1.0
    }

    /** A_m = Σ S·K·E; отдельно копится объём W·R как справочный показатель. */
    fun compute(sets: List<SetRec>, best: Map<String, Double>): Map<String, MuscleLoad> {
        val out = LinkedHashMap<String, MuscleLoad>()
        val cache = HashMap<String, Resolved>()
        for (rec in sets) {
            val m = rec.machine; val en = rec.entry
            val res = cache.getOrPut(m.optString("id")) { ExerciseDb.resolve(m, group(m)) }
            val s = maxOf(1, en.optInt("sets", 1)); val e = intensity(en, best[m.optString("id")])
            val w = en.optDouble("w", 0.0); val r = en.optInt("r", 0)
            for ((mu, k) in res.muscles) {
                val ml = out.getOrPut(mu) { MuscleLoad(mu) }
                val c = s * k * e
                ml.total += c
                val p = ml.parts.getOrPut(m.optString("n")) { Part(m.optString("n")) }
                p.sets += s; p.reps += r * s; p.tonnage += w * r * s; p.load += c; p.how = res.how
                if (w > 0) p.weights += w
            }
        }
        return out
    }

    fun forRange(ws: List<Workout>, from: Long, to: Long, best: Map<String, Double>) =
        compute(ws.filter { !it.active && it.start in from until to }.flatMap { it.sets }, best)

    /** Личный ориентир: нагрузка мышцы по каждой завершённой тренировке за последние 28 дней (кроме показанной). */
    fun history(ws: List<Workout>, best: Map<String, Double>, exclude: Workout?, now: Long): Map<String, List<Double>> {
        val out = HashMap<String, MutableList<Double>>()
        ws.filter { !it.active && it !== exclude && it.start >= now - 28 * 86_400_000L }.forEach { w ->
            compute(w.sets, best).forEach { (m, l) -> if (l.total > 0) out.getOrPut(m) { mutableListOf() }.add(l.total) }
        }
        return out
    }

    /** Общие ориентиры (эффективных подходов на мышцу): за тренировку и за неделю. Используются, пока мало личной истории. */
    val SESSION_STEPS = doubleArrayOf(2.5, 5.0, 8.0, 11.0)
    val WEEK_STEPS = doubleArrayOf(6.0, 12.0, 18.0, 24.0)

    fun samples(history: List<Double>) = history.count { it > 0 }

    /** 0 — нет нагрузки; 1..5 — от низкой до очень высокой.
     *  Личная оценка (к вашему среднему) при достаточной истории, иначе предварительная по общим ориентирам. */
    fun level(a: Double, history: List<Double>, minSamples: Int, steps: DoubleArray): Int {
        if (a <= 0) return 0
        val h = history.filter { it > 0 }
        if (h.size < minSamples) return 1 + steps.count { a >= it }
        val ratio = a / h.average()
        return when { ratio < .6 -> 1; ratio < .9 -> 2; ratio < 1.15 -> 3; ratio < 1.5 -> 4; else -> 5 }
    }
}
