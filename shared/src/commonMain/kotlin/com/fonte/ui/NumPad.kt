package com.fonte.ui

import androidx.compose.foundation.clickable
import com.fonte.i18n.S
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Pavé numérique tactile. Utilisé partout où l'usager doit entrer une valeur
 * arbitraire (masse, répétitions, calories, poids de corps) sans passer par le
 * clavier système, plus lent et plus encombrant.
 */
@Composable
fun NumPad(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowDecimal: Boolean = true
) {
    fun type(key: String) {
        onValueChange(
            when (key) {
                "⌫" -> value.dropLast(1)
                "." -> if (!allowDecimal || value.contains('.')) value else (value.ifEmpty { "0" }) + "."
                else -> if (value == "0") key else value + key
            }
        )
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { key -> Key(key) { type(key) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (allowDecimal) Key(S.decimal.toString()) { type(".") } else Spacer()
            Key("0") { type("0") }
            Key("⌫") { type("⌫") }
        }
    }
}

@Composable
private fun RowScope.Key(label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .weight(1f)
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
private fun RowScope.Spacer() {
    Box(
        Modifier
            .weight(1f)
            .height(58.dp)
    )
}

/** Affichage de la valeur en cours de saisie, avec son unité. */
@Composable
fun NumDisplay(value: String, unit: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            value.ifEmpty { "0" }.replace('.', S.decimal),
            style = MaterialTheme.typography.displaySmall,
            color = if (value.isEmpty()) MaterialTheme.colorScheme.outline
            else MaterialTheme.colorScheme.primary
        )
        Text(
            " $unit",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
