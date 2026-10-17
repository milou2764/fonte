package com.fonte.ui

import com.fonte.i18n.S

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
import com.fonte.data.GoalMetric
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
    onBuild: () -> Unit
) {
    val goals = remember { Repo.goals() }
    val outlooks = remember { Repo.outlooks().associateBy { it.exerciseId } }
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
            title = S.t("objectifs"),
            subtitle = S.t("un_cap_par_exercice"),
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
                    S.t("aucun_objectif_pour_l_instant_n") +
                        S.t("de_repetitions_ou_les_deux_l") +
                        S.t("de_tes_series"),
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
                            S.t("course_a_pied"),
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
            PrimaryButton(text = S.t("ajouter_un_objectif"), onClick = { choosing = true })
            if (goals.any { !it.reached }) {
                TextButton(onClick = onBuild, modifier = Modifier.fillMaxWidth()) {
                    Text(S.t("composer_un_programme_pour_mes_objectifs"))
                }
                Spacer(Modifier.height(6.dp))
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(S.t("quel_objectif")) },
            text = {
                Column {
                    MenuAction(S.t("sur_un_exercice"), {
                        choosing = false
                        onAdd()
                    })
                    MenuAction(S.t("palier_vameval"), {
                        choosing = false
                        onVameval()
                    })
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text(S.t("annuler")) } }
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
                    S.t("vameval"),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (goal != null) {
                    Text(
                        if (goal.reached) S.t("atteint") else "${Math.round(goal.progress * 100)} %",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                }
            }

            if (goal == null) {
                Text(
                    S.t("aucun_palier_vise"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            Text(
                S.f("objectif_palier", fmtWeight(goal.targetStage)) +
                    S.f("km_h", fmtWeight(vamevalSpeed(goal.targetStage))),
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
                    S.f("dernier_test_palier", fmtWeight(it.stage)) +
                        S.f("km_h_le", fmtWeight(it.speed), shortDate(it.day))
                } ?: S.t("aucun_test_enregistre_2"),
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
                // Sans série, « 0 % » ne dit rien : le verdict de l'objectif, lui, oriente.
                Text(
                    when {
                        goal.reached -> S.t("atteint")
                        goal.bestSet == null -> outlook?.verdict?.label ?: "—"
                        else -> "${Math.round(goal.progress * 100)} %"
                    },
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
                S.f("objectif_4", goal.targetLabel),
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

            // La courbe : où l'on en est séance après séance, face à la ligne visée.
            val curve = remember(goal) { Repo.goalCurve(goal) }
            if (curve != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    if (curve.metric == GoalMetric.REPS) S.t("courbe_reps") else S.t("courbe_force"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val format: (Double) -> String =
                    if (curve.metric == GoalMetric.REPS) { v -> Math.round(v).toString() } else { v -> fmtWeight(Math.round(v * 10) / 10.0) }
                LineChart(
                    points = curve.points,
                    formatValue = format,
                    height = 150.dp,
                    target = curve.target,
                    targetLabel = S.f("courbe_objectif", format(curve.target))
                )
            }
        }
    }
}

private fun goalDetail(goal: ExerciseGoal): String {
    goal.achievedBy?.let { return S.f("atteint_le", dayLabel(it), it.label) }
    val best = goal.bestSet ?: return S.t("aucune_serie_enregistree_sur_cet_exercice")
    return S.f("meilleure_serie_le", best.label, dayLabel(best))
}

/**
 * Depuis combien de séances le record tient. Le jour du record n'est répété que
 * s'il a été égalé depuis : sinon la ligne au-dessus le donne déjà.
 */
private fun recordLine(record: GoalRecord): String {
    if (record.sessionsSince == 0) {
        return if (record.equalled) S.t("record_egale_a_ta_derniere_seance")
        else S.t("record_etabli_a_ta_derniere_seance")
    }
    val count = "${record.sessionsSince} " +
        if (record.sessionsSince > 1) S.t("seances") else S.t("seance")
    return if (record.equalled) {
        S.f("depuis_ta_derniere_tentative_le", count, shortDate(record.lastAttemptDay))
    } else {
        S.f("depuis_ce_record", count)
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
    var dateDigits by remember { mutableStateOf(existing?.targetDate?.toDigits() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val targetDate = dateFromDigits(dateDigits)

    val weight = weightText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val reps = repsText.toIntOrNull()?.takeIf { it > 0 }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = name,
            subtitle = if (existing != null) S.t("modifier_l_objectif") else S.t("nouvel_objectif"),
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
                        S.t("ou_tu_en_es"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            heaviest == null -> S.t("aucune_serie_enregistree_sur_cet_exercice_2")
                            longest == null || longest.id == heaviest.id -> S.f("meilleure_serie", heaviest.label)
                            else -> S.f("plus_lourde_plus_longue", heaviest.label, longest.label)
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                label = { Text(S.t("charge_a_atteindre")) },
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
                label = { Text(S.t("repetitions_a_atteindre")) },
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
            DateInput(
                digits = dateDigits,
                onDigits = { dateDigits = it },
                label = S.t("date_cible"),
                placeholder = S.t("jj_mm_aaaa_facultatif"),
                supportingText = {
                    Text(
                        if (targetDate != null) S.t("l_app_jugera_si_c_est")
                        else S.t("sans_date_l_app_estime_combien")
                    )
                },
                isError = dateDigits.length == 8 && targetDate == null,
                imeAction = ImeAction.Done,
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
                    S.f("objectif_kg_les_deux_dans_la", fmtWeight(weight), reps)
                } else {
                    S.t("renseigne_une_charge_un_nombre_de") +
                        S.t("les_deux_ensemble_devront_tenir_dans")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(
                text = S.t("enregistrer_l_objectif"),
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
                    Text(S.t("abandonner_cet_objectif"), color = MaterialTheme.colorScheme.error)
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
            title = { Text(S.t("abandonner_l_objectif_2")) },
            text = { Text(S.f("les_series_enregistrees_ne_bougent_pas", name, existing?.targetLabel)) },
            confirmButton = {
                TextButton(onClick = {
                    Repo.deleteGoal(exerciseId)
                    confirmDelete = false
                    onDone()
                }) {
                    Text(S.t("abandonner"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(S.t("annuler")) }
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
