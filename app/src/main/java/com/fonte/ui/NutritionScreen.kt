package com.fonte.ui

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ArrivalFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

/**
 * Maintenance calorique expliquée étape par étape, puis objectif de masse, vitesse
 * et macros. Tout se recalcule à chaque choix ; « Appliquer » écrit les objectifs
 * du profil, que l'usager reste libre de corriger à la main.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NutritionScreen(onBack: () -> Unit, onProfile: () -> Unit, onWeigh: () -> Unit) {
    val context = LocalContext.current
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
        if (weight == null) add("une pesée")
        if (profile.heightCm == null) add("la taille")
        if (profile.birthDate == null) add("la date de naissance")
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
        TopBar(title = "Besoins caloriques", subtitle = "Maintenance, objectif de masse, macros", onBack = onBack)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            if (estimate == null) {
                Card("IL MANQUE") {
                    Text(
                        "Pour calculer, il faut ${missing.joinToString(", ")}.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(10.dp))
                    if (weight == null) PrimaryButton(text = "Peser", onClick = onWeigh)
                    if (profile.heightCm == null || profile.birthDate == null) {
                        TextButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) {
                            Text("Compléter le profil")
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
                                targetUpdatedAt = java.time.LocalDate.now()
                            )
                            Repo.saveProfile(updated)
                            profile = updated
                            checkin = Repo.checkin()
                            Toast.makeText(context, "Cible ajustée : ${fmtInt(c.newTarget)} kcal", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                Card("OBJECTIF DE MASSE") {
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
                            "VITESSE · EN % DU POIDS PAR SEMAINE",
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
                                    label = { Text("${preset.label} · ${fmtWeight(Math.abs(preset.pctPerWeek))} % · ${signed(kcal.toInt())} kcal") }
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
                                label = { Text("Valeur libre") },
                                suffix = { Text("kcal/j") },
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
                                label = { Text("Poids visé") },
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
                        text = "Appliquer comme objectifs",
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
                                targetUpdatedAt = if (estimate.target != profile.calorieGoal) java.time.LocalDate.now()
                                else profile.targetUpdatedAt
                            )
                            Repo.saveProfile(updated)
                            profile = updated
                            checkin = Repo.checkin()
                            Toast.makeText(context, "Objectifs mis à jour : ${fmtInt(estimate.target)} kcal", Toast.LENGTH_SHORT).show()
                        }
                    )
                    Text(
                        "Écrit les objectifs calories, protéines, lipides et glucides du profil. " +
                            "Tu peux les corriger à la main ensuite.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Card("MÉTHODES ET SOURCES") {
                Nutrition.SOURCES.forEach { source ->
                    Text(
                        "· $source",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ces estimations se trompent couramment de 10 %. Elles ne remplacent pas un avis " +
                        "médical, en particulier pour un déficit prolongé ou en cas de pathologie.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MaintenanceCard(e: EnergyEstimate, activityDefaulted: Boolean, mode: MaintenanceMode) {
    Card(if (mode == MaintenanceMode.OBSERVEE) "MAINTENANCE · OBSERVÉE" else "MAINTENANCE · FORMULE") {
        Text(
            "${fmtInt(e.maintenance)} kcal / jour",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (mode == MaintenanceMode.OBSERVEE) {
            Text(
                "D'après tes plats et tes pesées. La formule ci-dessous donnerait ${fmtInt(e.baseKcal + e.trainingKcalPerDay)} kcal.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        Line("Métabolisme de base (${e.bmrMethod})", "${fmtInt(e.bmr)} kcal")
        Line(
            "× ${fmtWeight(e.activity.factor)} activité hors sport (${e.activity.label.lowercase()})" +
                if (activityDefaulted) " · par défaut" else "",
            "${fmtInt(e.baseKcal)} kcal"
        )
        Line(
            "+ séances : ${e.trainingMinutesPerWeek} min/sem à ${fmtWeight(Nutrition.TRAINING_MET)} MET",
            "+${fmtInt(e.trainingKcalPerDay)} kcal/j"
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Les minutes viennent de tes séances des quatre dernières semaines" +
                (if (e.trainingMinutesPerWeek == Nutrition.DEFAULT_TRAINING_MINUTES_PER_WEEK) " (aucune : 3 × 1 h par défaut)" else "") +
                ". Estimation à ±10 % : les pesées diront vite si elle est juste.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** La maintenance que les données montrent, et le choix formule / observée. */
