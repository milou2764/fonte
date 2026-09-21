package com.fonte.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fonte.data.RemedyProposal
import com.fonte.data.Lifts
import com.fonte.data.Remedy
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import com.fonte.data.WarmupPhase
import com.fonte.data.Warmup
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.material3.Checkbox
import com.fonte.data.AttemptOutcome
import com.fonte.data.FailureType
import com.fonte.data.PrAttempt
import com.fonte.data.Repo
import com.fonte.data.fmtWeight
import com.fonte.data.formatFr
import com.fonte.data.label
import com.fonte.i18n.S
import com.fonte.platform.toast
import kotlinx.datetime.LocalDate

private enum class Step { TARGET, WARMUP, ATTEMPT, RESULT, FAILURE }

/**
 * Battre un record, en quatre temps : le record visé, l'essai, le résultat, puis la
 * cause de l'arrêt dans une liste fermée. La tentative va au carnet du jour et la
 * série faite compte dans la séance.
 */
@Composable
fun PrAttemptScreen(
    exerciseId: Long,
    onBack: () -> Unit,
    onDone: () -> Unit,
    /** Record choisi dans la liste d'entrée : l'étape de saisie est passée. */
    presetReps: Int? = null,
    presetWeight: Double? = null
) {
    val preset = presetReps != null && presetWeight != null
    val exerciseName = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val best = remember(exerciseId) { Repo.bestSetForOneRm(exerciseId) }
    val last = remember(exerciseId) { Repo.lastPrAttempt(exerciseId) }
    val bodyweight = remember(exerciseId) { Repo.isBodyweight(exerciseId) }
    val exerciseKey = remember(exerciseId) { Repo.catalogueKey(exerciseId) }
    val family = remember(exerciseId) {
        val exercise = Repo.exercisesByUsage().firstOrNull { it.id == exerciseId }
        Warmup.familyOf(exercise?.key, exercise?.muscle)
    }
    var warmupDone by remember { mutableStateOf(setOf<String>()) }

    var step by remember { mutableStateOf(if (preset) Step.WARMUP else Step.TARGET) }
    // Pré-rempli avec le record choisi, sinon la dernière tentative, sinon la meilleure série connue.
    var targetWeight by remember { mutableStateOf(numText(presetWeight ?: last?.let { maxOf(it.targetWeight, it.resultWeight) } ?: best?.weight ?: 0.0)) }
    var targetReps by remember { mutableStateOf((presetReps ?: last?.let { maxOf(it.targetReps, it.resultReps) } ?: best?.reps ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var resultWeight by remember { mutableStateOf(if (preset) numText(presetWeight!!) else "") }
    var resultReps by remember { mutableStateOf(if (preset) presetReps.toString() else "") }
    var failure by remember { mutableStateOf<FailureType?>(null) }
    var note by remember { mutableStateOf("") }
    // Après l'enregistrement : la proposition d'adapter le programme actif, s'il y en a une.
    var proposal by remember { mutableStateOf<RemedyProposal?>(null) }
    var painNotice by remember { mutableStateOf(false) }

    val tWeight = targetWeight.replace(',', '.').toDoubleOrNull()
    val tReps = targetReps.toIntOrNull()
    val rWeight = resultWeight.replace(',', '.').toDoubleOrNull()
    val rReps = resultReps.toIntOrNull()
    val targetOk = tWeight != null && tWeight >= 0 && tReps != null && tReps > 0
    val resultOk = rWeight != null && rWeight >= 0 && rReps != null && rReps >= 0
    val outcome = if (targetOk && resultOk) PrAttempt.outcomeOf(tReps!!, tWeight!!, rReps!!, rWeight!!) else null

    fun back() {
        when (step) {
            Step.TARGET -> onBack()
            Step.WARMUP -> if (preset) onBack() else step = Step.TARGET
            Step.ATTEMPT -> step = Step.WARMUP
            Step.RESULT -> step = Step.ATTEMPT
            Step.FAILURE -> step = Step.RESULT
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("battre_un_record"),
            subtitle = exerciseName + if (targetOk) " · " + S.f("a_battre", PrAttempt.setLabel(tWeight!!, tReps!!)) else "",
            onBack = ::back
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StepDots(step.ordinal, Step.entries.size)

            when (step) {
                Step.TARGET -> {
                    SectionHeading(S.t("record_a_battre"), info = S.t("record_vise_hint"))
                    best?.let {
                        Text(
                            S.f("meilleure_serie_connue", it.label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    last?.let {
                        Text(
                            S.f("derniere_tentative", it.resultLabel, it.outcome.label.lowercase()) +
                                " · " + LocalDate.parse(it.day).formatFr("d MMM"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SetFields(
                        weight = targetWeight, onWeight = { targetWeight = it },
                        reps = targetReps, onReps = { targetReps = it },
                        bodyweight = bodyweight
                    )
                }

                Step.WARMUP -> {
                    val phases = remember(family, tReps, tWeight) { Warmup.plan(family, bodyweight, tReps ?: 0, tWeight ?: 0.0, exerciseKey) }
                    SectionHeading(
                        S.t("echauffement"),
                        info = S.t("a_eviter") + "\n\n" + Warmup.avoid()
                    )
                    Text(
                        S.f("env_min_coche_au_fur", Warmup.totalMinutes(phases)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    phases.forEachIndexed { index, phase ->
                        WarmupCard(
                            phase = phase,
                            done = warmupDone,
                            keyPrefix = "$index-",
                            onToggle = { key -> warmupDone = if (key in warmupDone) warmupDone - key else warmupDone + key }
                        )
                    }
                }

                Step.ATTEMPT -> {
                    SectionHeading(S.t("l_essai"))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(
                                S.f("a_battre", PrAttempt.setLabel(tWeight ?: 0.0, tReps ?: 0)),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(S.t("fais_ta_serie"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    // Les critères d'une rep valable, propres au mouvement : c'est eux qui
                    // décident où la série s'arrête, pas la fatigue.
                    SectionHeading(S.t("criteres_d_une_rep_valable"))
                    Lifts.criteria(exerciseKey).forEach { criterion ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text("✓", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(end = 10.dp))
                            Text(criterion, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                Step.RESULT -> {
                    SectionHeading(S.t("resultat"))
                    Text(
                        S.f("a_battre", PrAttempt.setLabel(tWeight ?: 0.0, tReps ?: 0)) + " · " + S.t("ce_que_tu_as_fait"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SetFields(
                        weight = resultWeight, onWeight = { resultWeight = it },
                        reps = resultReps, onReps = { resultReps = it },
                        bodyweight = bodyweight
                    )
                    outcome?.let { OutcomeBanner(it) }
                }

                Step.FAILURE -> {
                    outcome?.let { OutcomeBanner(it) }
                    SectionHeading(S.t("qu_est_ce_qui_a_arrete"))
                    Text(
                        S.t("choisis_la_cause_principale"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FailureType.entries.forEach { type ->
                        FailureRow(type, detail = Lifts.failureDetail(type, exerciseKey), selected = failure == type, onClick = { failure = type })
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(S.t("note_facultative")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            when (step) {
                Step.TARGET -> PrimaryButton(
                    text = S.t("c_est_parti"), enabled = targetOk,
                    onClick = {
                        // Le résultat part du record visé : on n'a qu'à corriger.
                        if (resultWeight.isEmpty()) resultWeight = targetWeight
                        if (resultReps.isEmpty()) resultReps = targetReps
                        step = Step.WARMUP
                    }
                )
                Step.WARMUP -> PrimaryButton(text = S.t("je_suis_echauffe"), onClick = { step = Step.ATTEMPT })
                Step.ATTEMPT -> PrimaryButton(text = S.t("j_ai_fini"), onClick = { step = Step.RESULT })
                Step.RESULT -> PrimaryButton(text = S.t("valider"), enabled = resultOk, onClick = { step = Step.FAILURE })
                Step.FAILURE -> PrimaryButton(
                    text = S.t("enregistrer_la_tentative"), enabled = failure != null,
                    onClick = {
                        Repo.addPrAttempt(exerciseId, tReps!!, tWeight!!, rReps!!, rWeight!!, failure, note)
                        toast(S.t("tentative_enregistree"))
                        val missed = outcome != AttemptOutcome.BATTU
                        when {
                            missed && failure == FailureType.DOULEUR && Repo.activeProgram() != null -> painNotice = true
                            missed -> {
                                val p = Repo.remedyProposal(exerciseId, failure, tReps, tWeight)
                                if (p != null) proposal = p else onDone()
                            }
                            else -> onDone()
                        }
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    proposal?.let { p ->
        RemedyDialog(
            proposal = p,
            onApply = {
                Repo.applyRemedy(p)
                toast(S.t("programme_adapte"))
                proposal = null
                onDone()
            },
            onSkip = {
                proposal = null
                onDone()
            }
        )
    }

    if (painNotice) {
        AlertDialog(
            onDismissRequest = { painNotice = false; onDone() },
            title = { Text(S.t("echec_douleur")) },
            text = { Text(S.t("remede_douleur")) },
            confirmButton = { TextButton(onClick = { painNotice = false; onDone() }) { Text(S.t("compris")) } }
        )
    }
}

/** Une phase de l'échauffement : titre, durée, et ses étapes à cocher. */
@Composable
private fun WarmupCard(phase: WarmupPhase, done: Set<String>, keyPrefix: String, onToggle: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 8.dp)) {
            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(phase.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "~${phase.minutes} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            phase.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp, top = 2.dp, bottom = 4.dp)
                )
            }
            phase.steps.forEachIndexed { i, text ->
                val key = "$keyPrefix$i"
                val checked = key in done
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggle(key) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = { onToggle(key) })
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * La proposition d'adapter le programme actif après une tentative manquée : chaque
 * ligne dit quel jour, ce qui est remplacé, par quoi. Appliquer ou passer.
 */
@Composable
private fun RemedyDialog(proposal: RemedyProposal, onApply: () -> Unit, onSkip: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(S.t("adapter_le_programme")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    S.f("remede_intro", proposal.targetName, proposal.failure.label.lowercase(), Repo.activeProgram()?.name ?: "", Remedy.CYCLES),
                    style = MaterialTheme.typography.bodyMedium
                )
                proposal.changes.forEach { change ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                change.day.title + " · " + (if (change.replaced != null) S.t("remplace") else S.t("ajoute")),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            change.replaced?.let {
                                Text(
                                    it.exerciseName + " · " + it.volumeLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textDecoration = TextDecoration.LineThrough
                                )
                            }
                            Text(Remedy.lineLabel(change), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Text(
                    proposal.why,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onApply) { Text(S.t("appliquer")) } },
        dismissButton = { TextButton(onClick = onSkip) { Text(S.t("pas_maintenant")) } }
    )
}

private fun numText(v: Double): String = if (v == 0.0) "0" else fmtWeight(v).replace(',', '.')

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        repeat(total) { i ->
            Surface(
                color = if (i <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.weight(1f).height(5.dp)
            ) {}
        }
    }
}

@Composable
private fun SetFields(weight: String, onWeight: (String) -> Unit, reps: String, onReps: (String) -> Unit, bodyweight: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = weight,
            onValueChange = { onWeight(it.filter { c -> c.isDigit() || c == '.' || c == ',' }) },
            label = { Text(S.t("charge_kg")) },
            supportingText = if (bodyweight) ({ Text(S.t("lest_0_poids_du_corps")) }) else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = reps,
            onValueChange = { onReps(it.filter { c -> c.isDigit() }) },
            label = { Text(S.t("repetitions_2")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun OutcomeBanner(outcome: AttemptOutcome) {
    val color = when (outcome) {
        AttemptOutcome.BATTU -> MaterialTheme.colorScheme.secondary
        AttemptOutcome.EGALE -> MaterialTheme.colorScheme.tertiary
        AttemptOutcome.MANQUE -> MaterialTheme.colorScheme.primary
    }
    Text(outcome.label, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun FailureRow(type: FailureType, detail: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onClick)
            Column {
                Text(type.label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
