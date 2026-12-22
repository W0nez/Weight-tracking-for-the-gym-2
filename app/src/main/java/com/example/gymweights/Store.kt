package com.example.gymweights

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Совместимый формат gym-weights.json. Неизвестные поля сохраняются.
class Store(private val c: Context) {
    private val file = File(c.filesDir, "gym-weights.json")
    private val atomicFile = AtomicFile(file)
    var rev by mutableIntStateOf(0); private set
    var broken = false; private set
    var data = load(); private set

    private fun load(): JSONObject = norm(try {
        if (!file.exists() && !File(file.path + ".bak").exists()) {
            JSONObject()
        } else {
            val text = atomicFile.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = JSONObject(text)
            require(!parsed.has("machines") || parsed.optJSONArray("machines") != null)
            require(!parsed.has("visits") || parsed.optJSONArray("visits") != null)
            require(!parsed.has("photos") || parsed.optJSONArray("photos") != null)
            require(!parsed.has("body") || parsed.optJSONObject("body") != null)
            require(!parsed.has("settings") || parsed.optJSONObject("settings") != null)
            norm(parsed)
        }
    } catch (e: Exception) {
        broken = true
        JSONObject()
    })

    private fun norm(o: JSONObject) = o.apply {
        for (k in listOf("machines", "visits", "photos")) if (optJSONArray(k) == null) put(k, JSONArray())
        for (k in listOf("body", "settings")) if (optJSONObject(k) == null) put(k, JSONObject())
    }