@Composable
private fun ObservationCard(o: Observation?, mode: MaintenanceMode, onMode: (MaintenanceMode) -> Unit) {
    Card("MAINTENANCE OBSERVÉE · ${Nutrition.OBSERVATION_DAYS} JOURS") {
        if (o == null) {
            Text(
                "Enregistre tes plats et pèse-toi régulièrement : au bout de deux ou trois semaines, " +
                    "l'app mesurera ta vraie maintenance (apport moyen corrigé par la variation de poids, " +
                    "Hall 2011) et remplacera la formule.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Card
        }
        Text(
            "${fmtInt(o.maintenance)} kcal / jour",
            style = MaterialTheme.typography.titleLarge,
            color = if (o.reliable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Line("Apport moyen sur ${o.loggedDays} ${if (o.loggedDays > 1) "jours" else "jour"} renseignés", "${fmtInt(o.avgIntake)} kcal")
        Line("Tendance sur ${o.weighIns} ${if (o.weighIns > 1) "pesées" else "pesée"}", "${signed1(o.trendKgPerWeek)} kg/sem")
        Spacer(Modifier.height(8.dp))
        if (o.reliable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MaintenanceMode.entries.forEach { m ->
                    FilterChip(selected = mode == m, onClick = { onMode(m) }, label = { Text("Utiliser : ${m.label.lowercase()}") })
                }
            }
        } else {
            Text(
                "Pas encore fiable : ${o.caveat}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Le bilan de la quinzaine : vitesse réelle contre vitesse visée, et la correction. */
@Composable
private fun CheckinCard(checkin: com.fonte.data.Checkin, onApply: () -> Unit) {
    Card(if (checkin.days >= 7) "BILAN · ${checkin.days} DERNIERS JOURS" else "BILAN") {
        Line("Visé", "${signed1(checkin.expectedKgPerWeek)} kg/sem")
        if (checkin.weighIns > 0) {
            Line("Constaté (${checkin.weighIns} pesées)", if (checkin.weighIns >= 3) "${signed1(checkin.actualKgPerWeek)} kg/sem" else "—")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            checkin.message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (checkin.adjust) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (checkin.adjust) {
            Spacer(Modifier.height(10.dp))
            PrimaryButton(text = "Ajuster la cible à ${fmtInt(checkin.newTarget)} kcal", onClick = onApply)
            Text(
                "Au plus ${Nutrition.MAX_ADJUSTMENT} kcal par bilan, pour ne pas courir après le bruit des pesées. " +
                    "Les macros sont recalculées.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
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
    Card("CIBLE") {
        Text(
            "${fmtInt(e.target)} kcal / jour",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            when {
                e.delta == 0 -> "À la maintenance"
                else -> "${signed(e.delta)} kcal/j · ${signed1(e.expectedKgPerWeek)} kg par semaine attendus"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        e.weeksToGoal?.let { weeks ->
            Text(
                "Poids visé atteint en $weeks ${if (weeks > 1) "semaines" else "semaine"}, vers le " +
                    Nutrition.arrival(weeks).format(ArrivalFmt) + ".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "RÉPARTITION DES MACROS",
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
            MacroDonut(macros, size = 112.dp, thickness = 18.dp, center = "${fmtInt(macros.calories)} kcal")
            Spacer(Modifier.padding(horizontal = 8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroLegendRow(ProteinColor, "Protéines", macros.protein, macros.proteinPct, perKg = macros.protein / weightKg)
                MacroLegendRow(FatColor, "Lipides", macros.fat, macros.fatPct)
                MacroLegendRow(CarbsColor, "Glucides", macros.carbs, macros.carbsPct)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "${split.label} · ${split.rationale}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "Source : ${split.source}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (macros.proteinPct > split.proteinPct || macros.fatPct > split.fatPct) {
            Text(
                "Les planchers en g/kg (protéines ${fmtWeight(Nutrition.proteinPerKg(e.deficit))}, lipides 0,6) " +
                    "ont pris le pas sur les pourcentages ; les glucides absorbent la différence.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val warnings = buildList {
            if (e.floored) add("La cible a été remontée au plancher : jamais sous 75 % de la maintenance ni sous le métabolisme de base.")
            if (goal == MassGoal.PERDRE && e.expectedKgPerWeek <= -0.009 * e.weightKg)
                add("Perte rapide : au-delà de 1 % du poids par semaine, la masse maigre en pâtit (Garthe 2011).")
            if (goal == MassGoal.PERDRE && pendingGoals > 0 && e.delta <= -400)
                add("Tu as $pendingGoals objectif${if (pendingGoals > 1) "s" else ""} de force en cours : un déficit marqué les freinera. Perte lente ou maintien conseillés.")
            if (goal == MassGoal.PRENDRE && e.delta > 500)
                add("Surplus important : au-delà de 10 à 20 % de la maintenance, l'excédent part surtout en gras (Iraki 2019).")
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
private fun Card(title: String, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
