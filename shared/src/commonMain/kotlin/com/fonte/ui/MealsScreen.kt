package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.today
import com.fonte.data.fmt0

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import com.fonte.data.Meal
import com.fonte.data.MealEntry
import com.fonte.data.MealUnit
import com.fonte.data.Repo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.datetime.isoDayNumber
import com.fonte.data.KcalStatus
import com.fonte.data.WeekNutrition
import com.fonte.data.NutritionDay
import com.fonte.platform.toast
import com.fonte.data.fmtAmount
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight

/**
 * Catalogue des plats, les plus consommés en tête : un simple appui enregistre le
 * plat pour la journée. L'appui long ouvre les actions secondaires (quantité,
 * modification, suppression) pour ne pas encombrer la liste.
 */
@Composable
fun MealsScreen(
    onBack: (() -> Unit)?,
    onCreate: () -> Unit,
    /** Recherche dans Open Food Facts, avec ce qui est déjà tapé. */
    onSearchFood: (String) -> Unit,
    onScan: () -> Unit,
    onEdit: (Long) -> Unit,
    onAmount: (Long) -> Unit
) {
    val today = remember { Repo.today() }

    var meals by remember { mutableStateOf(Repo.mealsByUsage()) }
    var entries by remember { mutableStateOf(Repo.mealEntries(today)) }
    var menuFor by remember { mutableStateOf<Meal?>(null) }
    var week by remember { mutableStateOf(Repo.nutritionWeek()) }
    val profile = remember { Repo.profile() }
    var query by remember { mutableStateOf("") }

    fun reload() {
        meals = Repo.mealsByUsage()
        entries = Repo.mealEntries(today)
        week = Repo.nutritionWeek()
    }

    fun log(meal: Meal) {
        Repo.logMeal(meal.id, today, meal.refQuantity)
        reload()
        toast(S.f("de", meal.refLabel, meal.name))
    }

    val calories = entries.sumOf { it.totalCalories }
    val protein = entries.sumOf { it.totalProtein }
    val fat = entries.sumOf { it.totalFat ?: 0.0 }
    val carbs = entries.sumOf { it.totalCarbs ?: 0.0 }
    // Combien de plats du jour taisent leurs macros : le total est alors une borne basse.
    val missingMacros = entries.count { it.fat == null || it.carbs == null }
    val filtered = remember(meals, query) {
        val q = query.trim()
        if (q.isEmpty()) meals else meals.filter { it.name.contains(q, ignoreCase = true) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("onglet_nutrition"),
            subtitle = S.t("un_appui_ajoute_une_portion_pour"),
            onBack = onBack
        )

        // La recherche en tête : c'est le geste le plus fréquent, un plat connu ou un
        // aliment à trouver. Le lecteur de code-barres est à portée du même champ.
        Column(Modifier.padding(horizontal = 20.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(S.t("chercher_un_plat_ou_un_aliment")) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.trim().length >= 2) onSearchFood(query.trim()) }),
                trailingIcon = {
                    TextButton(onClick = onScan) { Text(S.t("scanner")) }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (query.trim().length >= 2) {
                item(key = "off") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSearchFood(query.trim()) }
                    ) {
                        Text(
                            S.f("chercher_dans_open_food_facts", query.trim()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }
            } else {
                item(key = "totals") {
                    DayTotalsCard(
                        calories = calories, protein = protein, fat = fat, carbs = carbs,
                        mealCount = entries.size, missingMacros = missingMacros
                    )
                }
                item(key = "week") { WeekCard(week, profile.calorieGoal, profile.proteinGoal) }

                if (entries.isNotEmpty()) {
                    item(key = "today-label") { SectionHeading(S.t("mange_aujourd_hui"), modifier = Modifier.padding(top = 8.dp)) }
                    items(entries, key = { "e${it.id}" }) { entry ->
                        EntryRow(
                            entry = entry,
                            onRemove = {
                                // Retire une portion de référence, pas toute la ligne :
                                // symétrique du « + » qui en ajoute une.
                                Repo.removeMealAmount(entry.id, entry.refQuantity)
                                reload()
                            }
                        )
                    }
                }
            }

            item(key = "meals-label") { SectionHeading(modifier = Modifier.padding(top = 8.dp), text = if (meals.isEmpty()) S.t("aucun_plat_enregistre") else S.t("mes_plats")) }

            items(filtered, key = { "m${it.id}" }) { meal ->
                MealRow(
                    meal = meal,
                    onClick = { log(meal) },
                    onMenu = { menuFor = meal }
                )
            }

            if (meals.isEmpty()) {
                item(key = "empty") {
                    Text(
                        S.t("cree_ton_premier_plat_une_description"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
            }

            item(key = "create") {
                TextButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) { Text(S.t("creer_un_plat_a_la_main")) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    menuFor?.let { meal ->
        MealMenuDialog(
            meal = meal,
            onDismiss = { menuFor = null },
            onQuantity = {
                menuFor = null
                onAmount(meal.id)
            },
            onEdit = {
                menuFor = null
                onEdit(meal.id)
            },
            onDelete = {
                menuFor = null
                Repo.deleteMeal(meal.id)
                reload()
            }
        )
    }

}

@Composable
private fun DayTotalsCard(
    calories: Double,
    protein: Double,
    fat: Double,
    carbs: Double,
    mealCount: Int,
    missingMacros: Int
) {
    val profile = remember { Repo.profile() }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    fmtInt(calories.toLong()),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    (profile.calorieGoal?.let { " / ${fmtInt(it)}" } ?: "") + " kcal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "$mealCount ${S.p("plats", mealCount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            MacroBar(S.t("proteines"), protein, profile.proteinGoal, ProteinColor)
            Spacer(Modifier.height(8.dp))
            MacroBar(S.t("lipides"), fat, profile.fatGoal, FatColor)
            Spacer(Modifier.height(8.dp))
            MacroBar(S.t("glucides"), carbs, profile.carbsGoal, CarbsColor)
            if (missingMacros > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (missingMacros == 1) S.t("1_plat_sans_ces_valeurs") else S.f("plats_sans_ces_valeurs", missingMacros)).trim(' ', '·'),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Une barre par macro : les grammes du jour face à l'objectif, la barre pleine à l'objectif. */
@Composable
private fun MacroBar(label: String, value: Double, goal: Double?, color: Color) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                fmt0(value) + (goal?.let { " / ${fmt0(it)}" } ?: "") + " g",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { if (goal == null || goal <= 0) 0f else (value / goal).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {}
        )
    }
}

/**
 * Lipides et glucides du jour, rapportés aux objectifs du profil s'ils existent, avec
 * l'avertissement si des plats ne les renseignent pas.
 */
@Composable
fun MacroLine(
    fat: Double, carbs: Double, missing: Int, fatGoal: Double? = null, carbsGoal: Double? = null,
    /** Centrée sous un bilan (écran Nutrition), ou alignée à gauche dans une carte (accueil). */
    centered: Boolean = true
) {
    fun grams(value: Double, goal: Double?): String =
        fmt0(value) +
            (goal?.let { " / ${fmt0(it)}" } ?: "") + " g"
    Text(
        S.f("lipides_glucides", grams(fat, fatGoal), grams(carbs, carbsGoal)) +
            when (missing) {
                0 -> ""
                1 -> S.t("1_plat_sans_ces_valeurs")
                else -> S.f("plats_sans_ces_valeurs", missing)
            },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = if (centered) Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
        else Modifier.fillMaxWidth().padding(top = 8.dp)
    )
}

@Composable
private fun TotalStat(value: String, goal: String?, unit: String, color: Color) {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MealRow(meal: Meal, onClick: () -> Unit, onMenu: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(meal.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    S.f("pour_2", meal.refLabel, meal.nutritionLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                Modifier.size(width = 40.dp, height = 44.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "+",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            RowMenuButton(onClick = onMenu)
        }
    }
}

@Composable
private fun EntryRow(entry: MealEntry, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${entry.name} — ${entry.amountLabel}",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                entry.nutritionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .size(width = 44.dp, height = 40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onRemove)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun MealMenuDialog(
    meal: Meal,
    onDismiss: () -> Unit,
    onQuantity: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(meal.name) },
        text = {
            // Les actions vivent dans le corps du dialogue : empilées et pleine largeur,
            // là où les emplacements « boutons » de Material les mettraient côte à côte.
            Column {
                Text(
                    S.f("pour_2", meal.refLabel, meal.nutritionLabel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                MenuAction(S.t("ajouter_une_quantite_precise"), onQuantity)
                MenuAction(S.t("modifier_le_plat"), onEdit)
                MenuAction(S.t("supprimer_le_plat"), onDelete, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}

/**
 * Saisie d'une quantité précise pour un plat : les quantités déjà utilisées sont
 * proposées d'abord, le pavé numérique reste dessous pour le reste.
 */
@Composable
fun MealAmountScreen(mealId: Long, onBack: () -> Unit, onPicked: () -> Unit) {
    val meal = remember(mealId) { Repo.meal(mealId) } ?: return
    val used = remember(mealId) { Repo.amountSuggestions(mealId) }
    val suggestions = remember(used) {
        (used + meal.refQuantity + meal.refQuantity * 2).distinct().take(8)
    }

    ValuePicker(
        title = S.t("quantite"),
        subtitle = S.f("kcal_pour", meal.name, meal.calories, meal.refLabel),
        unit = if (meal.unit == MealUnit.UNITE) S.t("unite_s") else meal.unit.short,
        suggestions = suggestions,
        formatSuggestion = { fmtAmount(it, meal.unit) },
        allowDecimal = true,
        highlightFirst = used.isNotEmpty(),
        onBack = onBack,
        onPick = { amount ->
            Repo.logMeal(meal.id, amount = amount)
            toast(S.f("de", fmtAmount(amount, meal.unit), meal.name))
            onPicked()
        }
    )
}

/**
 * Les 7 derniers jours : une barre de calories par jour face à la cible (la bande),
 * teintée selon qu'elle tombe dedans, en dessous ou au-dessus ; puis la moyenne des
 * jours suivis et les jours où les protéines sont atteintes.
 */
@Composable
private fun WeekCard(days: List<NutritionDay>, kcalGoal: Int?, proteinGoal: Double?) {
    val top = maxOf(days.maxOf { it.calories }, ((kcalGoal ?: 0) * 1.25).toInt(), 1)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(S.t("semaine_titre"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                days.forEach { d ->
                    val color = when (WeekNutrition.status(d.calories, kcalGoal)) {
                        KcalStatus.CIBLE -> MaterialTheme.colorScheme.secondary
                        KcalStatus.DESSOUS -> MaterialTheme.colorScheme.tertiary
                        KcalStatus.DESSUS -> MaterialTheme.colorScheme.error
                        KcalStatus.VIDE -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val fraction = if (d.calories <= 0) 0.04f else (d.calories.toFloat() / top).coerceIn(0.04f, 1f)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(color)
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                days.forEach { d ->
                    val initial = runCatching { kotlinx.datetime.LocalDate.parse(d.day).dayOfWeek.isoDayNumber }.getOrNull()
                    Text(
                        initial?.let { S.t("jour_initiale_$it") } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                listOfNotNull(
                    WeekNutrition.average(days)?.let { avg -> S.f("semaine_moyenne", fmtInt(avg)) + (kcalGoal?.let { S.f("semaine_cible", fmtInt(it)) } ?: "") },
                    proteinGoal?.let { S.f("semaine_proteines", WeekNutrition.proteinDays(days, it)) }
                ).joinToString(" · ").ifEmpty { S.t("semaine_vide") },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (kcalGoal != null) {
                Spacer(Modifier.height(2.dp))
                Text(S.t("semaine_legende"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