    fun save() {
        if (broken) return // Не перезаписываем файл, который не удалось корректно прочитать.
        var stream: java.io.FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(data.toString().toByteArray(Charsets.UTF_8))
            stream.fd.sync()
            atomicFile.finishWrite(stream)
            rev++
        } catch (e: Exception) {
            stream?.let { atomicFile.failWrite(it) }
            broken = true
        }
    }

    data class Diagnostics(
        val dataFileFound: Boolean,
        val photoFiles: Int,
        val referencedPhotos: Int,
        val missingPhotos: Int,
        val dataBroken: Boolean
    )

    fun diagnostics(): Diagnostics {
        val ids = linkedSetOf<String>()
        data.optJSONArray("photos")?.let { array ->
            for (i in 0 until array.length()) {
                val id = array.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) ids.add(id)
            }
        }
        data.optJSONArray("machines")?.let { array ->
            for (i in 0 until array.length()) {
                val id = array.optJSONObject(i)?.optString("ph").orEmpty()
                if (id.isNotBlank() && id != "null") ids.add(id)
            }
        }
        val dir = File(c.filesDir, "photos")
        val count = dir.listFiles()?.count { it.isFile && it.name.endsWith(".jpg") && !it.name.endsWith("_t.jpg") } ?: 0
        val missing = ids.count { !photo(it).isFile }
        val invalid = ids.count { id ->
            val f = photo(id)
            if (!f.isFile) false else {
                val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(f.path, options)
                options.outWidth <= 0 || options.outHeight <= 0
            }
        }
        return Diagnostics(file.isFile || File(file.path + ".bak").isFile, count, ids.size, missing + invalid, broken)
    }

    fun photo(id: String): File {
        // IDs may come from imported JSON; never let a malformed ID escape the photos directory.
        val safeId = id.takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) } ?: "_invalid_photo_id_"
        return File(File(c.filesDir, "photos"), "$safeId.jpg")
    }
    fun delPhoto(id: String) { photo(id).delete(); photo("${id}_t").delete() }
    fun wipe() {
        val previous = data
        data = norm(JSONObject())
        save()
        if (!broken) File(c.filesDir, "photos").deleteRecursively() else data = previous
    }

    fun addImage(u: Uri, max: Int): String? = runCatching {
        require(max > 0) { "Некорректный размер фотографии" }
        val id = uid()
        val dir = File(c.filesDir, "photos")
        require(dir.mkdirs() || dir.isDirectory) { "Не удалось создать каталог фотографий" }
        val original = photo(id)
        val thumbnailFile = photo("${id}_t")
        val tempOriginal = File(dir, ".${id}.original.tmp")
        val tempThumbnail = File(dir, ".${id}.thumbnail.tmp")
        var installed = false

        try {
            for ((target, side) in listOf(tempOriginal to max, tempThumbnail to 260)) {
                // Create a fresh decoder source for each pass. This avoids relying on
                // decoder/source reuse behavior across separate decodeBitmap calls.
                val src = android.graphics.ImageDecoder.createSource(c.contentResolver, u)
                val bmp = android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val scale = minOf(1f, side.toFloat() / maxOf(info.size.width, info.size.height))
                    decoder.setTargetSize(
                        maxOf(1, (info.size.width * scale).toInt()),
                        maxOf(1, (info.size.height * scale).toInt())
                    )
                }
                try {
                    java.io.FileOutputStream(target).use { output ->
                        check(bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, output)) {
                            "Не удалось сохранить фотографию"
                        }
                        output.flush()
                        output.fd.sync()
                    }
                } finally {
                    bmp.recycle()
                }
            }

            require(!original.exists() && !thumbnailFile.exists()) { "Фотография с таким ID уже существует" }
            check(tempOriginal.renameTo(original)) { "Не удалось установить оригинал фотографии" }
            check(tempThumbnail.renameTo(thumbnailFile)) { "Не удалось установить миниатюру фотографии" }
            installed = true
            id
        } finally {
            tempOriginal.delete()
            tempThumbnail.delete()
            if (!installed) {
                original.delete()
                thumbnailFile.delete()
            }
        }
    }.getOrNull()

    fun export(u: Uri, withPhotos: Boolean) {
        val photos = JSONObject()
        if (withPhotos) {
            // Keep exports within the same practical bounds accepted by the importer.
            // Base64 expands binary data by roughly one third; leave room for JSON metadata.
            val maxPhotoBytes = 18L * 1024L * 1024L
            val maxTotalPhotoBytes = 64L * 1024L * 1024L
            var totalPhotoBytes = 0L
            // Match the legacy exporter: include only photos referenced by the data,
            // not orphaned files left behind by interrupted operations or deletions.
            val ids = linkedSetOf<String>()
            data.optJSONArray("photos")?.let { array ->
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.optString("id")
                        ?.takeIf { it.isNotBlank() }?.let(ids::add)
                }
            }
            data.optJSONArray("machines")?.let { array ->
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.optString("ph")
                        ?.takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
                }
            }
            ids.forEach { id ->
                require(id.matches(Regex("[A-Za-z0-9_-]+"))) {
                    "В данных найден некорректный идентификатор фотографии"
                }
                val imageFile = photo(id)
                require(imageFile.isFile) {
                    "Не найдена фотография $id. Проверьте состояние хранилища перед экспортом"
                }
                val size = imageFile.length()
                require(size in 1..maxPhotoBytes) {
                    "Фотография слишком большая для резервной копии"
                }
                totalPhotoBytes += size
                require(totalPhotoBytes <= maxTotalPhotoBytes) {
                    "Общий размер фотографий слишком большой для резервной копии"
                }
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(imageFile.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                    "Фотография $id повреждена. Экспорт отменён"
                }
                photos.put(
                    id,
                    "data:image/jpeg;base64," +
                        Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)
                )
            }
        }
        val backupBytes = JSONObject()
            .put("v", 2)
            .put("photosIncluded", withPhotos)
            .put("data", data)
            .put("photos", photos)
            .toString()
            .toByteArray(Charsets.UTF_8)
        require(backupBytes.size <= 96L * 1024L * 1024L) {
            "Резервная копия превышает допустимый размер 96 МиБ"
        }
        val output = requireNotNull(c.contentResolver.openOutputStream(u, "wt")) {
            "Не удалось создать файл резервной копии"
        }
        output.use {
            it.write(backupBytes)
            it.flush()
        }
    }

    fun import(u: Uri): String = runCatching {
        val maxBackupBytes = 96L * 1024L * 1024L
        val input = c.contentResolver.openInputStream(u) ?: error("Не удалось открыть файл")
        val text = input.use { stream ->
            // Decode directly from the bounded input stream. Avoid holding both a
            // complete backup ByteArray and its decoded String at the same time.
            val bounded = object : java.io.FilterInputStream(stream) {
                var total = 0L
                override fun read(): Int {
                    val value = super.read()
                    if (value >= 0) {
                        total++
                        require(total <= maxBackupBytes) { "Резервная копия слишком большая" }
                    }
                    return value
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val count = super.read(buffer, offset, length)
                    if (count > 0) {
                        total += count
                        require(total <= maxBackupBytes) { "Резервная копия слишком большая" }
                    }
                    return count
                }
            }
            java.io.InputStreamReader(bounded, Charsets.UTF_8).buffered().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(out.length.toLong() + count <= maxBackupBytes) {
                        "Резервная копия слишком большая"
                    }
                    out.append(buffer, 0, count)
                }
                out.toString()
            }
        }
        importText(text)
    }.getOrElse { error ->
        error.message?.takeIf { it.isNotBlank() }?.take(180)
            ?: "Не удалось прочитать файл или резервная копия слишком большая"
    }

    fun importText(text: String, allowExistingPhotoIds: Boolean = false): String = try {
        require(text.length <= 96 * 1024 * 1024) { "Резервная копия слишком большая" }
        val p = JSONObject(text)
        val d = p.optJSONObject("data") ?: p
        require(d.optJSONArray("machines") != null)
        require(!d.has("visits") || d.optJSONArray("visits") != null)
        require(!d.has("photos") || d.optJSONArray("photos") != null)
        require(!d.has("body") || d.optJSONObject("body") != null)
        require(!d.has("settings") || d.optJSONObject("settings") != null)

        // Validate collection entries before replacing live data. The UI expects
        // object records and should never receive primitive/null array elements.
        fun validateObjectArray(array: org.json.JSONArray?) {
            if (array == null) return
            for (index in 0 until array.length()) {
                require(array.optJSONObject(index) != null) {
                    "Некорректная запись в резервной копии"
                }
            }
        }
        fun requireString(record: JSONObject, key: String) {
            require(record.opt(key) is String && record.optString(key).isNotBlank()) {
                "Отсутствует или повреждено поле $key"
            }
        }
        fun requireNumber(record: JSONObject, key: String) {
            require(record.opt(key) is Number) { "Отсутствует или повреждено поле $key" }
        }
        fun requirePhotoId(id: String) {
            require(id.matches(Regex("[A-Za-z0-9_-]+"))) {
                "Некорректный идентификатор фотографии"
            }
        }

        val machines = d.optJSONArray("machines")
        validateObjectArray(machines)
        if (machines != null) {
            for (index in 0 until machines.length()) {
                val machine = machines.getJSONObject(index)
                requireString(machine, "id")
                requireString(machine, "n")
                requireString(machine, "t")
                require(machine.isNull("ph") || machine.opt("ph") is String) {
                    "Некорректная ссылка на фотографию тренажёра"
                }
                if (!machine.isNull("ph")) requirePhotoId(machine.getString("ph"))
                val entries = machine.optJSONArray("e")
                    ?: error("В записи тренажёра отсутствует история упражнения")
                validateObjectArray(entries)
                for (entryIndex in 0 until entries.length()) {
                    val entry = entries.getJSONObject(entryIndex)
                    requireNumber(entry, "d")
                    requireNumber(entry, "w")
                    if (entry.has("i")) requireString(entry, "i")
                    if (entry.has("r") && !entry.isNull("r")) requireNumber(entry, "r")
                    if (entry.has("k") && !entry.isNull("k")) {
                        require(entry.opt("k") is String) { "Некорректный тип записи упражнения" }
                    }
                }
            }
        }
        val visits = d.optJSONArray("visits")
        validateObjectArray(visits)
        if (visits != null) {
            for (index in 0 until visits.length()) {
                val visit = visits.getJSONObject(index)
                requireString(visit, "id")
                requireNumber(visit, "s")
                require(visit.isNull("e") || visit.opt("e") is Number) {
                    "Некорректное время окончания посещения"
                }
            }
        }
        val photoMetadata = d.optJSONArray("photos")
        validateObjectArray(photoMetadata)
        if (photoMetadata != null) {
            for (index in 0 until photoMetadata.length()) {
                val photo = photoMetadata.getJSONObject(index)
                requireString(photo, "id")
                requirePhotoId(photo.getString("id"))
                requireNumber(photo, "d")
            }
        }
        d.optJSONObject("body")?.let { body ->
            val keys = body.keys()
            while (keys.hasNext()) {
                val value = body.get(keys.next())
                require(value is org.json.JSONArray) { "Некорректная история замеров" }
                val records = value as org.json.JSONArray
                validateObjectArray(records)
                for (index in 0 until records.length()) {
                    val record = records.getJSONObject(index)
                    requireNumber(record, "d")
                    requireNumber(record, "v")
                    if (record.has("i")) requireString(record, "i")
                }
            }
        }

        // Подготавливаем фотографии во временном каталоге, не меняя текущие файлы.
        // New backups explicitly record whether photos were included. Older v2 backups
        // have no flag, so their photos object retains the historical import behavior.
        // Legacy v2 backups have no photosIncluded flag and always carried a photos object.
        // New backups must declare a real boolean; when photos are included, the object is required.
        val photosIncluded = if (p.has("photosIncluded")) {
            require(p.opt("photosIncluded") is Boolean) { "Некорректный флаг фотографий" }
            p.getBoolean("photosIncluded")
        } else {
            // Wrapped legacy v2 backups contain a top-level photos object.
            // A plain data JSON has photos as an array of metadata and no image payload.
            p.has("data")
        }
        val incomingPhotos = if (photosIncluded) {
            require(p.has("photos") && p.optJSONObject("photos") != null) {
                "В резервной копии отсутствует список фотографий"
            }
            p.getJSONObject("photos")
        } else null
        val photoCount = incomingPhotos?.length() ?: 0
        require(photoCount <= 500) { "Слишком много фотографий в копии" }
        if (incomingPhotos != null) {
            // A backup that claims to include photos must contain every image
            // referenced by the imported records; otherwise the restore is incomplete.
            val referencedPhotoIds = linkedSetOf<String>()
            photoMetadata?.let { array ->
                for (index in 0 until array.length()) {
                    referencedPhotoIds.add(array.getJSONObject(index).getString("id"))
                }
            }
            machines?.let { array ->
                for (index in 0 until array.length()) {
                    val id = array.getJSONObject(index).optString("ph")
                    if (id.isNotBlank() && id != "null") referencedPhotoIds.add(id)
                }
            }
            referencedPhotoIds.forEach { id ->
                require(incomingPhotos.has(id)) {
                    "В резервной копии отсутствует фотография $id"
                }
            }
        }

        val photoDir = File(c.filesDir, "photos")
        if (incomingPhotos == null && !allowExistingPhotoIds) {
            // A data-only backup cannot prove that an existing local image with the
            // same ID belongs to the imported record. Reject collisions rather than
            // silently displaying an unrelated old photo.
            val importedPhotoIds = linkedSetOf<String>()
            photoMetadata?.let { array ->
                for (index in 0 until array.length()) {
                    importedPhotoIds.add(array.getJSONObject(index).getString("id"))
                }
            }
            machines?.let { array ->
                for (index in 0 until array.length()) {
                    val id = array.getJSONObject(index).optString("ph")
                    if (id.isNotBlank() && id != "null") importedPhotoIds.add(id)
                }
            }
            val collisions = importedPhotoIds.filter { File(photoDir, "$it.jpg").isFile }
            require(collisions.isEmpty()) {
                "Копия не содержит фотографии с ID, уже занятыми в приложении. Сначала создайте резервную копию текущих данных с фотографиями."
            }
        }
        val stageDir = File(c.filesDir, "photos-import-${uid()}")
        val backupDir = File(c.filesDir, "photos-backup-${uid()}")
        var oldPhotosMoved = false
        var newPhotosInstalled = false
        val previousData = data

        // Never silently discard the only remaining copy of the previous photos.
        // If restoring the directory fails, leave backupDir untouched for recovery.
        fun restorePreviousPhotos(): Boolean {
            if (!oldPhotosMoved) return true
            if (!backupDir.isDirectory) return false
            if (photoDir.exists() && !photoDir.deleteRecursively()) return false
            if (!backupDir.renameTo(photoDir)) return false
            oldPhotosMoved = false
            return true
        }

        try {
            if (incomingPhotos != null) {
                require(stageDir.mkdirs() || stageDir.isDirectory)
                var totalPhotoBytes = 0L
                incomingPhotos.keys().forEach { id ->
                    require(id.matches(Regex("[A-Za-z0-9_-]+"))) {
                        "Некорректный идентификатор фотографии"
                    }
                    val encoded = incomingPhotos.getString(id).substringAfter(',')
                    require(encoded.length <= 24 * 1024 * 1024) {
                        "Слишком большой файл фотографии"
                    }
                    // Decode and stage one image at a time instead of retaining every
                    // decoded photo byte array until the whole archive has been parsed.
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    require(bytes.isNotEmpty()) { "Пустой файл фотографии" }
                    totalPhotoBytes += bytes.size
                    require(totalPhotoBytes <= 64L * 1024L * 1024L) {
                        "Общий размер фотографий слишком большой"
                    }
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Повреждённое изображение" }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        ?: error("Не удалось проверить изображение")
                    try {
                        // Flush staged originals before switching the live photo directory.
                        java.io.FileOutputStream(File(stageDir, "$id.jpg")).use { output ->
                            output.write(bytes)
                            output.flush()
                            output.fd.sync()
                        }

                        // Backups contain originals; regenerate compact thumbnails from
                        // the already-decoded, memory-bounded bitmap.
                        val scale = minOf(1f, 260f / maxOf(bitmap.width, bitmap.height))
                        val thumbnail = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(
                            bitmap,
                            maxOf(1, (bitmap.width * scale).toInt()),
                            maxOf(1, (bitmap.height * scale).toInt()),
                            true
                        ) else bitmap
                        try {
                            java.io.FileOutputStream(File(stageDir, "${id}_t.jpg")).use { output ->
                                check(thumbnail.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, output))
                                output.flush()
                                output.fd.sync()
                            }
                        } finally {
                            if (thumbnail !== bitmap) thumbnail.recycle()
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
                if (photoDir.exists()) {
                    require(photoDir.renameTo(backupDir)) { "Не удалось сохранить прежние фотографии" }
                    oldPhotosMoved = true
                }
                require(stageDir.renameTo(photoDir)) { "Не удалось установить фотографии из копии" }
                newPhotosInstalled = true
            }

            data = norm(d)
            broken = false
            save()
            if (broken) {
                data = previousData
                if (newPhotosInstalled) photoDir.deleteRecursively()
                val restored = restorePreviousPhotos()
                if (restored) {
                    "Не удалось сохранить данные; прежние фотографии восстановлены"
                } else {
                    "Не удалось сохранить данные. Прежние фотографии сохранены в резервной папке приложения; не очищайте данные приложения"
                }
            } else {
                if (oldPhotosMoved) backupDir.deleteRecursively()
                "Импортировано тренажёров: ${data.getJSONArray("machines").length()}"
            }
        } catch (e: Exception) {
            data = previousData
            if (newPhotosInstalled) photoDir.deleteRecursively()
            if (!restorePreviousPhotos()) {
                "Не удалось применить копию. Прежние фотографии сохранены в резервной папке приложения; не очищайте данные приложения"
            } else {
                throw e
            }
        } finally {
            stageDir.deleteRecursively()
            if (backupDir.exists() && !oldPhotosMoved) backupDir.deleteRecursively()
        }
    } catch (e: Exception) {
        val reason = e.message?.takeIf { it.isNotBlank() }?.take(180)
        if (reason != null) "Импорт отменён: $reason" else "Не удалось прочитать или применить копию"
    }
}

fun JSONArray.list() = (0 until length()).map { getJSONObject(it) }
fun uid() = System.currentTimeMillis().toString(36) + (1000..9999).random()
