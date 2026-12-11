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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.fonte.data.Principle
import com.fonte.data.PrincipleStatus
import com.fonte.data.Principles
import com.fonte.data.Reference
import com.fonte.i18n.S
import com.fonte.platform.openUrl

/** Les principes d'entraînement, par famille, chacun avec ce que Fonte en fait. */
@Composable
fun PrinciplesScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = S.t("principes_titre"), subtitle = S.t("principes_sous_titre"), onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Principles.ALL.groupBy { it.group }.forEach { (group, principles) ->
                Spacer(Modifier.height(10.dp))
                SectionHeading(group.label)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    principles.forEach { PrincipleRow(it, onClick = { onOpen(it.id) }) }
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PrincipleRow(principle: Principle, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    principle.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusChip(principle.status)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                principle.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Vert : appliqué ; ambre : en partie ; gris : pas encore. */
@Composable
private fun StatusChip(status: PrincipleStatus) {
    // Teintes vives sur fond sombre, plus soutenues sur fond clair pour rester lisibles.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val color = when (status) {
        PrincipleStatus.APPLIQUE -> if (dark) Color(0xFF5FC98A) else Color(0xFF1E7A45)
        PrincipleStatus.PARTIEL -> if (dark) Color(0xFFF2B36B) else Color(0xFF9A5A10)
        PrincipleStatus.A_VENIR -> MaterialTheme.colorScheme.outline
    }
    Surface(color = color.copy(alpha = 0.16f), contentColor = color, shape = RoundedCornerShape(50)) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/** La fiche d'un principe : ce qu'il dit, ce que Fonte en fait, d'où ça vient. */
@Composable
fun PrincipleScreen(id: String, onBack: () -> Unit) {
    val principle = Principles.byId(id) ?: return
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = principle.title, subtitle = principle.group.label.lowercase().replaceFirstChar { it.uppercase() }, onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(principle.summary, style = MaterialTheme.typography.titleMedium)
            Text(principle.body, style = MaterialTheme.typography.bodyLarge)

            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            S.t("princ_dans_fonte"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(principle.status)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(principle.inFonte, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(4.dp))
            SectionHeading(S.t("princ_references"), modifier = Modifier.padding(top = 0.dp))
            principle.references.forEach { ReferenceRow(it) }
            Text(
                S.t("princ_references_note"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReferenceRow(ref: Reference) {
    val url = ref.url
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (url != null) Modifier.clickable { openUrl(url) } else Modifier)
            .padding(vertical = 6.dp)
    ) {
        Text(
            "${ref.authors} (${ref.year})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            ref.title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (url != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (url != null) TextDecoration.Underline else null
        )
        Text(
            if (url != null) ref.source else "${ref.source} · ${S.t("princ_sans_lien")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
