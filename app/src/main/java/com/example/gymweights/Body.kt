package com.example.gymweights

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import org.json.JSONObject

val MUSCLE_NAMES = linkedMapOf(
    "neck" to "Шея", "trap" to "Трапеции", "delt_f" to "Передние дельты", "delt_r" to "Задние дельты",
    "chest" to "Грудь", "serratus" to "Зубчатые", "abs" to "Пресс", "obliques" to "Косые мышцы",
    "biceps" to "Бицепс", "triceps" to "Трицепс", "forearm" to "Предплечья", "rotator" to "Ротаторы плеча",
    "lats" to "Широчайшие", "lowback" to "Низ спины", "glutes" to "Ягодицы", "quads" to "Квадрицепс",
    "adductors" to "Приводящие", "hamstrings" to "Бицепс бедра", "calves" to "Икры",
    "soleus" to "Камбаловидные", "tibialis" to "Передняя голень"
)

private val RULES = listOf(
    "жим ногами" to "quads glutes adductors", "разгибание ног" to "quads", "сгибание ног" to "hamstrings calves",
    "икр" to "calves soleus", "приведен" to "adductors", "отведен" to "glutes",
    "присед" to "quads glutes adductors hamstrings lowback abs", "выпад" to "quads glutes adductors hamstrings",
    "станов" to "hamstrings glutes lowback trap lats forearm", "гиперэкст" to "lowback glutes hamstrings",
    "ягодичн" to "glutes hamstrings", "жим стоя" to "delt_f delt_r triceps trap", "армейск" to "delt_f delt_r triceps trap",
    "брусья" to "chest triceps delt_f", "отжим" to "chest triceps delt_f serratus", "кроссовер" to "chest delt_f serratus",
    "развед" to "chest delt_f serratus", "жим" to "chest delt_f triceps serratus",
    "в наклоне" to "lats rotator delt_r trap biceps lowback", "верхний блок" to "lats biceps rotator forearm delt_r",
    "подтяг" to "lats biceps rotator forearm delt_r", "тяга" to "lats rotator trap delt_r biceps forearm",
    "шраг" to "trap neck forearm", "бицепс" to "biceps forearm", "молот" to "biceps forearm", "трицепс" to "triceps",
    "предплеч" to "forearm", "хват" to "forearm", "пресс" to "abs obliques serratus", "скруч" to "abs obliques serratus",
    "планк" to "abs obliques lowback"
)
private val FALLBACK = mapOf(
    "chest" to "chest delt_f triceps", "back" to "lats rotator trap biceps", "shoulders" to "delt_f delt_r trap",
    "arms" to "biceps triceps forearm", "legs" to "quads glutes hamstrings adductors calves", "abs" to "abs obliques"
)

/** Запасной вариант, если упражнения нет в базе: мышцы по ключевым словам названия, иначе по группе. */
fun musclesOf(machine: JSONObject, group: String): Set<String> {
    val name = machine.optString("n").lowercase()
    val ids = RULES.firstOrNull { it.first in name }?.second ?: FALLBACK[group] ?: ""
    return ids.split(' ').filter { it.isNotBlank() }.toSet()
}

private val bitmaps = HashMap<String, Bitmap?>()
private fun bitmap(name: String): Bitmap? = bitmaps.getOrPut(name) {
    BodyAssets.data[name]?.let {
        val bytes = Base64.decode(it, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }
}

private fun muscleAt(fx: Float, fy: Float): String? = MUSCLE_NAMES.keys.firstOrNull { id ->
    val b = bitmap(id) ?: return@firstOrNull false
    val x = (fx * b.width).toInt().coerceIn(0, b.width - 1); val y = (fy * b.height).toInt().coerceIn(0, b.height - 1)
    (b.getPixel(x, y) ushr 24) > 110
}

@Composable
private fun BodyLayer(name: String, tint: Color) {
    val bmp = remember(name) { bitmap(name)?.asImageBitmap() }
    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(tint))
}

/** Схема мышц спереди и сзади. colors: id мышцы -> цвет подсветки; остальные остаются серыми. */
@Composable
fun BodyMap(colors: Map<String, Color>, base: Color, line: Color, modifier: Modifier = Modifier, onTap: ((String) -> Unit)? = null) {
    val tap = if (onTap == null) Modifier else Modifier.pointerInput(onTap) {
        detectTapGestures { p -> muscleAt(p.x / size.width, p.y / size.height)?.let(onTap) }
    }
    Box(modifier.fillMaxWidth().aspectRatio(560f / 649f).then(tap)) {
        BodyLayer("base", base)
        MUSCLE_NAMES.keys.filter { it in colors }.forEach { BodyLayer(it, colors.getValue(it)) }
        BodyLayer("line", line)
    }
}
