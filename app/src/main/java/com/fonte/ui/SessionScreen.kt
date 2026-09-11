package com.fonte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.ChargeGroup
import com.fonte.data.ExerciseSets
import com.fonte.data.LoadKind
import com.fonte.data.ONE_RM_SESSION_THRESHOLD
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo
import com.fonte.data.SetEntry
import com.fonte.data.epley
import com.fonte.data.fmtElapsed
import com.fonte.data.fmtVolume
import com.fonte.data.fmtWeight
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Séance du jour. Une carte par exercice, et dans chacune une ligne par charge portant
 * un « +1 » : refaire une série ne coûte qu'un appui, au lieu des quatre écrans de
 * l'assistant. Le temps écoulé depuis la dernière série, tous exercices confondus,
 * tient lieu de chronomètre de récupération.
 *
 * Quand un programme est actif, le jour à faire s'affiche en tête et chacune de ses
 * lignes s'enregistre aussi d'un seul appui, répétitions et charge déjà prescrites.
 */
@Composable
fun SessionScreen(
    sessionId: Long,
    onBack: () -> Unit,
    onAddSet: () -> Unit,
    onTestOneRm: (Long) -> Unit,
    onPickWeight: (Long, Int) -> Unit
) {
    var sets by remember { mutableStateOf(Repo.sessionSets(sessionId)) }
    var dismissedOneRm by remember { mutableStateOf(setOf<Long>()) }
    var dayId by remember { mutableStateOf(Repo.sessionProgramDayId(sessionId)) }
    var pickingDay by remember { mutableStateOf(false) }

    val program = remember { Repo.activeProgram() }
    // Le jour retenu pour la séance, sinon celui qui suit le dernier jour fait.
    val day = remember(dayId, program) {
        dayId?.let { Repo.programDay(it) } ?: program?.let { Repo.suggestedProgramDay(it) }
    }
    val exercises = remember(sets) { Repo.groupByExercise(sets) }

    fun reload() {
        sets = Repo.sessionSets(sessionId)
    }

    /** Rattache la séance au jour de programme dès qu'on s'en sert. */
    fun attach(target: Long) {
        if (dayId == null) {
            Repo.setSessionProgramDay(sessionId, target)
            dayId = target
        }
    }

    fun logPrescribed(item: ProgramItem) {
        attach(item.dayId)
        val prescribed = item.resolvedWeight
        if (prescribed == null && item.loadKind == LoadKind.POURCENT) {
            // Pourcentage d'un 1RM inconnu : la charge se choisit à la main.
            onPickWeight(item.exerciseId, item.reps)
            return
        }
        val weight = prescribed ?: Repo.lastSetFor(item.exerciseId)?.weight ?: 0.0
        val rest = Repo.restSuggestions(item.exerciseId).firstOrNull()?.value?.toInt() ?: 90
        Repo.addSet(sessionId, item.exerciseId, item.reps, weight, rest)
        reload()
    }

    val setCount = sets.size
    val volume = sets.sumOf { it.reps * it.weight }

    // Chronomètre de récupération : il repart de la dernière série enregistrée, quel
    // que soit l'exercice, et se rafraîchit tant que l'écran est affiché.
    val lastAt = sets.maxOfOrNull { it.performedAt }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastAt) {
        while (lastAt != null) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    // Exercice de la séance ayant atteint le seuil de séances sans point de 1RM.
    val oneRmCandidate = remember(exercises, dismissedOneRm) {
        exercises.map { it.exerciseId }
            .firstOrNull { it !in dismissedOneRm && Repo.shouldProposeOneRm(it) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Séance du jour",
            subtitle = LocalDate.now()
                .format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
                .replaceFirstChar { it.uppercase() },
            onBack = onBack
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (program != null && day != null) {
                item(key = "program") {
                    ProgramPanel(
                        programName = program.name,
                        day = day,
                        sets = sets,
                        onLog = ::logPrescribed,
                        onChangeDay = { pickingDay = true }
                    )
                }
            }

            if (exercises.isEmpty()) {
                item(key = "empty") {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        if (day != null) "Aucune série enregistrée.\nAppuie sur « +1 » d'une ligne du programme."
                        else "Aucune série pour l'instant.\nAppuie sur « Ajouter une série ».",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                item(key = "done-label") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "SÉRIES ENREGISTRÉES",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(exercises, key = { it.exerciseId }) { exercise ->
                    ExerciseCard(
                        exercise = exercise,
                        // « +1 » refait la dernière série tenue à cette charge.
                        onRepeat = { charge ->
                            val last = charge.sets.last()
                            Repo.addSet(
                                sessionId, charge.exerciseId, last.reps, charge.weight, last.restSeconds
                            )
                            reload()
                        },
                        onRemove = { charge ->
                            Repo.deleteSet(charge.setIds.last())
                            reload()
                        }
                    )
                }
            }
        }

        if (exercises.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "$setCount ${if (setCount > 1) "séries" else "série"}" +
                        if (volume > 0) " · ${fmtVolume(volume)} kg" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lastAt != null) {
                    Text(
                        "Repos ${fmtElapsed(now - lastAt)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Ajouter une série", onClick = onAddSet)
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickingDay && program != null) {
        AlertDialog(
            onDismissRequest = { pickingDay = false },
            title = { Text("Jour du programme") },
            text = {
                Column {
                    program.days.forEach { candidate ->
                        MenuAction(
                            candidate.title + if (candidate.id == day?.id) "  ·  en cours" else "",
                            {
                                Repo.setSessionProgramDay(sessionId, candidate.id)
                                dayId = candidate.id
                                pickingDay = false
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text("Annuler") } }
        )
    }

    if (oneRmCandidate != null) {
        OneRmDialog(
            exerciseId = oneRmCandidate,
            onDismiss = { dismissedOneRm = dismissedOneRm + oneRmCandidate },
            onEstimate = { estimate ->
                Repo.addOneRm(oneRmCandidate, estimate, estimated = true)
                dismissedOneRm = dismissedOneRm + oneRmCandidate
            },
            onTest = {
                dismissedOneRm = dismissedOneRm + oneRmCandidate
                onTestOneRm(oneRmCandidate)
            }
        )
    }
}

/** Le jour de programme à faire, chaque ligne enregistrable d'un appui. */
@Composable
private fun ProgramPanel(
    programName: String,
    day: ProgramDay,
    sets: List<SetEntry>,
    onLog: (ProgramItem) -> Unit,
    onChangeDay: () -> Unit
) {
    val done = day.items.sumOf { minOf(it.doneIn(sets), it.sets) }
    val complete = day.setCount > 0 && done >= day.setCount

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "PROGRAMME · $programName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(day.title, style = MaterialTheme.typography.titleMedium)
                }
                TextButton(onClick = onChangeDay) { Text("Changer") }
            }

            if (day.items.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Aucun exercice prévu ce jour-là.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.height(6.dp))
                day.items.forEach { item ->
                    PrescriptionRow(item = item, done = item.doneIn(sets), onLog = { onLog(item) })
                }
                Spacer(Modifier.height(4.dp))
                val label = "$done ${if (done > 1) "séries" else "série"} sur ${day.setCount}"
                Text(
                    if (complete) "Jour terminé — $label" else label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (complete) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PrescriptionRow(item: ProgramItem, done: Int, onLog: () -> Unit) {
    val complete = done >= item.sets
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.exerciseName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (complete) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                "${item.volumeLabel} · ${item.loadLabel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "$done/${item.sets}",
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            color = if (complete) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        SmallAction("+1", onLog, primary = !complete)
    }
}

/** Un exercice de la séance : son total, puis une ligne par charge soulevée. */
@Composable
private fun ExerciseCard(
    exercise: ExerciseSets,
    onRepeat: (ChargeGroup) -> Unit,
    onRemove: (ChargeGroup) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${exercise.setCount} ${if (exercise.setCount > 1) "séries" else "série"}" +
                        if (exercise.volumeKg > 0) " · ${fmtVolume(exercise.volumeKg)} kg" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            exercise.charges.forEach { charge ->
                ChargeLine(
                    charge = charge,
                    onRepeat = { onRepeat(charge) },
                    onRemove = { onRemove(charge) }
                )
            }
        }
    }
}

/** Une charge de l'exercice, avec les répétitions tenues à cette charge. */
@Composable
private fun ChargeLine(charge: ChargeGroup, onRepeat: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${charge.loadLabel} · ${charge.repsLabel}" +
                (charge.restLabel?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        SmallAction("−", onRemove)
        Spacer(Modifier.size(6.dp))
        SmallAction("+1", onRepeat, primary = true)
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit, primary: Boolean = false) {
    Surface(
        color = if (primary) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (primary) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .size(width = 48.dp, height = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Proposé une fois le seuil de séances atteint sur un exercice : soit on retient
 * l'estimation calculée depuis la meilleure série, soit l'usager saisit un 1RM
 * réellement testé en salle.
 */
@Composable
private fun OneRmDialog(
    exerciseId: Long,
    onDismiss: () -> Unit,
    onEstimate: (Double) -> Unit,
    onTest: () -> Unit
) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val best = remember(exerciseId) { Repo.bestSetForOneRm(exerciseId) }
    val previous = remember(exerciseId) { Repo.latestOneRm(exerciseId) }
    val estimate = best?.let { epley(it.weight, it.reps) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("1RM — $name") },
        text = {
            Column {
                Text(
                    "$ONE_RM_SESSION_THRESHOLD séances sur cet exercice depuis le dernier point. " +
                        "C'est le moment d'enregistrer ta force maximale."
                )
                if (best != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Estimation : ${fmtWeight(epley(best.weight, best.reps))} kg",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "d'après ta meilleure série : ${fmtWeight(best.weight)} kg × ${best.reps}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (previous != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Précédent : ${fmtWeight(previous.weight)} kg " +
                            if (previous.estimated) "(estimé)" else "(testé)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (estimate != null) {
                TextButton(onClick = { onEstimate(estimate) }) { Text("Retenir l'estimation") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Plus tard") }
                TextButton(onClick = onTest) { Text("J'ai testé") }
            }
        }
    )
}
