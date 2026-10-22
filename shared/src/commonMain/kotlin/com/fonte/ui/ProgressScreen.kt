package com.fonte.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fonte.data.PrincipleStatus
import com.fonte.data.Principles
import com.fonte.data.Repo
import com.fonte.data.fmtWeight
import com.fonte.data.today
import com.fonte.data.withDayOfMonth
import com.fonte.i18n.S
import com.fonte.res.Res
import com.fonte.res.ic_bars
import com.fonte.res.ic_book
import com.fonte.res.ic_calendar
import com.fonte.res.ic_chart
import com.fonte.res.ic_program
import com.fonte.res.ic_target
import com.fonte.res.ic_trend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ProgressState(
    val calendarLabel: String? = null,
    val oneRmLabel: String? = null,
    val goalLabel: String? = null,
    val programLabel: String? = null
)

/** L'onglet Progression : ce qui a été fait, et le plan qui guide la suite. */
@Composable
fun ProgressScreen(
    onCalendar: () -> Unit,
    onOneRm: () -> Unit,
    onStats: () -> Unit,
    onReport: () -> Unit,
    onGoals: () -> Unit,
    onPrograms: () -> Unit,
    onPrinciples: () -> Unit
) {
    val state by produceState(initialValue = ProgressState()) {
        value = withContext(Dispatchers.Default) {
            val today = today()
            val month = Repo.trainingDays(today.withDayOfMonth(1).toString(), today.toString()).size
            val latestOneRm = Repo.oneRmSummaries().firstOrNull()
            val goals = Repo.goals()
            val program = Repo.activeProgram()
            ProgressState(
                calendarLabel = listOfNotNull(
                    if (month == 0) null else S.f("ce_mois_ci", month, S.p("seances", month)),
                    Repo.weeksKept().takeIf { it > 0 }?.let { S.p("semaines_tenues", it) }
                ).joinToString(" · ").ifEmpty { null },
                oneRmLabel = latestOneRm?.let { S.f("kg_6", it.exerciseName, fmtWeight(it.latest.weight)) }
                    ?: Repo.estimatedOnlyStrength().firstOrNull()?.let { S.f("estimes", it.exerciseName, it.valueLabel) },
                goalLabel = goalLabel(goals.count { it.reached }, goals.size),
                programLabel = program?.let { "${it.name} · ${it.days.size} ${S.p("jours", it.days.size)}" }
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        TopBar(title = S.t("progression_2").lowercase().replaceFirstChar { it.uppercase() }, subtitle = S.t("ce_qui_a_ete_fait_et"))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            SectionHeading(S.t("suivi_2"))
            ActionTile(
                icon = Res.drawable.ic_calendar,
                tint = Color(0xFFE28FA8),
                title = S.t("carnet_de_suivi"),
                subtitle = state.calendarLabel ?: S.t("volume_et_intensite_jour_par_jour"),
                onClick = onCalendar
            )
            Spacer(Modifier.height(10.dp))
            ActionTile(
                icon = Res.drawable.ic_trend,
                tint = ChartAccent,
                title = S.t("force_maximale"),
                subtitle = state.oneRmLabel ?: S.t("evolution_du_1rm_par_exercice"),
                onClick = onOneRm
            )
            Spacer(Modifier.height(10.dp))
            ActionTile(
                icon = Res.drawable.ic_bars,
                tint = Color(0xFFF2B36B),
                title = S.t("courbes"),
                subtitle = S.t("volume_par_semaine_et_par_muscle"),
                onClick = onStats
            )
            Spacer(Modifier.height(10.dp))
            ActionTile(
                icon = Res.drawable.ic_chart,
                tint = MaterialTheme.colorScheme.tertiary,
                title = S.t("rapport"),
                subtitle = S.t("resume_d_une_periode_a_partager"),
                onClick = onReport
            )

            Spacer(Modifier.height(22.dp))
            SectionHeading(S.t("plan"))
            ActionTile(
                icon = Res.drawable.ic_program,
                tint = Color(0xFF5FC9C3),
                title = S.t("programmes"),
                subtitle = state.programLabel ?: S.t("planifier_ses_seances"),
                onClick = onPrograms
            )
            Spacer(Modifier.height(10.dp))
            ActionTile(
                icon = Res.drawable.ic_target,
                tint = Color(0xFF9B8CFF),
                title = S.t("objectifs"),
                subtitle = state.goalLabel ?: S.t("fixer_un_cap_par_exercice"),
                onClick = onGoals
            )

            Spacer(Modifier.height(22.dp))
            SectionHeading(S.t("comprendre"))
            ActionTile(
                icon = Res.drawable.ic_book,
                tint = Color(0xFF6FA8F2),
                title = S.t("principes_titre"),
                subtitle = S.f(
                    "principes_tuile",
                    Principles.ALL.size,
                    Principles.ALL.count { it.status == PrincipleStatus.APPLIQUE }
                ),
                onClick = onPrinciples
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** « 2 en cours · 1 atteint » — ce qui reste à faire avant ce qui est fait. */
fun goalLabel(reached: Int, total: Int): String? {
    if (total == 0) return null
    val pending = total - reached
    val parts = buildList {
        if (pending > 0) add(S.f("en_cours_2", pending))
        if (reached > 0) add("$reached ${S.p("atteints", reached)}")
    }
    return parts.joinToString(" · ")
}
