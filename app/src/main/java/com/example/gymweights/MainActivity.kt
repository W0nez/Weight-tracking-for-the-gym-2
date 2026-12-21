package com.example.gymweights

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        setContent { App(store) }
    }
}

fun date(t: Long, f: String = "d MMM") =
    java.text.SimpleDateFormat(f, java.util.Locale("ru")).format(java.util.Date(t))

@Composable
fun App(s: Store) {
    s.rev
    val settings = s.data.getJSONObject("settings")
    val dark = when (settings.optString("mode")) {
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
        val machine = s.data.getJSONArray("machines").list().find { it.optString("id") == open }
        BackHandler(open != null) { open = null }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (s.broken) Text("Файл данных повреждён и не перезаписывается. Импортируйте копию в настройках.", color = MaterialTheme.colorScheme.error)
                    when {
                        machine != null -> Machine(s, machine) { open = null }
                        tab == 0 -> Home(s) { tab = 5 }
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
