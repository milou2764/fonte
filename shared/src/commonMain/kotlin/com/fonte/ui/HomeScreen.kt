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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fonte.data.DayTotals
import com.fonte.data.Profile
import com.fonte.data.Repo
import com.fonte.data.Taper
import com.fonte.data.WeightEntry
import com.fonte.data.fmt0
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight
import com.fonte.data.formatFr
import com.fonte.data.today
import com.fonte.i18n.S
import com.fonte.data.Creatine
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.fonte.res.Res
import com.fonte.res.ic_program
import com.fonte.res.ic_target
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class HomeState(
    val totals: DayTotals = DayTotals(0, 0.0, 0, 0.0),
    val profile: Profile = Profile(),
    val weight: WeightEntry? = null,
    /** Le programme actif, ou null. */
    val programName: String? = null,
    /** Le jour de programme à faire (ou en cours), son titre et sa durée. */
    val dayTitle: String? = null,
    val dayDetail: String? = null,
    /** « Cycle 3 · volume » pour un programme périodisé. */
    val cycleLabel: String? = null,
    /** « Affûtage : Tractions, … dans 4 jours » quand une tentative approche. */
    val taperLabel: String? = null,
    /** Séries faites sur le jour de programme, et séries prévues. */
    val dayDone: Int = 0,
    val daySets: Int = 0,
    /** « 2 en cours · 1 atteint », ou null tant qu'aucun objectif n'est fixé. */
    val goalLabel: String? = null,
    /** Bilan nutrition qui conseille un ajustement, ou null. */
    val checkinHint: String? = null,
    /** « 2 étapes sur 5 · prochaine : Ton programme », ou null quand c'est fini ou masqué. */
    val startLabel: String? = null,
    /** « 76 kg vers le 23 octobre 2026 (−3,1 kg) », si un poids est visé. */
    val arrivalLabel: String? = null,
    /** Faux tant que les données ne sont pas lues : on n'affiche pas de cartes vides trompeuses. */
    val loaded: Boolean = false
)

/**
 * L'onglet Aujourd'hui : la séance à faire, ce qui a été mangé, la pesée. Trois
 * cartes, chacune avec son action, et en dessous ce qui guide la séance.
 */
