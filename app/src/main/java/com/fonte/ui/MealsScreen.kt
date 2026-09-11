package com.fonte.ui

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.Meal
import com.fonte.data.MealEntry
import com.fonte.data.MealUnit
import com.fonte.data.Repo
import com.fonte.data.fmtAmount
import com.fonte.data.fmtInt
import com.fonte.data.fmtWeight
import java.util.Locale

/**
 * Catalogue des plats, les plus consommés en tête : un simple appui enregistre le
 * plat pour la journée. L'appui long ouvre les actions secondaires (quantité,
 * modification, suppression) pour ne pas encombrer la liste.
 */
@Composable
fun MealsScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onSearchFood: () -> Unit,
    onEdit: (Long) -> Unit,
    onAmount: (Long) -> Unit
) {
    val context = LocalContext.current
    val today = remember { Repo.today() }

    var meals by remember { mutableStateOf(Repo.mealsByUsage()) }
    var entries by remember { mutableStateOf(Repo.mealEntries(today)) }
    var menuFor by remember { mutableStateOf<Meal?>(null) }

    fun reload() {
        meals = Repo.mealsByUsage()
        entries = Repo.mealEntries(today)
    }

    fun log(meal: Meal) {
        Repo.logMeal(meal.id, today, meal.refQuantity)
        reload()
        Toast.makeText(context, "+${meal.refLabel} de ${meal.name}", Toast.LENGTH_SHORT).show()
    }

    val calories = entries.sumOf { it.totalCalories }
    val protein = entries.sumOf { it.totalProtein }
    val fat = entries.sumOf { it.totalFat ?: 0.0 }
    val carbs = entries.sumOf { it.totalCarbs ?: 0.0 }
    // Combien de plats du jour taisent leurs macros : le total est alors une borne basse.
    val missingMacros = entries.count { it.fat == null || it.carbs == null }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Plats",
            subtitle = "Un appui ajoute une portion · ⋮ pour modifier",
            onBack = onBack
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                DayTotalsCard(
                    calories = calories, protein = protein, fat = fat, carbs = carbs,
                    mealCount = entries.size, missingMacros = missingMacros
                )
            }

            if (entries.isNotEmpty()) {
                item { SectionLabel("MANGÉ AUJOURD'HUI") }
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

            item { SectionLabel(if (meals.isEmpty()) "AUCUN PLAT ENREGISTRÉ" else "MES PLATS") }

            items(meals, key = { "m${it.id}" }) { meal ->
                MealRow(
                    meal = meal,
                    onClick = { log(meal) },
                    onMenu = { menuFor = meal }
                )
            }

            if (meals.isEmpty()) {
                item {
                    Text(
                        "Crée ton premier plat : une description, ses calories, protéines, lipides et glucides.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Créer un plat", onClick = onCreate)
            TextButton(onClick = onSearchFood, modifier = Modifier.fillMaxWidth()) {
                Text("Scanner ou chercher un aliment · Open Food Facts")
            }
            Spacer(Modifier.height(8.dp))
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
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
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
        Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 12.dp, start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TotalStat(
                value = fmtInt(calories.toLong()),
                goal = profile.calorieGoal?.let { fmtInt(it) },
                unit = "kcal",
                color = MaterialTheme.colorScheme.secondary
            )
            TotalStat(
                value = String.format(Locale.FRANCE, "%.0f", protein),
                goal = profile.proteinGoal?.let { String.format(Locale.FRANCE, "%.0f", it) },
                unit = "g prot.",
                color = MaterialTheme.colorScheme.tertiary
            )
            TotalStat(
                value = mealCount.toString(),
                goal = null,
                unit = if (mealCount > 1) "plats" else "plat",
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (mealCount > 0 || profile.fatGoal != null || profile.carbsGoal != null) {
            MacroLine(
                fat = fat, carbs = carbs, missing = missingMacros,
                fatGoal = profile.fatGoal, carbsGoal = profile.carbsGoal
            )
        }
        }
    }
}

/**
 * Lipides et glucides du jour, rapportés aux objectifs du profil s'ils existent, avec
 * l'avertissement si des plats ne les renseignent pas.
 */
@Composable
fun MacroLine(fat: Double, carbs: Double, missing: Int, fatGoal: Double? = null, carbsGoal: Double? = null) {
    fun grams(value: Double, goal: Double?): String =
        String.format(Locale.FRANCE, "%.0f", value) +
            (goal?.let { " / ${String.format(Locale.FRANCE, "%.0f", it)}" } ?: "") + " g"
    Text(
        "Lipides ${grams(fat, fatGoal)} · Glucides ${grams(carbs, carbsGoal)}" +
            when (missing) {
                0 -> ""
                1 -> " · 1 plat sans ces valeurs"
                else -> " · $missing plats sans ces valeurs"
            },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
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
                    "Pour ${meal.refLabel} : ${meal.nutritionLabel}",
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
                    "Pour ${meal.refLabel} : ${meal.nutritionLabel}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                MenuAction("Ajouter une quantité précise", onQuantity)
                MenuAction("Modifier le plat", onEdit)
                MenuAction("Supprimer le plat", onDelete, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

/**
 * Saisie d'une quantité précise pour un plat : les quantités déjà utilisées sont
 * proposées d'abord, le pavé numérique reste dessous pour le reste.
 */
@Composable
fun MealAmountScreen(mealId: Long, onBack: () -> Unit, onPicked: () -> Unit) {
    val context = LocalContext.current
    val meal = remember(mealId) { Repo.meal(mealId) } ?: return
    val used = remember(mealId) { Repo.amountSuggestions(mealId) }
    val suggestions = remember(used) {
        (used + meal.refQuantity + meal.refQuantity * 2).distinct().take(8)
    }

    ValuePicker(
        title = "Quantité",
        subtitle = "${meal.name} · ${meal.calories} kcal pour ${meal.refLabel}",
        unit = if (meal.unit == MealUnit.UNITE) "unité(s)" else meal.unit.short,
        suggestions = suggestions,
        formatSuggestion = { fmtAmount(it, meal.unit) },
        allowDecimal = true,
        highlightFirst = used.isNotEmpty(),
        onBack = onBack,
        onPick = { amount ->
            Repo.logMeal(meal.id, amount = amount)
            Toast.makeText(
                context,
                "+${fmtAmount(amount, meal.unit)} de ${meal.name}",
                Toast.LENGTH_SHORT
            ).show()
            onPicked()
        }
    )
}
