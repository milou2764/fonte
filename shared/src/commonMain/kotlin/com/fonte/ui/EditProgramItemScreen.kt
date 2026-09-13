package com.fonte.ui

import com.fonte.data.Math

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fonte.data.Coach
import com.fonte.data.LoadKind
import com.fonte.data.Prilepin
import com.fonte.data.Repo
import com.fonte.data.StrengthRef
import com.fonte.data.fmtRest
import com.fonte.data.fmtWeight
import com.fonte.data.plateRound

private val DefaultSets = listOf(3, 4, 5)
private val DefaultReps = listOf(5, 8, 10, 12)
private val DefaultPercents = listOf(65.0, 70.0, 75.0, 80.0, 85.0, 90.0)
private val DefaultRests = listOf(60, 90, 120, 180, 240)

/**
 * Une ligne de programme : combien de séries, de combien de répétitions, à quelle
 * charge. La charge se prescrit de trois façons exclusives, d'où des onglets plutôt
 * que trois champs dont deux resteraient vides.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProgramItemScreen(
    dayId: Long,
    exerciseId: Long,
    itemId: Long?,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val day = remember(dayId) { Repo.programDay(dayId) }
    val existing = remember(itemId) { itemId?.let { Repo.programItem(it) } }
    val strength = remember(exerciseId) { Repo.strengthRef(exerciseId) }
    val usedReps = remember(exerciseId) { Repo.repsSuggestions(exerciseId).map { it.value.toInt() } }
    val usedWeights = remember(exerciseId) { Repo.weightSuggestions(exerciseId).map { it.value }.filter { it > 0 } }

    var setsText by remember { mutableStateOf(existing?.sets?.toString() ?: "") }
    var repsText by remember { mutableStateOf(existing?.reps?.toString() ?: "") }
    var kind by remember { mutableStateOf(existing?.loadKind ?: LoadKind.LIBRE) }
    var percentText by remember { mutableStateOf(existing?.percentOneRm?.let { fmtWeight(it) } ?: "") }
    var weightText by remember { mutableStateOf(existing?.weight?.let { fmtWeight(it) } ?: "") }
    var restText by remember { mutableStateOf(existing?.restSeconds?.toString() ?: "") }

    val sets = setsText.toIntOrNull()?.takeIf { it > 0 }
    val reps = repsText.toIntOrNull()?.takeIf { it > 0 }
    val percent = percentText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val weight = weightText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    // Vide = pas de récup prescrite : la séance proposera celle des séries passées.
    val rest = restText.toIntOrNull()?.takeIf { it > 0 }
    val loadReady = when (kind) {
        LoadKind.LIBRE -> true
        LoadKind.POURCENT -> percent != null
        LoadKind.MASSE -> weight != null
    }
    // Intensité jugeable par Prilepin : le % saisi, ou celui que vaut la masse fixe.
    val intensity = when (kind) {
        LoadKind.POURCENT -> percent
        LoadKind.MASSE -> if (weight != null && strength != null && strength.weight > 0)
            Math.round(strength.systemLoad(weight) / strength.weight * 1000) / 10.0 else null
        LoadKind.LIBRE -> null
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = name,
            subtitle = day?.title ?: "Programme",
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            OutlinedTextField(
                value = setsText,
                onValueChange = { setsText = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text("Séries") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            ChipRow(DefaultSets.map { it.toString() }) { setsText = it }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = repsText,
                onValueChange = { repsText = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("Répétitions") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            val repChoices = remember(usedReps) {
                (usedReps + DefaultReps).distinct().take(6).map { it.toString() }
            }
            ChipRow(repChoices) { repsText = it }

            Spacer(Modifier.height(24.dp))
            Text(
                "CHARGE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LoadKind.entries.forEach { candidate ->
                    FilterChip(
                        selected = kind == candidate,
                        onClick = { kind = candidate },
                        label = { Text(kindLabel(candidate)) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            when (kind) {
                LoadKind.LIBRE -> Text(
                    "Aucune charge prescrite : poids du corps, ou la charge du moment. " +
                        "L'application proposera celle de ta dernière série.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LoadKind.POURCENT -> {
                    OutlinedTextField(
                        value = percentText,
                        onValueChange = {
                            percentText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                        },
                        label = { Text("Pourcentage du 1RM") },
                        suffix = { Text("%") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    ChipRow(DefaultPercents.map { "${fmtWeight(it)} %" }, DefaultPercents.map { fmtWeight(it) }) {
                        percentText = it
                    }
                    Spacer(Modifier.height(12.dp))
                    PercentPreview(strength = strength, percent = percent)
                }

                LoadKind.MASSE -> {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                        },
                        label = { Text("Charge") },
                        suffix = { Text("kg") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (usedWeights.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val choices = usedWeights.take(6)
                        ChipRow(choices.map { "${fmtWeight(it)} kg" }, choices.map { fmtWeight(it) }) {
                            weightText = it
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "RÉCUPÉRATION ENTRE LES SÉRIES",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = restText,
                onValueChange = { restText = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("Récupération") },
                suffix = { Text("secondes") },
                placeholder = { Text("libre") },
                supportingText = {
                    Text(
                        if (rest == null) "Vide : la séance reprendra la récup de tes séries passées."
                        else "Le compte à rebours partira sur ${fmtRest(rest)} après chaque série."
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            ChipRow(DefaultRests.map { fmtRest(it) }, DefaultRests.map { it.toString() }) { restText = it }

            if (intensity != null) {
                Spacer(Modifier.height(14.dp))
                PrilepinCard(
                    percent = intensity,
                    sets = sets,
                    reps = reps,
                    onPick = { prescription ->
                        setsText = prescription.sets.toString()
                        repsText = prescription.reps.toString()
                    }
                )
            }

            Spacer(Modifier.height(20.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(
                text = if (existing != null) "Enregistrer" else "Ajouter au programme",
                enabled = sets != null && reps != null && loadReady,
                onClick = {
                    Repo.saveProgramItem(
                        dayId = dayId,
                        itemId = itemId,
                        exerciseId = exerciseId,
                        sets = sets!!,
                        reps = reps!!,
                        percent = if (kind == LoadKind.POURCENT) percent else null,
                        weight = if (kind == LoadKind.MASSE) weight else null,
                        restSeconds = rest
                    )
                    onDone()
                }
            )
            if (itemId != null) {
                TextButton(
                    onClick = {
                        Repo.deleteProgramItem(itemId)
                        onDone()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Retirer du programme", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Ce que donnera le pourcentage une fois converti — ou pourquoi il ne le peut pas. */
