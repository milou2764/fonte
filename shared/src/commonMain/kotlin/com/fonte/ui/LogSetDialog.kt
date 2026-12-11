package com.fonte.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.fmtWeight
import com.fonte.i18n.S

/** Pas des boutons − / + : le plus petit saut chargeable sur une barre. */
private const val WEIGHT_STEP = 2.5

/**
 * La série à enregistrer, sur un seul écran : la charge et les répétitions déjà
 * remplies avec ce que propose le programme. « OK » suffit quand on a fait ce qui
 * était prévu ; sinon on ajuste d'un appui (− / +) ou au clavier.
 *
 * [weight] null : aucune charge connue, le champ est vide et « OK » attend qu'on le
 * remplisse. Au poids du corps, 0 veut dire le corps seul et une valeur négative une
 * assistance, comme partout ailleurs.
 */
@Composable
fun LogSetDialog(
    exerciseName: String,
    weight: Double?,
    reps: Int,
    /** La série au max : les reps sont à renseigner, celles prévues ne sont qu'un départ. */
    atMax: Boolean,
    bodyweight: Boolean,
    /** Exercice à la barre : les disques de chaque côté suivent la charge tapée. */
    barbell: Boolean = false,
    /** Une tenue chronométrée : les « répétitions » sont des secondes. */
    timed: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (weight: Double, reps: Int) -> Unit
) {
    var weightText by remember { mutableStateOf(weight?.let { fmtWeight(it) } ?: "") }
    var repsText by remember { mutableStateOf(reps.toString()) }
    val w = weightText.replace(',', '.').toDoubleOrNull()
    val r = repsText.toIntOrNull()
    val ok = w != null && (bodyweight || w >= 0) && r != null && r > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (atMax) S.f("serie_au_max_de", exerciseName) else exerciseName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Stepper(
                    label = S.t("charge_kg"),
                    value = weightText,
                    onValue = { weightText = it },
                    decimal = true,
                    onMinus = { weightText = fmtWeight((w ?: 0.0) - WEIGHT_STEP) },
                    onPlus = { weightText = fmtWeight((w ?: 0.0) + WEIGHT_STEP) }
                )
                // À la barre, les disques suivent la charge au fil des − / +.
                val plates = if (barbell) w?.let { com.fonte.data.Plates.perSide(it) } else null
                if (plates != null) Text(
                    if (plates.isEmpty()) S.t("barre_seule") else S.f("par_cote", com.fonte.data.Plates.label(plates)),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (bodyweight) Text(
                    S.t("zero_poids_du_corps"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Stepper(
                    label = if (timed) S.t("secondes") else S.t("repetitions"),
                    value = repsText,
                    onValue = { repsText = it.filter(Char::isDigit) },
                    decimal = false,
                    onMinus = { repsText = ((r ?: 1) - 1).coerceAtLeast(1).toString() },
                    onPlus = { repsText = ((r ?: 0) + 1).toString() }
                )
                if (atMax) Text(
                    S.t("serie_au_max_aide"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(w!!, r!!) }, enabled = ok) { Text(S.t("ok")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}

@Composable
private fun Stepper(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    decimal: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = onMinus, modifier = Modifier.size(48.dp)) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        FilledTonalIconButton(onClick = onPlus, modifier = Modifier.size(48.dp)) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}
