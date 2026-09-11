package com.fonte.ui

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.fonte.data.OnboardingStep
import com.fonte.data.Repo
import com.fonte.data.StepState

/**
 * « Bien démarrer » : la check-list du parcours. Chaque étape ouvre l'écran qui
 * existe déjà ; l'état se relit dans les données à chaque retour, donc on peut
 * partir, revenir, et sauter des étapes sans rien casser.
 */
@Composable
fun StartScreen(
    onBack: () -> Unit,
    onProfile: () -> Unit,
    onWeigh: () -> Unit,
    onGoals: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onNutrition: () -> Unit
) {
    var state by remember { mutableStateOf(Repo.onboarding()) }
    var proposing by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(Repo.profile().onboardingDismissed) }

    fun open(step: OnboardingStep) {
        when (step) {
            OnboardingStep.PROFIL -> {
                val profile = Repo.profile()
                val profileDone = profile.birthDate != null && profile.sex != null &&
                    profile.heightCm != null && profile.activity != null
                if (profileDone && Repo.latestWeight() == null) onWeigh() else onProfile()
            }
            OnboardingStep.OBJECTIFS -> onGoals()
            OnboardingStep.PROGRAMME -> if (Repo.goals().isEmpty()) onGoals() else proposing = true
            OnboardingStep.BESOINS, OnboardingStep.MASSE -> onNutrition()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Bien démarrer",
            subtitle = if (state.complete) "Tout est en place" else state.label,
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LinearProgressIndicator(
                progress = { state.doneCount.toFloat() / state.steps.size },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Text(
                "Cinq étapes, dans l'ordre que tu veux. Rien n'est bloqué : tu peux loguer " +
                    "des séries dès maintenant et revenir ici plus tard.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))

            state.steps.forEachIndexed { index, step ->
                StepCard(index + 1, step, current = step == state.next, onClick = { open(step.step) })
            }

            Spacer(Modifier.height(4.dp))
            if (state.complete) {
                Text(
                    "Profil, objectifs, programme, calories et objectif de masse sont en place. " +
                        "Le bilan hebdomadaire et les verdicts d'objectifs prennent le relais.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            state.next?.let { next ->
                PrimaryButton(text = next.step.action, onClick = { open(next.step) })
            }
            if (!dismissed && !state.complete) {
                TextButton(
                    onClick = {
                        Repo.dismissOnboarding()
                        dismissed = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Ne plus afficher sur l'accueil") }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (proposing) {
        GoalProgramDialog(
            onDismiss = { proposing = false },
            onCreate = { plan ->
                proposing = false
                val id = Repo.createGoalProgram(plan)
                Repo.setActiveProgram(id)
                state = Repo.onboarding()
                onOpenProgram(id)
            }
        )
    }
}

@Composable
private fun StepCard(number: Int, state: StepState, current: Boolean, onClick: () -> Unit) {
    val accent = when {
        state.done -> MaterialTheme.colorScheme.secondary
        current -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = if (current) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .padding(0.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(color = accent.copy(alpha = 0.18f), shape = CircleShape, modifier = Modifier.size(30.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            if (state.done) "✓" else number.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = accent
                        )
                    }
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(state.step.title, style = MaterialTheme.typography.titleMedium, color = if (state.done) accent else MaterialTheme.colorScheme.onSurface)
                Text(
                    state.step.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.hint?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = if (state.done) accent else MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
