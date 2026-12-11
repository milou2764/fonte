package com.fonte.ui

import com.fonte.i18n.S

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.fonte.data.FoodProduct
import com.fonte.data.OpenFoodFacts
import com.fonte.data.fmtWeight
import com.fonte.platform.scanBarcode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val products: List<FoodProduct>, val query: String) : SearchState
    data class Error(val message: String) : SearchState
}

/**
 * Recherche d'un aliment dans Open Food Facts. Le code-barres est le chemin rapide :
 * un produit industriel se scanne en deux secondes. La recherche par nom reste là
 * pour le vrac et les cas où le code est inconnu de la base.
 */
@Composable
fun FoodSearchScreen(
    onBack: () -> Unit,
    onPick: (FoodProduct) -> Unit,
    /** Ce qui était déjà tapé dans l'onglet Nutrition : la recherche part tout de suite. */
    initialQuery: String = "",
    /** Ouvrir le lecteur de code-barres dès l'arrivée. */
    scanOnOpen: Boolean = false
) {
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf(initialQuery) }
    var state by remember { mutableStateOf<SearchState>(SearchState.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun search() {
        val q = query.trim()
        if (q.length < 2) return
        job?.cancel()
        state = SearchState.Loading
        job = scope.launch {
            state = runCatching { OpenFoodFacts.search(q) }
                .fold(
                    onSuccess = { SearchState.Results(it, q) },
                    onFailure = { SearchState.Error(errorMessage(it)) }
                )
        }
    }

    fun lookup(code: String) {
        job?.cancel()
        state = SearchState.Loading
        job = scope.launch {
            state = runCatching { OpenFoodFacts.byBarcode(code) }
                .fold(
                    onSuccess = { product ->
                        if (product == null) SearchState.Error(S.f("code_barres_inconnu_d_open_food", code))
                        else {
                            onPick(product)
                            SearchState.Idle
                        }
                    },
                    onFailure = { SearchState.Error(errorMessage(it)) }
                )
        }
    }

    fun scan() {
        scanBarcode(onResult = { lookup(it) }, onError = { state = SearchState.Error(it) })
    }

    LaunchedEffect(Unit) {
        if (scanOnOpen) scan() else if (initialQuery.trim().length >= 2) search()
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = S.t("aliment"), subtitle = S.t("base_open_food_facts_valeurs_pour"), onBack = onBack)

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = S.t("scanner_un_code_barres"), onClick = ::scan)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(S.t("ou_chercher_par_nom_skyr_riz")) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                trailingIcon = {
                    TextButton(onClick = ::search, enabled = query.trim().length >= 2) { Text(S.t("chercher")) }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        when (val current = state) {
            SearchState.Idle -> Hint(
                S.t("les_calories_et_proteines_du_produit") +
                    S.t("tu_pourras_les_corriger_avant_d")
            )
            SearchState.Loading -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalArrangement = Arrangement.Center
            ) { CircularProgressIndicator() }
            is SearchState.Error -> Hint(current.message, error = true)
            is SearchState.Results -> {
                if (current.products.isEmpty()) {
                    Hint(S.f("rien_trouve_pour_essaie_un_autre", current.query))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(current.products, key = { i, p -> p.code ?: "i$i" }) { _, product ->
                            ProductRow(product, onClick = { onPick(product) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 16.dp)
    )
}

@Composable
private fun ProductRow(product: FoodProduct, onClick: () -> Unit) {
    val per = if (product.liquid) S.t("100_ml") else "100 g"
    val values = buildList {
        product.kcalPer100?.let { add(S.f("kcal", it)) }
        product.proteinPer100?.let { add(S.f("g_prot", fmtWeight(it))) }
        product.fatPer100?.let { add(S.f("g_lip", fmtWeight(it))) }
        product.carbsPer100?.let { add(S.f("g_gluc", fmtWeight(it))) }
    }.joinToString(" · ")

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(product.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(
                    if (values.isEmpty()) S.t("valeurs_manquantes") else S.f("pour", values, per),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun errorMessage(error: Throwable): String {
    val name = error::class.simpleName ?: ""
    return when {
        error is OpenFoodFacts.LookupException -> error.message ?: S.t("erreur_open_food_facts")
        name.contains("UnknownHost") || name.contains("Connect") || name.contains("UnresolvedAddress") ->
            S.t("pas_de_connexion_open_food_facts")
        name.contains("Timeout") -> S.t("open_food_facts_ne_repond_pas")
        else -> S.f("recherche_impossible", error.message ?: name)
    }
}