@Composable
private fun PercentPreview(strength: StrengthRef?, percent: Double?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            if (strength == null) {
                Text(
                    "Force maximale inconnue sur cet exercice.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    "La ligne reste valable : la charge se calculera dès la première série " +
                        "avec du poids, sans attendre un 1RM testé.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (percent == null) {
                Text(
                    "Référence : ${strength.valueLabel}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    strength.originLabel.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "≈ ${com.fonte.data.fmtLoad(strength.loadFor(percent))}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "${fmtWeight(percent)} % de ${fmtWeight(strength.weight)} kg" +
                        (if (strength.systemBased) " corps compris" else "") +
                        " (${strength.originLabel}), arrondi aux 2,5 kg. " +
                        "La charge suivra l'évolution de ta force.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Ce que dit le tableau de Prilepin de cette intensité : la zone, ses fourchettes,
 * le verdict sur les séries × reps saisies, et des prescriptions à un appui.
 */
@Composable
private fun PrilepinCard(
    percent: Double,
    sets: Int?,
    reps: Int?,
    onPick: (com.fonte.data.Prescription) -> Unit
) {
    val zone = Prilepin.zone(percent)
    val verdict = if (zone != null && sets != null && reps != null) Prilepin.assess(percent, sets, reps) else null
    val suggestions = remember(percent) { Prilepin.suggestions(percent) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "TABLEAU DE PRILEPIN",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            if (zone == null) {
                Text(
                    "${fmtWeight(percent)} % : sous le tableau (qui commence à 55 %). " +
                        "Travail technique ou d'endurance, pas de dose de force à conseiller.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Zone ${zone.label} (${zone.rangeLabel}) : ${zone.repsLabel}, ${zone.totalLabel}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (verdict != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        verdict.label.removePrefix("Prilepin · ").replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyLarge,
                        color = verdictColor(verdict)
                    )
                }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    ChipRow(suggestions.map { "${it.label} (${it.total})" }, suggestions.map { it.label }) { picked ->
                        suggestions.firstOrNull { it.label == picked }?.let(onPick)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    Coach.PRILEPIN_CAVEAT,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Pastilles de saisie rapide : [labels] s'affiche, [values] est ce qui est écrit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(labels: List<String>, values: List<String> = labels, onPick: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        labels.forEachIndexed { index, label ->
            SuggestionChip(label = label, primary = false, onClick = { onPick(values[index]) })
        }
    }
}

private fun kindLabel(kind: LoadKind): String = when (kind) {
    LoadKind.LIBRE -> "Libre"
    LoadKind.POURCENT -> "% du 1RM"
    LoadKind.MASSE -> "Masse fixe"
}
