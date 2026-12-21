package com.example.gymweights

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val store = Store(this)
        setContent { App(store) }
    }
}

private val Teal = Color(0xFF2EC4B6)
private val Orange = Color(0xFFF59E0B)
fun date(t: Long, f: String = "d MMM") = SimpleDateFormat(f, Locale("ru")).format(Date(t))

@Composable
fun App(s: Store) {
    s.rev // перерисовка после сохранения
    val st = s.data.getJSONObject("settings")
    val dark = when (st.optString("mode")) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val n = if (dark) "dark" else "light"
    fun c(k: String) = color(s, n, k)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(base.copy(primary = c("ac"), onPrimary = c("on"), background = c("bg"), onBackground = c("tx"),
        surface = c("card"), surfaceVariant = c("card"), surfaceContainerHighest = c("card"), onSurface = c("tx"),
        onSurfaceVariant = c("mu"), outline = c("ln"), tertiary = c("rc"), error = c("dn"))) {
        var tab by remember { mutableIntStateOf(0) }
        var open by remember { mutableStateOf<String?>(null) }
        val m = s.data.getJSONArray("machines").list().find { it.optString("id") == open }
        BackHandler(open != null) { open = null }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (s.broken) Text("Файл данных повреждён и не перезаписывается. Импортируйте копию в настройках.")
                    when {
                        m != null -> Machine(s, m) { open = null }
                        tab == 0 -> Home(s)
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
    Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }

@Composable fun Title(t: String) = Text(t, fontSize = 28.sp, fontWeight = FontWeight.Bold)

@Composable
fun Number(v: String, label: String, set: (String) -> Unit) = OutlinedTextField(
    v, set, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

