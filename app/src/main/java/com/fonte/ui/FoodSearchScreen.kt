package com.fonte.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.FoodProduct
import com.fonte.data.OpenFoodFacts
import com.fonte.data.fmtWeight
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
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
fun FoodSearchScreen(onBack: () -> Unit, onPick: (FoodProduct) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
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
                        if (product == null) SearchState.Error("Code-barres $code inconnu d'Open Food Facts.")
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
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E
            )
            .build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode -> barcode.rawValue?.let { lookup(it) } }
            .addOnFailureListener { error ->
                val message = error.localizedMessage ?: ""
                state = SearchState.Error(
                    // Premier scan : Google Play télécharge le module de lecture en arrière-plan.
                    if (message.contains("module", ignoreCase = true))
                        "Le lecteur de codes-barres se télécharge (Google Play). Réessaie dans quelques secondes."
                    else "Lecture impossible : ${message.ifBlank { "scanner indisponible" }}."
                )
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(title = "Aliment", subtitle = "Base Open Food Facts · valeurs pour 100 g", onBack = onBack)

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Scanner un code-barres", onClick = ::scan)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Ou chercher par nom : skyr, riz basmati…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                trailingIcon = {
                    TextButton(onClick = ::search, enabled = query.trim().length >= 2) { Text("Chercher") }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        when (val current = state) {
            SearchState.Idle -> Hint(
                "Les calories et protéines du produit rempliront la fiche du plat ; " +
                    "tu pourras les corriger avant d'enregistrer."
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
                    Hint("Rien trouvé pour « ${current.query} ». Essaie un autre mot, ou crée le plat à la main.")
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
    val per = if (product.liquid) "100 ml" else "100 g"
    val values = buildList {
        product.kcalPer100?.let { add("$it kcal") }
        product.proteinPer100?.let { add("${fmtWeight(it)} g prot.") }
        product.fatPer100?.let { add("${fmtWeight(it)} g lip.") }
        product.carbsPer100?.let { add("${fmtWeight(it)} g gluc.") }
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
                    if (values.isEmpty()) "Valeurs manquantes" else "$values · pour $per",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun errorMessage(error: Throwable): String = when (error) {
    is OpenFoodFacts.LookupException -> error.message ?: "Erreur Open Food Facts."
    is java.net.UnknownHostException, is java.net.ConnectException ->
        "Pas de connexion. Open Food Facts a besoin d'internet ; tu peux créer le plat à la main."
    is java.net.SocketTimeoutException -> "Open Food Facts ne répond pas. Réessaie dans un instant."
    else -> "Recherche impossible : ${error.localizedMessage ?: error.javaClass.simpleName}."
}
