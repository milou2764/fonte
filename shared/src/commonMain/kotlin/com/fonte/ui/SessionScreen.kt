package com.fonte.ui

import com.fonte.data.today
import com.fonte.data.formatFr
import com.fonte.data.nowMillis

import kotlinx.datetime.LocalDate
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.fonte.data.Phase
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo
import com.fonte.data.SetEntry
import com.fonte.data.epley
import com.fonte.data.fmtElapsed
import com.fonte.data.fmtVolume
import com.fonte.data.fmtWeight
import com.fonte.platform.RestTimer
import com.fonte.platform.rememberNotificationPermissionRequest
import kotlinx.coroutines.delay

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
    onPickWeight: (Long, Int) -> Unit,
    /** Série au maximum : on demande les reps faites, la masse suivra. */
    onPickReps: (Long) -> Unit,
    onGuide: (Long) -> Unit = {}
) {
    var sets by remember { mutableStateOf(Repo.sessionSets(sessionId)) }
    var dismissedOneRm by remember { mutableStateOf(setOf<Long>()) }
    var dayId by remember { mutableStateOf(Repo.sessionProgramDayId(sessionId)) }
    var pickingDay by remember { mutableStateOf(false) }

    val program = remember { Repo.activeProgram() }
    // Cycle et phase en cours : ils modulent les lignes du jour (volume, force, décharge).
    val cycle = remember(program) { program?.let { Repo.cycleIndex(it) } ?: 0 }
    val phase = remember(program) { program?.let { Repo.phaseFor(it) } ?: Phase.FORCE }
    // Le jour retenu pour la séance, sinon celui qui suit le dernier jour fait.
    val day = remember(dayId, program) {
        (dayId?.let { Repo.programDay(it) } ?: program?.let { Repo.suggestedProgramDay(it) })?.inPhase(phase)
    }
    // Après une décharge, les mouvements en % dont la référence date d'avant : à retester.
    val retest = remember(program) { program?.let { Repo.retestCandidates(it) }.orEmpty() }
    val exercises = remember(sets) { Repo.groupByExercise(sets) }
    // Force de référence par exercice de la séance, pour lire chaque charge en % du 1RM.
    val refs = remember(exercises) { exercises.associate { it.exerciseId to Repo.strengthRef(it.exerciseId) } }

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

    fun logPrescribed(item: ProgramItem, done: Int) {
        attach(item.dayId)
        // Dernière série au max : le nombre de reps est ce qu'on veut savoir.
        if (item.effectiveAmrap && done >= item.effectiveSets - 1) {
            onPickReps(item.exerciseId)
            return
        }
        val prescribed = item.resolvedWeight
        if (prescribed == null && item.loadKind == LoadKind.POURCENT) {
            // Pourcentage d'un 1RM inconnu : la charge se choisit à la main.
            onPickWeight(item.exerciseId, item.reps)
            return
        }
        val weight = prescribed ?: Repo.lastSetFor(item.exerciseId)?.weight ?: 0.0
        val rest = item.restSeconds
            ?: Repo.restSuggestions(item.exerciseId).firstOrNull()?.value?.toInt() ?: 90
        Repo.addSet(sessionId, item.exerciseId, item.reps, weight, rest)
        reload()
    }

    val setCount = sets.size
    val volume = sets.sumOf { it.reps * it.weight }

    // Chronomètre de récupération : il repart de la dernière série enregistrée, quel
    // que soit l'exercice, et se rafraîchit tant que l'écran est affiché.
    val lastSet = sets.maxWithOrNull(compareBy({ it.performedAt }, { it.id }))
    val lastAt = lastSet?.performedAt
    var skippedRestFor by remember { mutableStateOf<Long?>(null) }
    // Fin de la récup prescrite sur la dernière série ; null si passée à la main.
    val restEnd = lastSet
        ?.takeIf { it.restSeconds > 0 && it.id != skippedRestFor }
        ?.let { it.performedAt + it.restSeconds * 1000L }
    var now by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(lastAt, restEnd) {
        var rang = false
        while (lastAt != null) {
            now = nowMillis()
            // Au premier plan, on sonne à l'heure juste sans attendre l'alarme système,
            // qui peut glisser quand l'app n'a pas le droit aux alarmes exactes.
            if (restEnd != null && !rang && now >= restEnd) {
                rang = true
                RestTimer.finish(lastSet?.exerciseName ?: "")
            }
            delay(1000)
        }
    }

    // La notification a besoin d'une permission sur Android 13+ : demandée à la
    // première récup, là où l'usager comprend à quoi elle sert.
    val askNotifications = rememberNotificationPermissionRequest { granted ->
        // La permission vient d'arriver : le compte à rebours posté avant a été ignoré,
        // on le republie pour que cette première récup soit visible dans le volet.
        val end = restEnd
        if (granted && end != null && end > nowMillis()) {
            RestTimer.schedule(end, lastSet?.exerciseName ?: "")
        }
    }
    // Une seule demande par séance : refusée, on n'insiste pas à chaque série.
    var askedNotifications by remember { mutableStateOf(false) }
    LaunchedEffect(lastSet?.id, restEnd) {
        val end = restEnd ?: return@LaunchedEffect
        if (end <= nowMillis()) return@LaunchedEffect
        if (!RestTimer.canNotify() && !askedNotifications) {
            askedNotifications = true
            askNotifications()
        }
        RestTimer.schedule(end, lastSet?.exerciseName ?: "")
    }

    // Exercice de la séance ayant atteint le seuil de séances sans point de 1RM.
    val oneRmCandidate = remember(exercises, dismissedOneRm, retest) {
        retest.firstOrNull { it !in dismissedOneRm }
            ?: exercises.map { it.exerciseId }.firstOrNull { it !in dismissedOneRm && Repo.shouldProposeOneRm(it) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Séance du jour",
            subtitle = today()
                .formatFr("EEEE d MMMM")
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
                        cycleLabel = if (program.periodized) "Cycle ${cycle + 1} · ${phase.label}" else null,
                        onLog = ::logPrescribed,
                        onGuide = onGuide,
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
                        ref = refs[exercise.exerciseId],
                        onTitle = { onGuide(exercise.exerciseId) },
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

        val remaining = restEnd?.let { it - now }?.takeIf { it > 0 }
        if (remaining != null && lastSet != null) {
            RestCountdown(
                remainingMillis = remaining,
                totalMillis = lastSet.restSeconds * 1000L,
                label = lastSet.exerciseName,
                onSkip = {
                    skippedRestFor = lastSet.id
                    RestTimer.cancel()
                }
            )
        } else if (exercises.isNotEmpty()) {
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
            reason = if (oneRmCandidate in retest) "La décharge est finie : c'est le moment de retester ta force maximale."
            else "$ONE_RM_SESSION_THRESHOLD séances sur cet exercice depuis le dernier point. C'est le moment d'enregistrer ta force maximale.",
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

/**
 * Compte à rebours de la récup prescrite sur la dernière série. Le temps restant
 * s'affiche en gros : c'est la seule chose qu'on regarde entre deux séries.
 */
@Composable
private fun RestCountdown(
    remainingMillis: Long,
    totalMillis: Long,
    label: String,
    onSkip: () -> Unit
) {
    val fraction = (remainingMillis.toFloat() / totalMillis.coerceAtLeast(1)).coerceIn(0f, 1f)
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "RÉCUPÉRATION · $label",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                    Text(
                        fmtElapsed(remainingMillis + 999),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum")
                    )
                }
                TextButton(onClick = onSkip) { Text("Passer") }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

/** Le jour de programme à faire, chaque ligne enregistrable d'un appui. */
@Composable
private fun ProgramPanel(
    programName: String,
    day: ProgramDay,
    sets: List<SetEntry>,
    cycleLabel: String?,
    onLog: (ProgramItem, Int) -> Unit,
    onGuide: (Long) -> Unit,
    onChangeDay: () -> Unit
) {
    val done = day.items.sumOf { minOf(it.doneIn(sets), it.effectiveSets) }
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
                    Text(
                        listOfNotNull(cycleLabel, day.durationLabel.takeIf { day.items.isNotEmpty() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    val done = item.doneIn(sets)
                    PrescriptionRow(item = item, done = done, onLog = { onLog(item, done) }, onGuide = { onGuide(item.exerciseId) })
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
private fun PrescriptionRow(item: ProgramItem, done: Int, onLog: () -> Unit, onGuide: () -> Unit) {
    val complete = done >= item.effectiveSets
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Le nom ouvre la fiche : exécution, muscles et vidéo, sans quitter la séance.
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onGuide)
                .padding(vertical = 2.dp)
        ) {
            Text(
                item.exerciseName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (complete) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                item.prescriptionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "$done/${item.effectiveSets}",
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
    ref: com.fonte.data.StrengthRef?,
    onTitle: () -> Unit,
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
                // Le nom ouvre la fiche : exécution et muscles, sans quitter la séance.
                Text(
                    exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTitle)
                        .padding(vertical = 2.dp)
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
                    intensity = charge.intensityLabel(ref),
                    onRepeat = { onRepeat(charge) },
                    onRemove = { onRemove(charge) }
                )
            }
        }
    }
}

/** Une charge de l'exercice, avec les répétitions tenues à cette charge. */
@Composable
private fun ChargeLine(charge: ChargeGroup, intensity: String?, onRepeat: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${charge.loadLabel} · ${charge.repsLabel}" +
                (intensity?.let { " · $it" } ?: "") +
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
    reason: String,
    onDismiss: () -> Unit,
    onEstimate: (Double) -> Unit,
    onTest: () -> Unit
) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val best = remember(exerciseId) { Repo.bestSetForOneRm(exerciseId) }
    val previous = remember(exerciseId) { Repo.latestOneRm(exerciseId) }
    val estimate = best?.let { Repo.oneRmEstimate(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("1RM — $name") },
        text = {
            Column {
                Text(reason)
                if (best != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Estimation : ${fmtWeight(estimate!!)} kg",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "d'après ta meilleure série : ${best.label}",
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