@Composable
fun HomeScreen(
    onSession: () -> Unit,
    onNutrition: () -> Unit,
    onWeigh: () -> Unit,
    onGoals: () -> Unit,
    onPrograms: () -> Unit,
    onNeeds: () -> Unit,
    onStart: () -> Unit
) {
    val today = today()
    val state by produceState(initialValue = HomeState()) {
        value = withContext(Dispatchers.Default) {
            val goals = Repo.goals()
            val program = Repo.activeProgram()
            val sessionId = Repo.sessionFor(today.toString())
            val sets = sessionId?.let { Repo.sessionSets(it) }.orEmpty()
            val phase = program?.let { Repo.phaseFor(it) }
            // Le jour tel que la séance le montre : phase, variantes, remplacements, supersets.
            val day = program?.let { p -> Repo.plannedDay(p, sessionId?.let { Repo.sessionProgramDayId(it) }) }
            HomeState(
                totals = Repo.dayTotals(today.toString()),
                profile = Repo.profile(),
                weight = Repo.latestWeight(),
                programName = program?.name,
                dayTitle = day?.title,
                taperLabel = Repo.comeback()?.let { S.f("reprise_titre", it.index, it.total, it.percent) }
                    ?: program?.let { Repo.restedPick(it) }?.takeIf { it.day.id == day?.id }?.let { S.f("repos_titre", it.gapDays) }
                    ?: Repo.taperAttempt()?.let { taperTitle(it, Taper.daysLeft(today, it.day)) },
                dayDetail = day?.let { d ->
                    listOf(d.durationLabel, "${d.items.size} ${S.p("exercices", d.items.size)}").joinToString(" · ")
                },
                // Où l'on en est dans le programme périodisé : « Cycle 3 · volume ».
                cycleLabel = program?.takeIf { it.periodized }?.let { S.f("cycle", Repo.cycleIndex(it) + 1, phase!!.label) },
                dayDone = day?.items?.sumOf { minOf(it.doneIn(sets), it.effectiveSets) } ?: 0,
                daySets = day?.setCount ?: 0,
                goalLabel = goalLabel(goals.count { it.reached }, goals.size),
                checkinHint = Repo.checkin()?.takeIf { it.adjust }?.let {
                    S.f("bilan_nutrition_kcal_j_conseilles", if (it.suggestedDelta > 0) "+" else "", it.suggestedDelta)
                },
                startLabel = Repo.onboarding().takeIf { !it.complete && !Repo.profile().onboardingDismissed }
                    ?.let { S.f("prochaine", it.label, it.next?.step?.title?.lowercase()) },
                arrivalLabel = Repo.goalWeightArrival()?.label,
                loaded = true
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Text(S.t("fonte"), style = MaterialTheme.typography.displaySmall)
        Text(
            today.formatFr("EEEE d MMMM").replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))
        // Pendant la lecture (une fraction de seconde), rien plutôt que « séance libre » et
        // « aucune pesée » qui laissent croire les données perdues.
        if (!state.loaded) return@Column
        state.startLabel?.let { label ->
            ActionTile(
                icon = Res.drawable.ic_target,
                tint = MaterialTheme.colorScheme.primary,
                title = S.t("bien_demarrer"),
                subtitle = label,
                onClick = onStart
            )
            Spacer(Modifier.height(12.dp))
        }

        SessionCard(state, onSession = onSession, onPrograms = onPrograms)
        Spacer(Modifier.height(12.dp))
        NutritionCard(state, onAdd = onNutrition, onHint = onNeeds)
        Spacer(Modifier.height(12.dp))
        WeightCard(state, onWeigh = onWeigh)
        if (state.profile.creatine) {
            Spacer(Modifier.height(12.dp))
            CreatineCard()
        }

        Spacer(Modifier.height(22.dp))
        SectionHeading(S.t("plan"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallTile(
                icon = Res.drawable.ic_program, tint = Color(0xFF5FC9C3),
                title = S.t("programmes"),
                subtitle = state.programName ?: S.t("planifier_ses_seances"),
                onClick = onPrograms, modifier = Modifier.weight(1f)
            )
            SmallTile(
                icon = Res.drawable.ic_target, tint = Color(0xFF9B8CFF),
                title = S.t("objectifs"),
                subtitle = state.goalLabel ?: S.t("fixer_un_cap_par_exercice"),
                onClick = onGoals, modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** La séance à faire : le jour du programme, l'avancement, et un bouton. */
@Composable
private fun SessionCard(state: HomeState, onSession: () -> Unit, onPrograms: () -> Unit) {
    val started = state.totals.setCount > 0
    val complete = state.daySets > 0 && state.dayDone >= state.daySets
    Card {
        Text(
            S.t("seance_du_jour"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        if (state.taperLabel != null) {
            Text(state.taperLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.height(4.dp))
        }
        if (state.dayTitle != null) {
            Text(state.dayTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull(state.programName, state.cycleLabel).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.dayDetail?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (started && state.daySets > 0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (state.dayDone.toFloat() / state.daySets).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    S.f("sur", state.dayDone, S.p("series", state.dayDone), state.daySets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                if (started) S.f("reprendre_series", state.totals.setCount, S.p("series", state.totals.setCount))
                else S.t("seance_libre"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                S.t("aucun_programme_actif_la_seance"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onSession,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text(
                    when {
                        complete -> S.t("revoir_la_seance")
                        started -> S.t("reprendre_2")
                        else -> S.t("demarrer")
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (state.dayTitle == null) {
                Spacer(Modifier.width(10.dp))
                OutlinedButton(onClick = onPrograms, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(48.dp)) {
                    Text(S.t("programmes"))
                }
            }
        }
    }
}

/** Calories et protéines du jour face aux objectifs, et le bouton pour ajouter. */
@Composable
private fun NutritionCard(state: HomeState, onAdd: () -> Unit, onHint: () -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                S.t("onglet_nutrition"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Stat(
                value = fmtInt(state.totals.calories),
                goal = state.profile.calorieGoal?.let { fmtInt(it) },
                unit = "kcal",
                color = MaterialTheme.colorScheme.secondary
            )
            Stat(
                value = fmt0(state.totals.protein),
                goal = state.profile.proteinGoal?.let { fmt0(it) },
                unit = S.t("g_prot_2"),
                color = MaterialTheme.colorScheme.tertiary
            )
            FilledTonalButton(
                onClick = onAdd,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.height(44.dp)
            ) { Text(S.t("ajouter")) }
        }
        if (state.totals.fat > 0 || state.totals.carbs > 0 || state.profile.fatGoal != null || state.profile.carbsGoal != null) {
            MacroLine(
                fat = state.totals.fat, carbs = state.totals.carbs, missing = 0,
                fatGoal = state.profile.fatGoal, carbsGoal = state.profile.carbsGoal,
                centered = false
            )
        }
        state.checkinHint?.let { hint ->
            Spacer(Modifier.height(6.dp))
            Text(
                S.f("voir", hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onHint)
                    .padding(vertical = 4.dp)
            )
        }
    }
}

/** La dernière pesée, la date d'arrivée au poids visé, et le bouton pour se peser. */
@Composable
private fun WeightCard(state: HomeState, onWeigh: () -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    S.t("poids_de_corps_3"),
                    style = MaterialTheme.typography.labelMedium,
                    color = readable(Color(0xFFE9C46A))
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    state.weight?.let { "${fmtWeight(it.weight)} kg" } ?: S.t("aucune_pesee_enregistree"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    state.arrivalLabel?.let { S.f("objectif_3", it) }
                        ?: state.weight?.let { S.f("le_3", shortDate(it.day)) }
                        ?: S.t("suivre_l_evolution_du_poids"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            OutlinedButton(onClick = onWeigh, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(44.dp)) {
                Text(S.t("peser"))
            }
        }
    }
}

/**
 * La créatine du jour : cochée d'un appui, avec les jours d'affilée. Le rappel du soir
 * ne part que si elle manque ; la cocher l'annule.
 */
@Composable
private fun CreatineCard() {
    var taken by remember { mutableStateOf(Repo.creatineTaken()) }
    val streak = remember(taken) { Creatine.streak(Repo.creatineDays(), today()) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    S.t("creatine_titre"),
                    style = MaterialTheme.typography.labelMedium,
                    color = readable(Color(0xFF8ECAE6))
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (taken) S.t("creatine_prise_aujourdhui") else S.t("creatine_pas_encore"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (streak >= 2) S.f("creatine_serie", streak) else S.t("creatine_dose"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            if (taken) OutlinedButton(
                onClick = { Repo.setCreatineTaken(false); taken = false },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.height(44.dp)
            ) { Text("✓ " + S.t("creatine_prise")) }
            else Button(
                onClick = { Repo.setCreatineTaken(true); taken = true },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.height(44.dp)
            ) { Text(S.t("creatine_prise")) }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) { content() }
    }
}

@Composable
private fun Stat(value: String, goal: String?, unit: String, color: Color) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            if (goal != null) {
                Text(
                    " / $goal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            unit,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
