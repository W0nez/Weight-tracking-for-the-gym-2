package com.example.gymweights

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import org.json.JSONObject
import org.json.JSONTokener
import android.os.Handler
import android.os.Looper

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReport.install(this)
        CrashReport.pending(this)?.let { CrashReport.show(this, it); return }
        val store = Store(this)
        setContent { App(store) }
        // Old Capacitor builds also kept a localStorage copy. Read it only when
        // the native DATA file is absent; the original WebView storage is never cleared.
        if (!store.diagnostics().dataFileFound) {
            LegacyWebStorageMigration(this, store).start()
        }
    }
}

fun date(t: Long, f: String = "d MMM") =
    java.text.SimpleDateFormat(f, java.util.Locale("ru")).format(java.util.Date(t))

@Composable
fun App(s: Store) {
    s.rev
    val settings = s.data.getJSONObject("settings")
    val dark = when (settings.optString("mode", "dark")) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val name = if (dark) "dark" else "light"
    fun c(key: String) = color(s, name, key)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = base.copy(
        primary = c("ac"), onPrimary = c("on"), background = c("bg"), onBackground = c("tx"),
        surface = c("card"), surfaceVariant = c("card"), surfaceContainerHighest = c("card"),
        onSurface = c("tx"), onSurfaceVariant = c("mu"), outline = c("ln"),
        tertiary = c("rc"), error = c("dn")
    ), typography = Typography(
        headlineLarge = Typography().headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
        titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
        bodyLarge = Typography().bodyLarge.copy(fontSize = 15.sp)
    )) {
        var tab by remember { mutableIntStateOf(0) }
        var open by remember { mutableStateOf<String?>(null) }
        var showSetup by remember { mutableStateOf(!settings.optBoolean("setupComplete", false)) }
        var setupMode by remember { mutableStateOf(settings.optString("appMode", "full")) }
        var setupGender by remember { mutableStateOf(settings.optString("gender", "male")) }
        if (showSetup) {
            AlertDialog(
                onDismissRequest = { },
                title = { Text("Настроим приложение") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Как вы хотите использовать приложение?", fontWeight = FontWeight.Bold)
                        listOf("simple" to "Только вес и замеры", "full" to "Полный дневник тренировок").forEach { (value, label) ->
                            Row(Modifier.fillMaxWidth().clickable { setupMode = value }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                RadioButton(selected = setupMode == value, onClick = { setupMode = value })
                                Text(label)
                            }
                        }
                        Text("Кого показывать на главном экране?", fontWeight = FontWeight.Bold)
                        listOf("male" to "Мужчина", "female" to "Девушка").forEach { (value, label) ->
                            Row(Modifier.fillMaxWidth().clickable { setupGender = value }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                RadioButton(selected = setupGender == value, onClick = { setupGender = value })
                                Text(label)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        settings.put("appMode", setupMode)
                        settings.put("gender", setupGender)
                        settings.put("setupComplete", true)
                        s.save()
                        showSetup = false
                    }) { Text("Продолжить") }
                }
            )
        }
        val machine = s.data.getJSONArray("machines").list().find { it.optString("id") == open }
        BackHandler(open != null) { open = null }
        Surface(color = if (showSetup) Color.Black else MaterialTheme.colorScheme.background) {
            if (!showSetup) Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (s.broken) Text("Файл данных повреждён и не перезаписывается. Импортируйте копию в настройках.", color = MaterialTheme.colorScheme.error)
                    when {
                        machine != null -> Machine(s, machine) { open = null }
                        tab == 0 -> Home(s, settings.optString("gender", "male"), settings.optString("appMode", "full"))
                        tab == 1 -> Train(s) { open = it }
                        tab == 2 -> History(s)
                        tab == 3 -> Stats(s)
                        tab == 4 -> Photos(s)
                        else -> Settings(s)
                    }
                }
                NavBar(tab) { tab = it; open = null }
            }
        }
    }
}


@Composable
fun Block(content: @Composable ColumnScope.() -> Unit) = Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .45f)),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun Title(t: String) = Text(
    t,
    modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 3.dp),
    fontSize = 29.sp,
    lineHeight = 34.sp,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = (-.6).sp,
    color = MaterialTheme.colorScheme.onBackground
)

