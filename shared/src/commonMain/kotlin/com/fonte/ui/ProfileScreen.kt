package com.fonte.ui

import com.fonte.i18n.S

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
import androidx.compose.ui.Alignment
import com.fonte.ui.theme.Look
import com.fonte.platform.supportsDynamicColors
import com.fonte.data.Appearance
import androidx.compose.material3.Switch
import com.fonte.data.ActivityLevel
import com.fonte.data.Profile
import com.fonte.data.Repo
import com.fonte.platform.Reminders
import com.fonte.data.Reminder
import com.fonte.data.Sex
import com.fonte.data.fmtWeight

private const val DateFmt = "dd/MM/yyyy"

/**
 * Réglages rarement modifiés : on peut se permettre le clavier système ici,
 * l'économie de clics vise la saisie quotidienne.
 * Les valeurs sont enregistrées à chaque frappe, sans bouton « valider ».
 */
@Composable
fun ProfileScreen(onBack: (() -> Unit)?, onWeigh: () -> Unit, onNutrition: () -> Unit, onStart: () -> Unit) {
    var profile by remember { mutableStateOf(Repo.profile()) }
    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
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
        TopBar(title = S.t("profil"), subtitle = S.t("utilise_en_tete_du_rapport_de"), onBack = onBack)
        // Trois onglets plutôt qu'un long formulaire : on ne voit que ce qu'on vient régler.
        androidx.compose.material3.TabRow(selectedTabIndex = section) {
            listOf("profil_moi", "profil_nutrition", "profil_reglages").forEachIndexed { i, key ->
                androidx.compose.material3.Tab(
                    selected = section == i,
                    onClick = { section = i },
                    text = { Text(S.t(key)) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            when (section) {
                // Moi : ce qui sert aux calculs, et le poids de corps.
                0 -> {
                    DateInput(
                        digits = dateDigits,
                        onDigits = { digits ->
                            dateDigits = digits
                            val parsed = dateFromDigits(digits)
                            if (parsed != null || digits.isEmpty()) save(profile.copy(birthDate = parsed))
                        },
                        label = S.t("date_de_naissance"),
                        supportingText = {
                            val parsed = dateFromDigits(dateDigits)
                            when {
                                parsed != null -> profile.age?.let { Text(S.f("ans", it)) }
                                dateDigits.length == 8 -> Text(S.t("cette_date_n_est_pas_valable"))
                                else -> null
                            }
                        },
                        isError = dateDigits.length == 8 && dateFromDigits(dateDigits) == null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column {
                        Text(
                            S.t("sexe"),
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
                            label = { Text(S.t("taille")) },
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
                            label = { Text(S.t("masse_grasse")) },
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
                            S.t("activite_hors_entrainement"),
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
                                S.t("poids_de_corps"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                latestWeight?.let { S.f("kg_pesee_du", fmtWeight(it.weight), shortDate(it.day)) }
                                    ?: S.t("aucune_pesee_enregistree"),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            arrival?.let {
                                Text(
                                    S.f("objectif_si_la_cible_calorique_est", it.label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton(text = S.t("peser"), onClick = onWeigh)
                        }
                    }

                }
                // Nutrition : les besoins et les objectifs du jour.
                1 -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            SectionHeading(
                                S.t("besoins_caloriques"),
                                info = S.t("maintenance_calculee_depuis_ton_profil_et") + S.t("masse_et_vitesse_l_app_remplit")
                            )
                            Text(
                                S.t("besoins_caloriques_court"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton(text = S.t("calculer_mes_besoins"), onClick = onNutrition)
                        }
                    }

                    OutlinedTextField(
                        value = calorieText,
                        onValueChange = {
                            calorieText = it.filter { c -> c.isDigit() }.take(5)
                            save(profile.copy(calorieGoal = calorieText.toIntOrNull()))
                        },
                        label = { Text(S.t("objectif_calories")) },
                        suffix = { Text(S.t("kcal_jour")) },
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
                        label = { Text(S.t("objectif_proteines")) },
                        suffix = { Text(S.t("g_jour")) },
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
                            label = { Text(S.t("objectif_lipides")) },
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
                            label = { Text(S.t("objectif_glucides")) },
                            suffix = { Text("g") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f)
                        )
                    }

                }
                // Réglages : la séance, puis l'apparence.
                else -> {
                    SectionHeading(S.t("profil_seance"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(S.t("pause_media_titre"), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                S.t("pause_media_texte"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = profile.pauseMedia, onCheckedChange = { save(profile.copy(pauseMedia = it)) })
                    }
                    SettingSwitch(
                        title = S.t("ecran_allume_titre"),
                        text = S.t("ecran_allume_texte"),
                        checked = profile.keepScreenOn,
                        onChange = { save(profile.copy(keepScreenOn = it)) }
                    )
                    SettingSwitch(
                        title = S.t("supersets_titre"),
                        text = S.t("supersets_texte"),
                        checked = profile.supersets,
                        onChange = { save(profile.copy(supersets = it)) }
                    )
                    SettingSwitch(
                        title = S.t("creatine_reglage_titre"),
                        text = S.t("creatine_reglage_texte"),
                        checked = profile.creatine,
                        onChange = {
                            save(profile.copy(creatine = it))
                            com.fonte.platform.CreatineReminder.refresh()
                        }
                    )
                    if (profile.creatine) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                save(profile.copy(creatineHour = (profile.creatineHour + 23) % 24))
                                com.fonte.platform.CreatineReminder.refresh()
                            }) { Text("−") }
                            Text(S.f("creatine_heure", profile.creatineHour), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = {
                                save(profile.copy(creatineHour = (profile.creatineHour + 1) % 24))
                                com.fonte.platform.CreatineReminder.refresh()
                            }) { Text("+") }
                        }
                    }

                    ReminderSettings(
                        days = Reminder.parseDays(profile.reminderDays),
                        hour = profile.reminderHour,
                        onChange = { days, hour ->
                            save(profile.copy(reminderDays = Reminder.formatDays(days), reminderHour = hour))
                            Reminders.apply(days, hour)
                        }
                    )

                    // L'apparence se change ici et s'applique tout de suite, écran compris.
                    Column {
                        Text(
                            S.t("apparence"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Appearance.entries.forEach { choice ->
                                FilterChip(
                                    selected = profile.appearance == choice,
                                    onClick = {
                                        save(profile.copy(appearance = choice))
                                        Look.appearance = choice
                                    },
                                    label = { Text(choice.label) }
                                )
                            }
                        }
                        if (supportsDynamicColors) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(S.t("couleurs_du_telephone"), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        S.t("palette_tiree_du_fond_d_ecran"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = profile.dynamicColors,
                                    onCheckedChange = {
                                        save(profile.copy(dynamicColors = it))
                                        Look.dynamicColors = it
                                    }
                                )
                            }
                        }
                    }

                    TextButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                        Text(S.t("parcours_bien_demarrer"))
                    }

                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Le rappel de séance : les jours de la semaine (L à D) et l'heure. Choisir un premier
 * jour demande la permission de notifier, là où l'on comprend à quoi elle sert.
 */
/** Un réglage tout ou rien : son titre, une ligne d'explication, l'interrupteur. */
@Composable
private fun SettingSwitch(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ReminderSettings(days: Set<Int>, hour: Int, onChange: (Set<Int>, Int) -> Unit) {
    val askPermission = com.fonte.platform.rememberNotificationPermissionRequest { }
    Column {
        Text(S.t("rappel_reglage_titre"), style = MaterialTheme.typography.bodyLarge)
        Text(
            S.t("rappel_reglage_texte"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        // Sept cases égales sur une ligne : la semaine se lit d'un coup d'œil.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..7).forEach { d ->
                FilterChip(
                    selected = d in days,
                    onClick = {
                        if (days.isEmpty()) askPermission()
                        onChange(if (d in days) days - d else days + d, hour)
                    },
                    label = { Text(S.t("jour_initiale_$d"), modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (days.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onChange(days, (hour + 23) % 24) }) { Text("−") }
                Text(S.f("rappel_heure", hour), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { onChange(days, (hour + 1) % 24) }) { Text("+") }
            }
        }
    }
}
