package com.fonte.ui

import com.fonte.i18n.S

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Écran de choix d'une valeur : les valeurs les plus utilisées sont proposées en
 * premier et validées en un seul appui. Le pavé numérique reste accessible dessous
 * pour toute valeur inédite.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValuePicker(
    title: String,
    subtitle: String?,
    unit: String,
    suggestions: List<Double>,
    formatSuggestion: (Double) -> String,
    onBack: () -> Unit,
    onPick: (Double) -> Unit,
    allowDecimal: Boolean = true,
    highlightFirst: Boolean = true
) {
    var input by remember { mutableStateOf("") }
    val typed = input.toDoubleOrNull()

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = title, subtitle = subtitle, onBack = onBack)

        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 20.dp)
        ) {
            if (suggestions.isNotEmpty()) {
                Box(
                    Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        suggestions.forEachIndexed { index, value ->
                            SuggestionChip(
                                label = formatSuggestion(value),
                                primary = highlightFirst && index == 0,
                                onClick = { onPick(value) }
                            )
                        }
                    }
                }
            }

            // Le pavé reste collé en bas de l'écran, sous le pouce.
            Spacer(Modifier.weight(1f))

            NumDisplay(value = input, unit = unit)
            Spacer(Modifier.height(12.dp))
            NumPad(
                value = input,
                onValueChange = { input = it },
                allowDecimal = allowDecimal
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = S.t("valider"),
                enabled = typed != null && typed > 0,
                onClick = { typed?.let(onPick) }
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun SuggestionChip(label: String, primary: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (primary) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (primary) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .height(52.dp)
    ) {
        Box(
            Modifier.padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
