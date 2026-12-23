package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

/** One theme as a small picture of the app: its background, a line of text, a button and the colour of each state. */
@Composable
private fun ThemeTile(def: ThemeDef, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .border(if (selected) 3.dp else 1.dp, if (selected) def.accent else def.outline, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(Brush.verticalGradient(listOf(def.bgTop, def.bg))),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.width(70.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(def.text.copy(alpha = 0.9f)))
                Box(modifier = Modifier.width(46.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(def.textMuted))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Brush.horizontalGradient(listOf(def.accent, def.accent2))),
                    )
                    Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(def.surface2).border(1.dp, def.outline, CircleShape))
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp).clip(CircleShape).background(def.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = def.onAccent, modifier = Modifier.size(15.dp))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().background(def.surface).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(def.name, style = MaterialTheme.typography.labelMedium, color = def.text, maxLines = 1, modifier = Modifier.weight(1f))
            for (col in listOf(def.listening, def.thinking, def.speaking)) {
                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(col))
            }
        }
    }
}

/** Settings > Look > Theme: the professional themes first, then the rest, two to a row. */
@Composable
fun ThemePicker(prefs: Prefs) {
    var current by remember { mutableStateOf(Pal.def.id) }
    val all = availableThemes()
    val pro = PRO_THEME_IDS.mapNotNull { id -> all.firstOrNull { it.id == id } }
    val more = all.filter { it.id !in PRO_THEME_IDS }
    fun pick(t: ThemeDef) {
        Pal.apply(t)
        prefs.theme = t.id
        current = t.id
    }
    @Composable
    fun group(title: String, list: List<ThemeDef>) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Pal.textMuted, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
        list.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t -> ThemeTile(t, current == t.id, Modifier.weight(1f)) { pick(t) } }
                if (row.size == 1) Box(modifier = Modifier.weight(1f)) {}
            }
        }
    }
    group("Professional", pro)
    if (more.isNotEmpty()) group("More themes", more)
}
