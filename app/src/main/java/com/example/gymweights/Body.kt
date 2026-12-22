package com.example.gymweights

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

@Composable
private fun BodyLayer(sex: String, view: String, name: String, tint: Color) {
    val bmp = remember(sex, view, name) {
        BodyAssets.data["${sex}_${view}_$name"]?.let {
            val b = Base64.decode(it, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)
        }?.asImageBitmap()
    }
    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(tint))
}

/** Карта мышц. sex: "m" или "f"; tired: legs, chest, back, shoulders, arms (оранжевые). */
@Composable
fun BodyMap(sex: String, tired: Set<String>, fresh: Color, hot: Color, line: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (view in listOf("front", "back")) Box(Modifier.weight(1f).fillMaxHeight()) {
            BodyLayer(sex, view, "base", Color(0xFF59616B))
            listOf("sh" to "shoulders", "ar" to "arms", "lg" to "legs",
                (if (view == "front") "ch" else "bk") to (if (view == "front") "chest" else "back")).plus(if (view == "front") listOf("ab" to "abs") else emptyList()).forEach { (file, group) ->
                BodyLayer(sex, view, file, if (group in tired) hot else fresh)
            }
            BodyLayer(sex, view, "line", line)
        }
    }
}
