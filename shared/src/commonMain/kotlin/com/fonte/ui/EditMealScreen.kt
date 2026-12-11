package com.fonte.ui

import com.fonte.i18n.S

import com.fonte.data.Math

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.fonte.data.FoodProduct
import com.fonte.data.MealUnit
import com.fonte.data.Repo
import com.fonte.data.fmtAmount
import com.fonte.data.fmtWeight

/**
 * Création ou modification d'un plat. À la création, le bouton principal enregistre
 * ET ajoute le plat à la journée : on crée un plat presque toujours au moment de le
 * manger, autant économiser l'aller-retour.
 */
@Composable
fun EditMealScreen(
    mealId: Long?,
    onBack: () -> Unit,
    onDone: () -> Unit,
    prefill: FoodProduct? = null
) {
    val existing = remember(mealId) { mealId?.let { Repo.meal(it) } }

    // Un produit Open Food Facts pré-remplit tout ; les valeurs sont pour 100 g ou
    // 100 ml, soit exactement la référence par défaut de l'unité correspondante.
    val startUnit = existing?.unit ?: prefill?.unit ?: MealUnit.UNITE
    var name by remember { mutableStateOf(existing?.name ?: prefill?.fullName ?: "") }
    var unit by remember { mutableStateOf(startUnit) }
    var refText by remember {
        mutableStateOf(existing?.refQuantity?.let { fmtWeight(it) } ?: fmtWeight(startUnit.defaultRef))
    }
    var caloriesText by remember {
        mutableStateOf(existing?.calories?.toString() ?: prefill?.kcalPer100?.toString() ?: "")
    }
    var proteinText by remember {
        mutableStateOf((existing?.protein ?: prefill?.proteinPer100)?.let { fmtWeight(it) } ?: "")
    }
    var fatText by remember {
        mutableStateOf((existing?.fat ?: prefill?.fatPer100)?.let { fmtWeight(it) } ?: "")
    }
    var carbsText by remember {
        mutableStateOf((existing?.carbs ?: prefill?.carbsPer100)?.let { fmtWeight(it) } ?: "")
    }

    val refQuantity = refText.replace(',', '.').toDoubleOrNull()
    val calories = caloriesText.toIntOrNull()
    val protein = proteinText.replace(',', '.').toDoubleOrNull()
    // Facultatifs : vides = inconnus, jamais zéro.
    val fat = fatText.replace(',', '.').toDoubleOrNull()
    val carbs = carbsText.replace(',', '.').toDoubleOrNull()
    val macrosValid = (fatText.isBlank() || fat != null) && (carbsText.isBlank() || carbs != null)
    val nameTaken = remember(name, existing) {
        name.isNotBlank() && Repo.mealNameTaken(name, existing?.id)
    }
    val valid = name.isNotBlank() && !nameTaken && calories != null && protein != null &&
        refQuantity != null && refQuantity > 0 && macrosValid

    val refLabel = if (refQuantity != null && refQuantity > 0) fmtAmount(refQuantity, unit) else "…"

    fun save(): Long {
        val id = existing?.id
        return if (id == null) {
            Repo.createMeal(name, calories!!, protein!!, refQuantity!!, unit, fat, carbs)
        } else {
            Repo.updateMeal(id, name, calories!!, protein!!, refQuantity!!, unit, fat, carbs)
            id
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = if (existing == null) S.t("creer_un_plat") else S.t("modifier_le_plat"),
            subtitle = S.f("valeurs_nutritionnelles_pour", refLabel),
            onBack = onBack
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(S.t("description")) },
                placeholder = { Text(S.t("poulet_riz_et_brocolis")) },
                isError = nameTaken,
                supportingText = {
                    if (nameTaken) Text(S.t("un_autre_plat_porte_deja_ce"))
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Text(
                    S.t("se_compte_en"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealUnit.entries.forEach { candidate ->
                        FilterChip(
                            selected = unit == candidate,
                            onClick = {
                                // La référence courante n'a plus de sens dans la nouvelle
                                // unité : on repart de la valeur usuelle (100 g, 10 cl, 1).
                                unit = candidate
                                refText = fmtWeight(candidate.defaultRef)
                            },
                            label = { Text(candidate.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = refText,
                onValueChange = {
                    refText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                },
                label = { Text(S.t("quantite_de_reference")) },
                supportingText = { Text(S.t("les_valeurs_ci_dessous_valent_pour")) },
                suffix = { Text(if (unit == MealUnit.UNITE) S.t("unite_s") else unit.short) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = caloriesText,
                onValueChange = { caloriesText = it.filter { c -> c.isDigit() }.take(5) },
                label = { Text(S.f("calories_pour", refLabel)) },
                suffix = { Text("kcal") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = proteinText,
                onValueChange = {
                    proteinText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                },
                label = { Text(S.f("proteines_pour", refLabel)) },
                suffix = { Text("g") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fatText,
                    onValueChange = {
                        fatText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                    },
                    label = { Text(S.t("lipides")) },
                    suffix = { Text("g") },
                    placeholder = { Text("facultatif") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = carbsText,
                    onValueChange = {
                        carbsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                    },
                    label = { Text(S.t("glucides")) },
                    suffix = { Text("g") },
                    placeholder = { Text("facultatif") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f)
                )
            }

            if (existing != null && existing.unit != unit) {
                Text(
                    S.t("changement_d_unite_les_quantites_deja") +
                        S.t("converties_pour_que_les_calories_des"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (calories != null && protein != null && calories > 0) {
                Text(
                    S.f("soit_g_de", fmtWeight(Math.round(protein / calories * 1000.0) / 10.0)) +
                        S.t("proteines_pour_100_kcal"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            if (existing == null) {
                PrimaryButton(
                    text = S.t("creer_et_ajouter_au_jour"),
                    enabled = valid,
                    onClick = {
                        val id = save()
                        Repo.logMeal(id, amount = refQuantity!!)
                        onDone()
                    }
                )
                TextButton(
                    onClick = {
                        save()
                        onDone()
                    },
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(S.t("creer_sans_l_ajouter"))
                }
            } else {
                PrimaryButton(
                    text = S.t("enregistrer"),
                    enabled = valid,
                    onClick = {
                        save()
                        onDone()
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
