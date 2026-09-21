package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.today
import com.fonte.data.withDayOfMonth
import com.fonte.data.formatFr
import com.fonte.data.fmt0

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fonte.res.Res
import com.fonte.res.ic_bars
import com.fonte.res.ic_calendar
import com.fonte.res.ic_chart
import com.fonte.res.ic_dumbbell
import com.fonte.res.ic_meal
import com.fonte.res.ic_person
import com.fonte.res.ic_program
import com.fonte.res.ic_scale
import com.fonte.res.ic_target
import com.fonte.res.ic_trend
import com.fonte.data.DayTotals
import com.fonte.data.Profile
import com.fonte.data.Repo
import com.fonte.data.WeightEntry
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class HomeState(
    val totals: DayTotals = DayTotals(0, 0.0, 0, 0.0),
    val profile: Profile = Profile(),
    val weight: WeightEntry? = null,
    /** Le point de 1RM le plus récent, tous exercices confondus. */
    val oneRmLabel: String? = null,
    /** « 2 en cours · 1 atteint », ou null tant qu'aucun objectif n'est fixé. */
    val goalLabel: String? = null,
    /** « Force 4 jours · 4 jours », ou null sans programme actif. */
    val programLabel: String? = null,
    /** « 3 séances ce mois-ci ». */
    val calendarLabel: String? = null,
    /** Le jour de programme à faire, mis en avant sur le bouton de séance. */
    val nextDayLabel: String? = null,
    /** Bilan nutrition qui conseille un ajustement, ou null. */
    val checkinHint: String? = null,
    /** « 2 étapes sur 5 · prochaine : Ton programme », ou null quand c'est fini ou masqué. */
    val startLabel: String? = null,
    /** « Objectif 76 kg vers le 23 octobre 2026 (−3,1 kg) », si un poids est visé. */
    val arrivalLabel: String? = null
)

