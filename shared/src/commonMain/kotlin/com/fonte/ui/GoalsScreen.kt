package com.fonte.ui

import com.fonte.data.formatFr
import com.fonte.data.parseFrDate
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.CoachPlan
import com.fonte.data.ExerciseGoal
import com.fonte.data.Outlook
import com.fonte.data.Verdict
import com.fonte.data.GoalRecord
import com.fonte.data.Repo
import com.fonte.data.SetEntry
import com.fonte.data.VamevalGoal
import com.fonte.data.fmtWeight
import com.fonte.data.vamevalSpeed

/**
 * Les objectifs fixés par exercice : ce qui reste à décrocher en tête, ce qui est
 * atteint en dessous. L'avancement vient des séries enregistrées, l'usager n'a
 * jamais à cocher quoi que ce soit.
 */
@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onVameval: () -> Unit,
    onOpenProgram: (Long) -> Unit
) {
    val goals = remember { Repo.goals() }
    val outlooks = remember { Repo.outlooks().associateBy { it.exerciseId } }
    var proposing by remember { mutableStateOf(false) }
    val vameval = remember { Repo.vamevalGoal() }
    // La carte reste accessible après un abandon d'objectif : les tests, eux, restent.
    val hasVameval = remember { vameval != null || Repo.vamevalTests(limit = 1).isNotEmpty() }
    var choosing by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Objectifs",
            subtitle = "Un cap par exercice",
            onBack = onBack
        )

        if (goals.isEmpty() && !hasVameval) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Aucun objectif pour l'instant.\n\nFixe une charge à atteindre, un nombre " +
                        "de répétitions, ou les deux : l'application suit l'avancement à partir " +
                        "de tes séries.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(goals, key = { it.exerciseId }) { goal ->
                    GoalCard(goal = goal, outlook = outlooks[goal.exerciseId], onClick = { onEdit(goal.exerciseId) })
                }

                if (hasVameval) {
                    item(key = "vameval-label") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "COURSE À PIED",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item(key = "vameval") {
                        VamevalCard(goal = vameval, onClick = onVameval)
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Ajouter un objectif", onClick = { choosing = true })
            if (goals.any { !it.reached }) {
                TextButton(onClick = { proposing = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Proposer un programme pour mes objectifs")
                }
                Spacer(Modifier.height(6.dp))
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (proposing) {
        GoalProgramDialog(
            onDismiss = { proposing = false },
            onCreate = { plan ->
                proposing = false
                onOpenProgram(Repo.createGoalProgram(plan))
            }
        )
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Quel objectif ?") },
            text = {
                Column {
                    MenuAction("Sur un exercice", {
                        choosing = false
                        onAdd()
                    })
                    MenuAction("Palier VAMEVAL", {
                        choosing = false
                        onVameval()
                    })
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text("Annuler") } }
        )
    }
}

/** L'objectif de course, distinct des objectifs de charge mais lu de la même façon. */
@Composable
private fun VamevalCard(goal: VamevalGoal?, onClick: () -> Unit) {
    val accent = if (goal?.reached == true) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "VAMEVAL",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (goal != null) {
                    Text(
                        if (goal.reached) "✓ atteint" else "${Math.round(goal.progress * 100)} %",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                }
            }

            if (goal == null) {
                Text(
                    "Aucun palier visé",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            Text(
                "Objectif : palier ${fmtWeight(goal.targetStage)} · " +
                    "${fmtWeight(vamevalSpeed(goal.targetStage))} km/h",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { goal.progress },
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                goal.latest?.let {
                    "Dernier test : palier ${fmtWeight(it.stage)} " +
                        "(${fmtWeight(it.speed)} km/h) le ${shortDate(it.day)}"
                } ?: "Aucun test enregistré",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GoalCard(goal: ExerciseGoal, outlook: Outlook?, onClick: () -> Unit) {
    val accent = if (goal.reached) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    goal.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (goal.reached) "✓ atteint" else "${Math.round(goal.progress * 100)} %",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
            }
            outlook?.let { o ->
                Text(
                    o.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (o.verdict) {
                        Verdict.REALISTE -> MaterialTheme.colorScheme.secondary
                        Verdict.AMBITIEUX -> MaterialTheme.colorScheme.primary
                        Verdict.IRREALISTE -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                "Objectif : ${goal.targetLabel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { goal.progress },
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(10.dp))

            Text(
                goalDetail(goal),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            goal.record?.let { record ->
                Spacer(Modifier.height(2.dp))
                Text(
                    recordLine(record),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun goalDetail(goal: ExerciseGoal): String {
    goal.achievedBy?.let { return "Atteint le ${dayLabel(it)} : ${it.label}" }
    val best = goal.bestSet ?: return "Aucune série enregistrée sur cet exercice"
    return "Meilleure série : ${best.label} le ${dayLabel(best)}"
}

/**
 * Depuis combien de séances le record tient. Le jour du record n'est répété que
 * s'il a été égalé depuis : sinon la ligne au-dessus le donne déjà.
 */
private fun recordLine(record: GoalRecord): String {
    if (record.sessionsSince == 0) {
        return if (record.equalled) "Record égalé à ta dernière séance"
        else "Record établi à ta dernière séance"
    }
    val count = "${record.sessionsSince} " +
        if (record.sessionsSince > 1) "séances" else "séance"
    return if (record.equalled) {
        "$count depuis ta dernière tentative, le ${shortDate(record.lastAttemptDay)}"
    } else {
        "$count depuis ce record"
    }
}

private fun dayLabel(set: SetEntry): String = shortDate(set.day)

/**
 * Fixation de l'objectif. Les deux champs sont facultatifs, mais pas ensemble :
 * les remplir tous les deux impose de tenir la charge ET les répétitions dans une
 * même série, ce que l'écran annonce explicitement.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditGoalScreen(exerciseId: Long, onBack: () -> Unit, onDone: () -> Unit) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val existing = remember(exerciseId) { Repo.goal(exerciseId) }
    val heaviest = remember(exerciseId) { Repo.heaviestSet(exerciseId) }
    val longest = remember(exerciseId) { Repo.longestSet(exerciseId) }

    var weightText by remember { mutableStateOf(existing?.targetWeight?.let { fmtWeight(it) } ?: "") }
    var repsText by remember { mutableStateOf(existing?.targetReps?.toString() ?: "") }
    var dateText by remember { mutableStateOf(existing?.targetDate?.formatFr(GoalDateFmt) ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val targetDate = runCatching { parseFrDate(dateText) }.getOrNull()

    val weight = weightText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val reps = repsText.toIntOrNull()?.takeIf { it > 0 }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = name,
            subtitle = if (existing != null) "Modifier l'objectif" else "Nouvel objectif",
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "OÙ TU EN ES",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            heaviest == null -> "Aucune série enregistrée sur cet exercice."
                            longest == null || longest.id == heaviest.id -> "Meilleure série : ${heaviest.label}"
                            else -> "Plus lourde : ${heaviest.label} · plus longue : ${longest.label}"
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                label = { Text("Charge à atteindre") },
                suffix = { Text("kg") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            val weightChips = remember(heaviest) { weightTargets(heaviest?.weight) }
            if (weightChips.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    weightChips.forEach { value ->
                        SuggestionChip(
                            label = "${fmtWeight(value)} kg",
                            primary = false,
                            onClick = { weightText = fmtWeight(value) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = repsText,
                onValueChange = { repsText = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("Répétitions à atteindre") },
                suffix = { Text("reps") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = dateText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(8)
                    dateText = buildString {
                        digits.forEachIndexed { i, c ->
                            if (i == 2 || i == 4) append('/')
                            append(c)
                        }
                    }
                },
                label = { Text("Date cible") },
                placeholder = { Text("JJ/MM/AAAA · facultatif") },
                supportingText = {
                    Text(
                        if (targetDate != null) "L'app jugera si c'est réaliste à ton niveau."
                        else "Sans date, l'app estime combien de semaines il faudrait."
                    )
                },
                isError = dateText.length == 10 && targetDate == null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            val repChips = remember(longest) { repTargets(longest?.reps) }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                repChips.forEach { value ->
                    SuggestionChip(
                        label = "$value reps",
                        primary = false,
                        onClick = { repsText = value.toString() }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (weight != null && reps != null) {
                    "Objectif : ${fmtWeight(weight)} kg × $reps — les deux dans la même série."
                } else {
                    "Renseigne une charge, un nombre de répétitions, ou les deux. " +
                        "Les deux ensemble devront tenir dans la même série."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(
                text = "Enregistrer l'objectif",
                enabled = weight != null || reps != null,
                onClick = {
                    Repo.saveGoal(exerciseId, reps, weight, targetDate)
                    onDone()
                }
            )
            if (existing != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Abandonner cet objectif", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Abandonner l'objectif ?") },
            text = { Text("$name — ${existing?.targetLabel}. Les séries enregistrées ne bougent pas.") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteGoal(exerciseId)
                    confirmDelete = false
                    onDone()
                }) {
                    Text("Abandonner", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Annuler") }
            }
        )
    }
}

/** Paliers au-dessus de la charge la plus lourde déjà soulevée. */
private fun weightTargets(heaviest: Double?): List<Double> {
    if (heaviest == null || heaviest <= 0) return emptyList()
    return listOf(2.5, 5.0, 10.0).map { Math.round((heaviest + it) * 2.0) / 2.0 }
}

/** Paliers au-dessus de la série la plus longue, ou valeurs courantes sans historique. */
private fun repTargets(longest: Int?): List<Int> {
    if (longest == null || longest <= 0) return listOf(8, 10, 12, 15)
    return listOf(1, 2, 5).map { longest + it }
}

private const val GoalDateFmt = "dd/MM/yyyy"

/**
 * Le programme proposé pour les objectifs en cours, tel qu'il sera créé : niveau
 * retenu, jours et lignes, consignes de progression. L'usager le retouche ensuite
 * ligne par ligne comme n'importe quel programme.
 */
@Composable
fun GoalProgramDialog(onDismiss: () -> Unit, onCreate: (CoachPlan) -> Unit) {
    // L'ordre des jours, dans les mots de l'usager : ce qui lui fait mal ne doit pas se suivre.
    var layoutText by remember { mutableStateOf("") }
    val layout = remember(layoutText) { com.fonte.data.Prilepin.parseLayout(layoutText) }
    val plan = remember(layout) { Repo.goalPlan(layout) }
    val outlooks = remember { Repo.outlooks() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Programme pour tes objectifs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Niveau retenu : ${plan.level.label.lowercase()} (${plan.level.detail}), le plus prudent " +
                        "des mouvements visés.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                outlooks.forEach { o ->
                    Text(
                        "· ${o.exerciseName} : ${o.level.level.label.lowercase()}, ${o.level.basis}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "ORDRE DES JOURS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = layoutText,
                    onValueChange = { layoutText = it },
                    placeholder = { Text("Vide : legs, push, pull en alternance") },
                    supportingText = {
                        Text(
                            if (layout.isEmpty()) "Par exemple « pull, push, legs, push » : chaque famille passe en lourd, léger puis moyen."
                            else "Jours : " + layout.joinToString(" → ") { it.short }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                plan.days.forEachIndexed { index, day ->
                    Text("Jour ${index + 1} · ${day.name} · ${day.durationLabel}", style = MaterialTheme.typography.titleMedium)
                    day.items.forEach { item ->
                        Text("· ${item.label}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                plan.warning?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                }
                plan.notes.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(plan) }, enabled = plan.days.isNotEmpty()) { Text("Créer le programme") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
