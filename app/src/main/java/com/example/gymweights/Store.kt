package com.example.gymweights

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Формат данных тот же, что в старой версии (gym-weights.json), незнакомые поля сохраняются.
class Store(private val c: Context) {
    private val file = File(c.filesDir, "gym-weights.json")
    var rev by mutableIntStateOf(0); private set
    var broken = false; private set
    var data = load(); private set

    private fun load(): JSONObject = norm(try {
        if (file.exists()) JSONObject(file.readText()) else JSONObject()
    } catch (e: Exception) { broken = true; JSONObject() })

    private fun norm(o: JSONObject) = o.apply {
        for (k in listOf("machines", "visits", "photos")) if (optJSONArray(k) == null) put(k, JSONArray())
        for (k in listOf("body", "settings")) if (optJSONObject(k) == null) put(k, JSONObject())
    }

    fun save() {
        if (broken) return // не затираем файл, который не удалось прочитать
        val t = File(c.filesDir, "gym.tmp"); t.writeText(data.toString()); t.renameTo(file); rev++
    }

    fun photo(id: String) = File(c.filesDir, "photos/$id.jpg")
    fun delPhoto(id: String) { photo(id).delete(); photo("${id}_t").delete() }
    fun wipe() { File(c.filesDir, "photos").deleteRecursively(); data = norm(JSONObject()); broken = false; save() }

    fun addImage(u: Uri, max: Int): String? = runCatching {
        val src = android.graphics.ImageDecoder.createSource(c.contentResolver, u)
        val id = uid()
        for ((name, side) in listOf(id to max, "${id}_t" to 260)) {
            val bmp = android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val k = minOf(1f, side.toFloat() / maxOf(info.size.width, info.size.height))
                d.setTargetSize(maxOf(1, (info.size.width * k).toInt()), maxOf(1, (info.size.height * k).toInt()))
            }
            photo(name).apply { parentFile?.mkdirs() }.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }
        }
        id
    }.getOrNull()

    fun export(u: Uri, withPhotos: Boolean) {
        val photos = JSONObject()
        File(c.filesDir, "photos").listFiles()?.takeIf { withPhotos }?.filter { !it.name.endsWith("_t.jpg") }?.forEach {
            photos.put(it.nameWithoutExtension, "data:image/jpeg;base64," + Base64.encodeToString(it.readBytes(), Base64.NO_WRAP))
        }
        c.contentResolver.openOutputStream(u, "wt")!!.use {
            it.write(JSONObject().put("v", 2).put("data", data).put("photos", photos).toString().toByteArray())
        }
    }

    fun import(u: Uri): String = runCatching {
        importText(c.contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() })
    }.getOrDefault("Не удалось прочитать файл")

    fun importText(text: String): String = try {
        val p = JSONObject(text)
        val d = p.optJSONObject("data") ?: p
        require(d.optJSONArray("machines") != null)
        p.optJSONObject("photos")?.let { ph ->
            val dir = File(c.filesDir, "photos").apply { mkdirs() }
            ph.keys().forEach { id ->
                if (id.matches(Regex("[A-Za-z0-9_-]+")))
                    File(dir, "$id.jpg").writeBytes(Base64.decode(ph.getString(id).substringAfter(','), Base64.DEFAULT))
            }
        }
        data = norm(d); broken = false; save()
        "Импортировано тренажёров: ${data.getJSONArray("machines").length()}"
    } catch (e: Exception) { "Не удалось прочитать копию" }
}

fun JSONArray.list() = (0 until length()).map { getJSONObject(it) }
fun uid() = System.currentTimeMillis().toString(36) + (1000..9999).random()