@Composable
fun HomeScreen(
    onAddSession: () -> Unit,
    onAddMeal: () -> Unit,
    onWeigh: () -> Unit,
    onOneRm: () -> Unit,
    onGoals: () -> Unit,
    onPrograms: () -> Unit,
    onCalendar: () -> Unit,
    onReport: () -> Unit,
    onStats: () -> Unit,
    onProfile: () -> Unit,
    onNutrition: () -> Unit,
    onStart: () -> Unit
) {
    val today = today()
    val state by produceState(initialValue = HomeState()) {
        value = withContext(Dispatchers.Default) {
            val latestOneRm = Repo.oneRmSummaries().firstOrNull()
            val goals = Repo.goals()
            val program = Repo.activeProgram()
            val month = Repo.trainingDays(today.withDayOfMonth(1).toString(), today.toString()).size
            val nextDay = program?.let { Repo.suggestedProgramDay(it) }
            HomeState(
                totals = Repo.dayTotals(today.toString()),
                profile = Repo.profile(),
                weight = Repo.latestWeight(),
                oneRmLabel = latestOneRm?.let {
                    S.f("kg_6", it.exerciseName, fmtWeight(it.latest.weight))
                } ?: Repo.estimatedOnlyStrength().firstOrNull()?.let {
                    S.f("estimes", it.exerciseName, it.valueLabel)
                },
                goalLabel = goalLabel(goals.count { it.reached }, goals.size),
                programLabel = program?.let {
                    "${it.name} · ${it.days.size} ${if (it.days.size > 1) "jours" else "jour"}"
                },
                nextDayLabel = nextDay?.let { "${program.name} — ${it.title}" },
                calendarLabel = if (month == 0) null
                else S.f("ce_mois_ci", month, if (month > 1) "séances" else "séance"),
                checkinHint = Repo.checkin()?.takeIf { it.adjust }?.let {
                    S.f("bilan_nutrition_kcal_j_conseilles", if (it.suggestedDelta > 0) "+" else "", it.suggestedDelta)
                },
                startLabel = Repo.onboarding().takeIf { !it.complete && !Repo.profile().onboardingDismissed }
                    ?.let { S.f("prochaine", it.label, it.next?.step?.title?.lowercase()) },
                arrivalLabel = Repo.goalWeightArrival()?.let { S.f("objectif_3", it.label) }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(S.t("fonte"), style = MaterialTheme.typography.displaySmall)
                Text(
                    today.formatFr("EEEE d MMMM")
                        .replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onProfile) {
                Icon(
                    painter = painterResource(Res.drawable.ic_person),
                    contentDescription = S.t("profil"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        state.startLabel?.let { label ->
            BigAction(
                icon = Res.drawable.ic_target,
                tint = MaterialTheme.colorScheme.primary,
                title = S.t("bien_demarrer"),
                subtitle = label,
                onClick = onStart
            )
            Spacer(Modifier.height(12.dp))
        }
        TodayCard(state)
        state.checkinHint?.let { hint ->
            Text(
                S.f("voir", hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onNutrition)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(
            S.t("aujourd_hui"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        BigAction(
            icon = Res.drawable.ic_dumbbell,
            tint = MaterialTheme.colorScheme.primary,
            title = S.t("seance_du_jour"),
            subtitle = if (state.totals.setCount > 0)
                S.f("reprendre", state.totals.setCount) +
                    if (state.totals.setCount > 1) S.t("series_2") else S.t("serie")
            else state.nextDayLabel ?: S.t("demarrer_l_entrainement"),
            onClick = onAddSession
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_meal,
            tint = MaterialTheme.colorScheme.secondary,
            title = S.t("ajouter_un_plat"),
            subtitle = S.t("calories_et_proteines_du_jour"),
            onClick = onAddMeal
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_scale,
            tint = Color(0xFFE9C46A),
            title = S.t("peser"),
            subtitle = state.arrivalLabel
                ?: state.weight?.let { S.f("derniere_pesee_kg", fmtWeight(it.weight)) }
                ?: S.t("suivre_l_evolution_du_poids"),
            onClick = onWeigh
        )
        Spacer(Modifier.height(22.dp))
        Text(
            S.t("progression_2"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_calendar,
            tint = Color(0xFFE28FA8),
            title = S.t("carnet_de_suivi"),
            subtitle = state.calendarLabel ?: S.t("volume_et_intensite_jour_par_jour"),
            onClick = onCalendar
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_program,
            // Teinte propre à la section : le bleu de « tertiary » sert déjà au suivi.
            tint = Color(0xFF5FC9C3),
            title = S.t("programmes"),
            subtitle = state.programLabel ?: S.t("planifier_ses_seances"),
            onClick = onPrograms
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_target,
            // Teinte propre à la section : le vert de « secondary » sert déjà aux plats.
            tint = Color(0xFF9B8CFF),
            title = S.t("objectifs"),
            subtitle = state.goalLabel ?: S.t("fixer_un_cap_par_exercice"),
            onClick = onGoals
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_trend,
            tint = ChartAccent,
            title = S.t("force_maximale"),
            subtitle = state.oneRmLabel ?: S.t("evolution_du_1rm_par_exercice"),
            onClick = onOneRm
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_bars,
            tint = Color(0xFFF2B36B),
            title = S.t("progression"),
            subtitle = S.t("volume_par_semaine_et_par_muscle"),
            onClick = onStats
        )
        Spacer(Modifier.height(10.dp))
        BigAction(
            icon = Res.drawable.ic_chart,
            tint = MaterialTheme.colorScheme.tertiary,
            title = S.t("visualiser_le_suivi"),
            subtitle = S.t("resume_d_une_periode_a_partager"),
            onClick = onReport
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** « 2 en cours · 1 atteint » — ce qui reste à faire avant ce qui est fait. */
private fun goalLabel(reached: Int, total: Int): String? {
    if (total == 0) return null
    val pending = total - reached
    val parts = buildList {
        if (pending > 0) add(S.f("en_cours_2", pending))
        if (reached > 0) add("$reached ${if (reached > 1) "atteints" else "atteint"}")
    }
    return parts.joinToString(" · ")
}

@Composable
private fun TodayCard(state: HomeState) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 14.dp, start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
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
            Stat(
                value = state.totals.setCount.toString(),
                goal = null,
                unit = if (state.totals.setCount > 1) S.t("series_2") else S.t("serie"),
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (state.totals.fat > 0 || state.totals.carbs > 0 ||
            state.profile.fatGoal != null || state.profile.carbsGoal != null
        ) {
            MacroLine(
                fat = state.totals.fat, carbs = state.totals.carbs, missing = 0,
                fatGoal = state.profile.fatGoal, carbsGoal = state.profile.carbsGoal
            )
        }
        }
    }
}

@Composable
private fun Stat(value: String, goal: String?, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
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

@Composable
private fun BigAction(
    icon: DrawableResource,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.size(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
