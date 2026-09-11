package com.fonte.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fonte.data.Report
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Choix de la période puis copie du résumé. Les raccourcis couvrent les cas courants
 * en un appui ; les deux champs restent là pour une période précise.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }

    var from by remember { mutableStateOf(today.minusDays(6)) }
    var to by remember { mutableStateOf(today) }

    val report = remember(from, to) { Report.build(from, to) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = "Suivi", subtitle = "Résumé à donner à une IA", onBack = onBack)

        Column(Modifier.padding(horizontal = 20.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PeriodChip("7 jours", from == today.minusDays(6) && to == today) {
                    from = today.minusDays(6); to = today
                }
                PeriodChip("30 jours", from == today.minusDays(29) && to == today) {
                    from = today.minusDays(29); to = today
                }
                PeriodChip("3 mois", from == today.minusDays(89) && to == today) {
                    from = today.minusDays(89); to = today
                }
                PeriodChip("Ce mois", from == today.withDayOfMonth(1) && to == today) {
                    from = today.withDayOfMonth(1); to = today
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField(
                    label = "Début",
                    date = from,
                    modifier = Modifier.weight(1f),
                    onDate = { from = it }
                )
                DateField(
                    label = "Fin",
                    date = to,
                    modifier = Modifier.weight(1f),
                    onDate = { to = it }
                )
            }

            if (from.isAfter(to)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "La date de début est après la date de fin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(14.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                report,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            )
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = "Partager le résumé",
                enabled = !from.isAfter(to),
                onClick = { share(context, report) }
            )
            TextButton(
                onClick = {
                    copyToClipboard(context, report)
                    Toast.makeText(context, "Résumé copié", Toast.LENGTH_SHORT).show()
                },
                enabled = !from.isAfter(to),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copier dans le presse-papier")
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PeriodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    SuggestionChip(label = label, primary = selected, onClick = onClick)
}

@Composable
private fun DateField(
    label: String,
    date: LocalDate,
    modifier: Modifier = Modifier,
    onDate: (LocalDate) -> Unit
) {
    var text by remember(date) { mutableStateOf(date.format(DateFmt)) }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(8)
            text = buildString {
                digits.forEachIndexed { index, c ->
                    if (index == 2 || index == 4) append('/')
                    append(c)
                }
            }
            runCatching { LocalDate.parse(text, DateFmt) }.getOrNull()?.let(onDate)
        },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

/** Feuille de partage du système : vers une IA, une messagerie, une note… au choix. */
private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Suivi Fonte")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Partager le suivi"))
}

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Suivi Fonte", text))
}
