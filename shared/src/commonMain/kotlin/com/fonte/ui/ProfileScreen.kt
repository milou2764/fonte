package com.fonte.ui

import com.fonte.data.formatFr
import com.fonte.data.parseFrDate

import kotlinx.datetime.LocalDate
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.fonte.data.ActivityLevel
import com.fonte.data.Profile
import com.fonte.data.Repo
import com.fonte.data.Sex
import com.fonte.data.fmtWeight

private const val DateFmt = "dd/MM/yyyy"

/**
 * Réglages rarement modifiés : on peut se permettre le clavier système ici,
 * l'économie de clics vise la saisie quotidienne.
 * Les valeurs sont enregistrées à chaque frappe, sans bouton « valider ».
 */
@Composable
fun ProfileScreen(onBack: () -> Unit, onWeigh: () -> Unit, onNutrition: () -> Unit, onStart: () -> Unit) {
    var profile by remember { mutableStateOf(Repo.profile()) }
    var dateDigits by remember { mutableStateOf(profile.birthDate?.toDigits() ?: "") }
    var calorieText by remember { mutableStateOf(profile.calorieGoal?.toString() ?: "") }
    var proteinText by remember { mutableStateOf(profile.proteinGoal?.let { fmtWeight(it) } ?: "") }
    var fatText by remember { mutableStateOf(profile.fatGoal?.let { fmtWeight(it) } ?: "") }
    var carbsText by remember { mutableStateOf(profile.carbsGoal?.let { fmtWeight(it) } ?: "") }
    var heightText by remember { mutableStateOf(profile.heightCm?.let { fmtWeight(it) } ?: "") }
    var bodyFatText by remember { mutableStateOf(profile.bodyFat?.let { fmtWeight(it) } ?: "") }
    val latestWeight = remember { Repo.latestWeight() }
    val arrival = remember { Repo.goalWeightArrival() }

    fun save(updated: Profile) {
        profile = updated
        Repo.saveProfile(updated)
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = "Profil", subtitle = "Utilisé en tête du rapport de suivi", onBack = onBack)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            DateInput(
                digits = dateDigits,
                onDigits = { digits ->
                    dateDigits = digits
                    val parsed = dateFromDigits(digits)
                    if (parsed != null || digits.isEmpty()) save(profile.copy(birthDate = parsed))
                },
                label = "Date de naissance",
                supportingText = {
                    val parsed = dateFromDigits(dateDigits)
                    when {
                        parsed != null -> profile.age?.let { Text("$it ans") }
                        dateDigits.length == 8 -> Text("Cette date n'est pas valable.")
                        else -> null
                    }
                },
                isError = dateDigits.length == 8 && dateFromDigits(dateDigits) == null,
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Text(
                    "SEXE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Sex.entries.forEach { sex ->
                        FilterChip(
                            selected = profile.sex == sex,
                            onClick = { save(profile.copy(sex = if (profile.sex == sex) null else sex)) },
                            label = { Text(sex.label) }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = heightText,
                    onValueChange = {
                        heightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                        save(profile.copy(heightCm = heightText.replace(',', '.').toDoubleOrNull()))
                    },
                    label = { Text("Taille") },
                    suffix = { Text("cm") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bodyFatText,
                    onValueChange = {
                        bodyFatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(4)
                        save(profile.copy(bodyFat = bodyFatText.replace(',', '.').toDoubleOrNull()))
                    },
                    label = { Text("Masse grasse") },
                    suffix = { Text("%") },
                    placeholder = { Text("facultatif") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f)
                )
            }

            Column {
                Text(
                    "ACTIVITÉ HORS ENTRAÎNEMENT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = profile.activity == level,
                            onClick = { save(profile.copy(activity = if (profile.activity == level) null else level)) },
                            label = { Text(level.label) }
                        )
                    }
                }
                profile.activity?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        it.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "BESOINS CALORIQUES",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Maintenance calculée depuis ton profil et tes séances, puis objectif de " +
                            "masse et vitesse : l'app remplit les objectifs ci-dessous.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(text = "Calculer mes besoins", onClick = onNutrition)
                }
            }

            OutlinedTextField(
                value = calorieText,
                onValueChange = {
                    calorieText = it.filter { c -> c.isDigit() }.take(5)
                    save(profile.copy(calorieGoal = calorieText.toIntOrNull()))
                },
                label = { Text("Objectif calories") },
                suffix = { Text("kcal / jour") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = proteinText,
                onValueChange = {
                    proteinText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                    save(profile.copy(proteinGoal = proteinText.replace(',', '.').toDoubleOrNull()))
                },
                label = { Text("Objectif protéines") },
                suffix = { Text("g / jour") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fatText,
                    onValueChange = {
                        fatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                        save(profile.copy(fatGoal = fatText.replace(',', '.').toDoubleOrNull()))
                    },
                    label = { Text("Objectif lipides") },
                    suffix = { Text("g") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = carbsText,
                    onValueChange = {
                        carbsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                        save(profile.copy(carbsGoal = carbsText.replace(',', '.').toDoubleOrNull()))
                    },
                    label = { Text("Objectif glucides") },
                    suffix = { Text("g") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "POIDS DE CORPS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        latestWeight?.let { "${fmtWeight(it.weight)} kg — pesée du ${shortDate(it.day)}" }
                            ?: "Aucune pesée enregistrée",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    arrival?.let {
                        Text(
                            "Objectif ${it.label}, si la cible calorique est tenue chaque jour.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(text = "Peser", onClick = onWeigh)
                }
            }

            TextButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                Text("Parcours « Bien démarrer »")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