@Composable
fun Number(v: String, label: String, set: (String) -> Unit) = OutlinedTextField(
    value = v,
    onValueChange = set,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = true,
    shape = RoundedCornerShape(15.dp),
    colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = .65f)
    ),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
)


/**
 * One-time, read-only bridge to the previous Capacitor WebView origin.
 * It migrates localStorage data and, when needed, IndexedDB photo blobs.
 * The old WebView storage is deliberately left untouched as a recovery source.
 */
private class LegacyWebStorageMigration(
    private val activity: ComponentActivity,
    private val store: Store
) {
    private var finished = false
    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { finish() }

    private val bridge = object {
        @JavascriptInterface
        fun deliver(payload: String) {
            activity.runOnUiThread { handlePayload(payload) }
        }
    }

    fun start() {
        if (store.diagnostics().dataFileFound) return
        try {
            val view = WebView(activity)
            webView = view
            view.visibility = View.INVISIBLE
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            view.settings.javaScriptEnabled = true
            view.settings.domStorageEnabled = true
            view.settings.allowFileAccess = false
            view.settings.allowContentAccess = false
            view.settings.javaScriptCanOpenWindowsAutomatically = false
            view.settings.setSupportMultipleWindows(false)
            view.settings.blockNetworkLoads = true
            view.addJavascriptInterface(bridge, "NativeBridge")
            view.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (!finished) view.evaluateJavascript(script(), null)
                }
            }
            activity.addContentView(view, ViewGroup.LayoutParams(1, 1))
            handler.postDelayed(timeout, 12_000)
            // Capacitor's default Android origin is https://localhost.
            view.loadDataWithBaseURL(
                "https://localhost/",
                "<!doctype html><html><head><meta charset=\"utf-8\"></head><body></body></html>",
                "text/html",
                "UTF-8",
                "https://localhost/"
            )
        } catch (_: Exception) {
            finish()
        }
    }

    private fun script(): String {
        return """
            (async function() {
              try {
                const raw = localStorage.getItem('gym-weights-v1');
                if (!raw) {
                  NativeBridge.deliver(JSON.stringify({found:false}));
                  return;
                }
                const photos = {};
                let photoStatus = 'ok';
                const referencedPhotoIds = new Set();
                try {
                  const legacy = JSON.parse(raw);
                  if (Array.isArray(legacy.photos)) {
                    for (const item of legacy.photos) {
                      if (item && typeof item.id === 'string' && item.id.length > 0) {
                        referencedPhotoIds.add(item.id);
                      }
                    }
                  }
                  if (Array.isArray(legacy.machines)) {
                    for (const machine of legacy.machines) {
                      if (machine && typeof machine.ph === 'string' && machine.ph.length > 0) {
                        referencedPhotoIds.add(machine.ph);
                      }
                    }
                  }
                } catch (_) {}
                // The native store is empty on first migration, so its diagnostics
                // cannot tell us which legacy photos are missing. Use the IDs parsed
                // from the old localStorage payload instead.
                if (referencedPhotoIds.size > 0 && window.indexedDB) {
                  let db = null;
                  try {
                    // Open the existing database without forcing a version. If it does
                    // not exist, abort the upgrade so we do not create an empty DB.
                    db = await new Promise((resolve, reject) => {
                      const request = window.indexedDB.open('gymblobs');
                      request.onupgradeneeded = () => {
                        request.transaction.abort();
                        reject(new Error('legacy-database-not-found'));
                      };
                      request.onsuccess = () => resolve(request.result);
                      request.onerror = () => reject(request.error);
                    });
                    if (db.objectStoreNames.contains('b')) {
                      if (referencedPhotoIds.size > 500) {
                        photoStatus = 'overflow';
                      } else {
                        // Read only referenced keys. getAll() would load every orphaned
                        // image into WebView memory before filtering it in JavaScript.
                        await new Promise((resolve, reject) => {
                          const tx = db.transaction('b', 'readonly');
                          const objectStore = tx.objectStore('b');
                          let total = 0;
                          for (const key of referencedPhotoIds) {
                            const request = objectStore.get(key);
                            request.onsuccess = () => {
                              if (photoStatus === 'overflow') return;
                              const value = request.result;
                              if (typeof value !== 'string' || !value.startsWith('data:image/')) return;
                              total += value.length;
                              if (total > 24 * 1024 * 1024) {
                                photoStatus = 'overflow';
                                for (const id of Object.keys(photos)) delete photos[id];
                                return;
                              }
                              photos[key] = value;
                            };
                          }
                          tx.oncomplete = () => resolve();
                          tx.onerror = () => reject(tx.error);
                          tx.onabort = () => reject(tx.error);
                        });
                      }
                    }
                  } catch (photoError) {
                    // Data can still be migrated even if the old photo database is unavailable.
                    photoStatus = referencedPhotoIds.size > 0 ? 'unavailable' : 'ok';
                  } finally {
                    if (db) db.close();
                  }
                }
                NativeBridge.deliver(JSON.stringify({found:true, data:raw, photos:photos, photoStatus:photoStatus}));
              } catch (error) {
                NativeBridge.deliver(JSON.stringify({found:false, error:String(error)}));
              }
            })();
        """.trimIndent()
    }

    private fun handlePayload(raw: String) {
        if (finished) return
        try {
            val decoded = JSONTokener(raw).nextValue() as? String ?: raw
            val payload = JSONObject(decoded)
            if (!payload.optBoolean("found")) {
                finish()
                return
            }
            // Re-check before writing in case another path created the native file.
            if (store.diagnostics().dataFileFound) {
                finish()
                return
            }
            val legacyData = JSONObject(payload.getString("data"))
            require(legacyData.optJSONArray("machines") != null) {
                "Старые данные имеют неподдерживаемый формат"
            }
            val legacyPhotos = payload.optJSONObject("photos") ?: JSONObject()
            // Never let an incomplete IndexedDB read block migration of the workout data.
            // If even one referenced image is unavailable, import records without replacing
            // the current photo directory; diagnostics will report missing legacy images.
            val referencedPhotoIds = linkedSetOf<String>()
            legacyData.optJSONArray("photos")?.let { array ->
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.optString("id")
                        ?.takeIf { it.isNotBlank() }?.let(referencedPhotoIds::add)
                }
            }
            legacyData.optJSONArray("machines")?.let { array ->
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.optString("ph")
                        ?.takeIf { it.isNotBlank() && it != "null" }?.let(referencedPhotoIds::add)
                }
            }
            val photosComplete = referencedPhotoIds.all { legacyPhotos.has(it) }
            val photosToImport = if (photosComplete) legacyPhotos else JSONObject()
            val photoStatus = when {
                !photosComplete -> "incomplete"
                else -> payload.optString("photoStatus")
            }
            val envelope = JSONObject()
                .put("v", 2)
                .put("photosIncluded", photosComplete && legacyPhotos.length() > 0)
                .put("data", legacyData)
                .put("photos", photosToImport)
            val result = store.importText(envelope.toString(), allowExistingPhotoIds = true)
            val diagnostics = store.diagnostics()
            val message = when {
                !result.startsWith("Импортировано") -> "Не удалось перенести старые данные. Исходные данные не удалены."
                photoStatus == "overflow" -> "Данные перенесены. Фотографии из старого хранилища превышают допустимый размер и не скопированы; исходное хранилище сохранено."
                photoStatus == "unavailable" -> "Данные перенесены, но старую базу фотографий прочитать не удалось; исходное хранилище сохранено."
                photoStatus == "incomplete" || diagnostics.missingPhotos > 0 -> "Данные перенесены, но часть старых фотографий недоступна. Исходное хранилище сохранено."
                else -> "Старые данные успешно перенесены."
            }
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(activity, "Не удалось перенести старые данные. Исходное хранилище не изменено.", Toast.LENGTH_LONG).show()
        } finally {
            finish()
        }
    }

    private fun finish() {
        if (finished) return
        finished = true
        handler.removeCallbacks(timeout)
        webView?.let { view ->
            view.stopLoading()
            view.removeJavascriptInterface("NativeBridge")
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        webView = null
    }
}
