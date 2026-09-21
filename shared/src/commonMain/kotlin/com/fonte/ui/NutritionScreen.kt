package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.today
import com.fonte.data.formatFr
import com.fonte.data.Math

import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import com.fonte.data.ActivityLevel
import com.fonte.data.EnergyEstimate
import com.fonte.data.MacroSplit
import com.fonte.data.Macros
import com.fonte.data.MaintenanceMode
import com.fonte.data.MassGoal
import com.fonte.data.Observation
import com.fonte.data.Nutrition
import com.fonte.data.RatePreset
import com.fonte.data.Repo
import com.fonte.platform.toast
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight

private const val ArrivalFmt = "d MMMM yyyy"

/**
 * Maintenance calorique expliquée étape par étape, puis objectif de masse, vitesse
 * et macros. Tout se recalcule à chaque choix ; « Appliquer » écrit les objectifs
 * du profil, que l'usager reste libre de corriger à la main.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NutritionScreen(onBack: () -> Unit, onProfile: () -> Unit, onWeigh: () -> Unit) {
    var profile by remember { mutableStateOf(Repo.profile()) }
    val weight = remember { Repo.latestWeight()?.weight }
    val minutes = remember { Repo.trainingMinutesPerWeek() }
    val pendingGoals = remember { Repo.goals().count { !it.reached } }
    val observation = remember { Repo.observation() }
    var checkin by remember { mutableStateOf(Repo.checkin()) }
    // Observée dès qu'elle est fiable, sauf choix explicite de la formule.
    var mode by remember {
        mutableStateOf(
            profile.maintenanceMode
                ?: if (observation?.reliable == true) MaintenanceMode.OBSERVEE else MaintenanceMode.FORMULE
        )
    }

    var goal by remember { mutableStateOf(profile.massGoal ?: MassGoal.MAINTENIR) }
    var rate by remember { mutableStateOf(profile.ratePct) }
    var customText by remember { mutableStateOf(profile.customDelta?.toString() ?: "") }
    var goalWeightText by remember { mutableStateOf(profile.goalWeight?.let { fmtWeight(it) } ?: "") }
    // Répartition choisie ; sans choix mémorisé, celle que l'objectif recommande.
    var chosenSplit by remember { mutableStateOf(profile.macroSplit) }

    val custom = customText.toIntOrNull()
    val goalWeight = goalWeightText.replace(',', '.').toDoubleOrNull()

    val missing = buildList {
        if (weight == null) add(S.t("une_pesee"))
        if (profile.heightCm == null) add(S.t("la_taille"))
        if (profile.birthDate == null) add(S.t("la_date_de_naissance"))
    }
    val activity = profile.activity ?: ActivityLevel.ASSIS
    val estimate: EnergyEstimate? = if (missing.isNotEmpty()) null else Nutrition.estimate(
        weightKg = weight!!,
        heightCm = profile.heightCm!!,
        age = profile.age ?: 30,
        sex = profile.sex,
        bodyFatPct = profile.bodyFat,
        activity = activity,
        trainingMinutesPerWeek = minutes,
        pctPerWeek = if (goal == MassGoal.MAINTENIR) 0.0 else rate ?: 0.0,
        customDelta = if (goal == MassGoal.MAINTENIR) null else custom,
        goalWeightKg = goalWeight,
        maintenanceOverride = observation?.maintenance
            ?.takeIf { mode == MaintenanceMode.OBSERVEE && observation.reliable }
    )

    val split = chosenSplit ?: MacroSplit.recommendedFor(goal)
    val splitMacros: Macros? = estimate?.let { Nutrition.macrosFor(split, it.target, weight!!, it.deficit) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = S.t("besoins_caloriques_2"), subtitle = S.t("maintenance_objectif_de_masse_macros"), onBack = onBack)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            if (estimate == null) {
                Card(S.t("il_manque")) {
                    Text(
                        S.f("pour_calculer_il_faut", missing.joinToString(", ")),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(10.dp))
                    if (weight == null) PrimaryButton(text = S.t("peser"), onClick = onWeigh)
                    if (profile.heightCm == null || profile.birthDate == null) {
                        TextButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) {
                            Text(S.t("completer_le_profil"))
                        }
                    }
                }
            } else {
                MaintenanceCard(estimate, profile.activity == null, mode)
                ObservationCard(observation, mode, onMode = { mode = it })
                checkin?.let { c ->
                    CheckinCard(
                        checkin = c,
                        onApply = {
                            val deficit = c.newTarget < estimate.maintenance
                            val macros = Nutrition.macrosFor(split, c.newTarget, weight!!, deficit)
                            val updated = profile.copy(
                                calorieGoal = c.newTarget,
                                proteinGoal = macros.protein, fatGoal = macros.fat, carbsGoal = macros.carbs,
                                targetUpdatedAt = today()
                            )
                            Repo.saveProfile(updated)
                            profile = updated
                            checkin = Repo.checkin()
                            toast(S.f("cible_ajustee_kcal", fmtInt(c.newTarget)))
                        }
                    )
                }

                Card(S.t("objectif_de_masse")) {
                    // En colonne, comme les vitesses : trois lignes se lisent mieux que
                    // trois puces serrées dont une passe à la ligne.
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MassGoal.entries.forEach { candidate ->
                            FilterChip(
                                selected = goal == candidate,
                                onClick = {
                                    goal = candidate
                                    // Une vitesse de perte n'a pas de sens pour une prise : on repart.
                                    rate = RatePreset.forGoal(candidate).getOrNull(1)?.pctPerWeek
                                    customText = ""
                                },
                                label = { Text(candidate.label) }
                            )
                        }
                    }
                    if (goal != MassGoal.MAINTENIR) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            S.t("vitesse_en_du_poids_par_semaine"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RatePreset.forGoal(goal).forEach { preset ->
                                val kcal = Math.round(Nutrition.dailyDelta(weight!!, preset.pctPerWeek))
                                FilterChip(
                                    selected = custom == null && rate == preset.pctPerWeek,
                                    onClick = {
                                        rate = preset.pctPerWeek
                                        customText = ""
                                    },
                                    label = { Text(S.f("kcal_2", preset.label, fmtWeight(Math.abs(preset.pctPerWeek)), signed(kcal.toInt()))) }
                                )
                            }
                        }
                        RatePreset.forGoal(goal).firstOrNull { custom == null && it.pctPerWeek == rate }?.note?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = customText,
                                onValueChange = { raw ->
                                    customText = raw.filter { it.isDigit() || it == '-' }.take(5)
                                },
                                label = { Text(S.t("valeur_libre")) },
                                suffix = { Text(S.t("kcal_j")) },
                                placeholder = { Text(if (goal == MassGoal.PERDRE) "-400" else "+300") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = goalWeightText,
                                onValueChange = {
                                    goalWeightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5)
                                },
                                label = { Text(S.t("poids_vise")) },
                                suffix = { Text("kg") },
                                placeholder = { Text("facultatif") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                TargetCard(estimate, goal, pendingGoals, split, splitMacros!!, weight!!, onSplit = { chosenSplit = it })

                Column(Modifier.padding(top = 4.dp)) {
                    PrimaryButton(
                        text = S.t("appliquer_comme_objectifs"),
                        onClick = {
                            val updated = profile.copy(
                                maintenanceMode = mode,
                                massGoal = goal,
                                ratePct = if (goal == MassGoal.MAINTENIR) null else rate,
                                customDelta = if (goal == MassGoal.MAINTENIR) null else custom,
                                goalWeight = goalWeight,
                                calorieGoal = estimate.target,
                                macroSplit = split,
                                proteinGoal = splitMacros!!.protein,
                                fatGoal = splitMacros.fat,
                                carbsGoal = splitMacros.carbs,
                                targetUpdatedAt = if (estimate.target != profile.calorieGoal) today()
                                else profile.targetUpdatedAt
                            )
                            Repo.saveProfile(updated)
                            profile = updated
                            checkin = Repo.checkin()
                            toast(S.f("objectifs_mis_a_jour_kcal", fmtInt(estimate.target)))
                        }
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            S.t("tu_peux_les_corriger_a_la").trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        InfoTip(
                            title = S.t("appliquer_comme_objectifs"),
                            text = S.t("ecrit_les_objectifs_calories_proteines_lipides") + S.t("tu_peux_les_corriger_a_la")
                        )
                    }
                }
            }

            // Les sources et la mise en garde s'ouvrent à la demande : elles ne changent pas d'une visite à l'autre.
            var sourcesOpen by remember { mutableStateOf(false) }
            TextButton(onClick = { sourcesOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(S.t("methodes_et_sources_2")) }
            if (sourcesOpen) {
                AlertDialog(
                    onDismissRequest = { sourcesOpen = false },
                    title = { Text(S.t("methodes_et_sources_2")) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text(
                                S.t("ces_estimations_se_trompent_couramment_de") + S.t("medical_en_particulier_pour_un_deficit"),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(10.dp))
                            Nutrition.SOURCES.forEach { source ->
                                Text(
                                    "· $source",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { sourcesOpen = false }) { Text(S.t("compris")) } }
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MaintenanceCard(e: EnergyEstimate, activityDefaulted: Boolean, mode: MaintenanceMode) {
    Card(
        if (mode == MaintenanceMode.OBSERVEE) S.t("maintenance_observee") else S.t("maintenance_formule"),
        info = S.t("les_minutes_viennent_de_tes_seances") +
            (if (e.trainingMinutesPerWeek == Nutrition.DEFAULT_TRAINING_MINUTES_PER_WEEK) S.t("aucune_3_1_h_par_defaut") else "") +
            S.t("estimation_a_10_les_pesees_diront")
    ) {
        Text(
            S.f("kcal_jour_2", fmtInt(e.maintenance)),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (mode == MaintenanceMode.OBSERVEE) {
            Text(
                S.f("d_apres_tes_plats_et_tes", fmtInt(e.baseKcal + e.trainingKcalPerDay)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        Line(S.f("metabolisme_de_base", e.bmrMethod), S.f("kcal", fmtInt(e.bmr)))
        Line(
            S.f("activite_hors_sport", fmtWeight(e.activity.factor), e.activity.label.lowercase()) +
                if (activityDefaulted) S.t("par_defaut") else "",
            S.f("kcal", fmtInt(e.baseKcal))
        )
        Line(
            S.f("seances_min_sem_a_met", e.trainingMinutesPerWeek, fmtWeight(Nutrition.TRAINING_MET)),
            S.f("kcal_j_2", fmtInt(e.trainingKcalPerDay))
        )
    }
}

/** La maintenance que les données montrent, et le choix formule / observée. */
@Composable
private fun ObservationCard(o: Observation?, mode: MaintenanceMode, onMode: (MaintenanceMode) -> Unit) {
    Card(
        S.f("maintenance_observee_jours", Nutrition.OBSERVATION_DAYS),
        info = S.t("enregistre_tes_plats_et_pese_toi") +
            S.t("l_app_mesurera_ta_vraie_maintenance") +
            S.t("hall_2011_et_remplacera_la_formule")
    ) {
        if (o == null) {
            Text(
                S.t("pas_encore_de_mesure_enregistre"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Card
        }
        Text(
            S.f("kcal_jour_2", fmtInt(o.maintenance)),
            style = MaterialTheme.typography.titleLarge,
            color = if (o.reliable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Line(S.f("apport_moyen_sur_renseignes", o.loggedDays, S.p("jours", o.loggedDays)), S.f("kcal", fmtInt(o.avgIntake)))
        Line(S.f("tendance_sur", o.weighIns, S.p("pesees", o.weighIns)), S.f("kg_sem", signed1(o.trendKgPerWeek)))
        Spacer(Modifier.height(8.dp))
        if (o.reliable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaintenanceMode.entries.forEach { m ->
                    FilterChip(selected = mode == m, onClick = { onMode(m) }, label = { Text(S.f("utiliser", m.label.lowercase())) })
                }
            }
        } else {
            Text(
                S.f("pas_encore_fiable", o.caveat),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Le bilan de la quinzaine : vitesse réelle contre vitesse visée, et la correction. */
@Composable
private fun CheckinCard(checkin: com.fonte.data.Checkin, onApply: () -> Unit) {
    Card(
        if (checkin.days >= 7) S.f("bilan_derniers_jours", checkin.days) else S.t("bilan"),
        info = S.f("au_plus_kcal_par_bilan_pour", Nutrition.MAX_ADJUSTMENT) + S.t("les_macros_sont_recalculees")
    ) {
        Line(S.t("vise"), S.f("kg_sem", signed1(checkin.expectedKgPerWeek)))
        if (checkin.weighIns > 0) {
            Line(S.f("constate_pesees", checkin.weighIns), if (checkin.weighIns >= 3) S.f("kg_sem", signed1(checkin.actualKgPerWeek)) else "—")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            checkin.message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (checkin.adjust) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (checkin.adjust) {
            Spacer(Modifier.height(10.dp))
            PrimaryButton(text = S.f("ajuster_la_cible_a_kcal", fmtInt(checkin.newTarget)), onClick = onApply)
        }
    }
}

@Composable
private fun TargetCard(
    e: EnergyEstimate,
    goal: MassGoal,
    pendingGoals: Int,
    split: MacroSplit,
    macros: Macros,
    weightKg: Double,
    onSplit: (MacroSplit) -> Unit
) {
    Card(S.t("cible")) {
        Text(
            S.f("kcal_jour_2", fmtInt(e.target)),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            when {
                e.delta == 0 -> S.t("a_la_maintenance")
                else -> S.f("kcal_j_kg_par_semaine_attendus", signed(e.delta), signed1(e.expectedKgPerWeek))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        e.weeksToGoal?.let { weeks ->
            Text(
                S.f("poids_vise_atteint_en_vers_le", weeks, S.p("semaines", weeks)) +
                    Nutrition.arrival(weeks).formatFr(ArrivalFmt) + ".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            S.t("repartition_des_macros"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MacroSplit.entries.forEach { candidate ->
                val m = Nutrition.macrosFor(candidate, e.target, weightKg, e.deficit)
                val selected = candidate == split
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .then(
                            if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                            else Modifier
                        )
                        .clickable { onSplit(candidate) }
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        MacroSplitMini(
                            macros = m, label = candidate.label, selected = selected,
                            recommended = candidate.recommendedFor == goal
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            MacroDonut(macros, size = 112.dp, thickness = 18.dp, center = S.f("kcal", fmtInt(macros.calories)))
            Spacer(Modifier.padding(horizontal = 8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroLegendRow(ProteinColor, S.t("proteines"), macros.protein, macros.proteinPct, perKg = macros.protein / weightKg)
                MacroLegendRow(FatColor, S.t("lipides"), macros.fat, macros.fatPct)
                MacroLegendRow(CarbsColor, S.t("glucides"), macros.carbs, macros.carbsPct)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                split.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            InfoTip(title = split.label, text = split.rationale + "\n\n" + S.f("source", split.source))
        }
        if (macros.proteinPct > split.proteinPct || macros.fatPct > split.fatPct) {
            Text(
                S.f("les_planchers_en_g_kg_proteines", fmtWeight(Nutrition.proteinPerKg(e.deficit))) +
                    S.t("ont_pris_le_pas_sur_les"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val warnings = buildList {
            if (e.floored) add(S.t("la_cible_a_ete_remontee_au"))
            if (goal == MassGoal.PERDRE && e.expectedKgPerWeek <= -0.009 * e.weightKg)
                add(S.t("perte_rapide_au_dela_de_1"))
            if (goal == MassGoal.PERDRE && pendingGoals > 0 && e.delta <= -400)
                add(S.f("tu_as_objectif_de_force_en", pendingGoals, S.p("pluriel_s", pendingGoals)))
            if (goal == MassGoal.PRENDRE && e.delta > 500)
                add(S.t("surplus_important_au_dela_de_10"))
        }
        if (warnings.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            warnings.forEach {
                Text(
                    "⚠ $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun Card(title: String, info: String? = null, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (info != null) InfoTip(title = title.lowercase().replaceFirstChar { it.uppercase() }, text = info)
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
    }
}

private fun signed(v: Int): String = if (v > 0) "+${fmtInt(v)}" else fmtInt(v)
private fun signed1(v: Double): String = (if (v > 0) "+" else "") + fmtWeight(Math.round(v * 100) / 100.0)
