package com.fonte.ui

import com.fonte.i18n.S

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fonte.data.ExerciseGuide
import com.fonte.data.ExerciseGuides
import com.fonte.data.Repo
import com.fonte.platform.openUrl

/**
 * La fiche d'un exercice : silhouette, muscles visés, exécution pas à pas, erreurs
 * courantes. Rédigée pour le catalogue de départ ; un exercice créé par l'usager
 * affiche ce qu'on sait de lui (muscle, matériel) et rien de plus.
 */
@Composable
fun ExerciseGuideScreen(exerciseId: Long, onBack: () -> Unit) {
    val exercise = remember(exerciseId) { Repo.exercisesByUsage().firstOrNull { it.id == exerciseId } }
    val name = exercise?.name ?: remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val guide = remember(exerciseId) { ExerciseGuides.forKey(exercise?.key ?: Repo.catalogueKey(exerciseId)) }
    val bodyColor = MaterialTheme.colorScheme.onSurface
    val gearColor = MaterialTheme.colorScheme.outline

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = name,
            subtitle = listOfNotNull(exercise?.muscle?.label, exercise?.equipment?.label).joinToString(" · ").ifEmpty { S.t("fiche_exercice") },
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (guide == null) {
                Card {
                    Text(
                        S.t("pas_de_fiche_pour_cet_exercice") +
                            S.t("le_muscle_et_le_materiel_se"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                GuideBody(guide, bodyColor, gearColor)
            }
            // La vidéo vaut pour tout exercice, fiche ou pas : une démonstration en
            // mouvement complète le dessin fixe.
            PrimaryButton(text = S.t("voir_le_mouvement_en_video"), onClick = { openUrl(ExerciseGuides.videoSearchUrl(name)) })
            Text(
                S.t("recherche_youtube"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun GuideBody(guide: ExerciseGuide, body: androidx.compose.ui.graphics.Color, gear: androidx.compose.ui.graphics.Color) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(Modifier.padding(8.dp)) {
                    ExerciseFigure(guide.figure, size = 120.dp, body = body, gear = gear)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    S.t("muscles_vises"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(guide.primary.joinToString(", ") { it.label }, style = MaterialTheme.typography.titleMedium)
                if (guide.secondary.isNotEmpty()) {
                    Text(
                        S.t("secondaires") + guide.secondary.joinToString(", ") { it.label.lowercase() },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    Card {
        Text(S.t("execution"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        guide.steps.forEachIndexed { index, step ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp)
                )
                Text(step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
        }
    }

    Card {
        Text(S.t("erreurs_courantes"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        guide.mistakes.forEach { mistake ->
            Text(
                "· $mistake",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}
