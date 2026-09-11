package com.fonte.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Un produit trouvé sur Open Food Facts, ramené à ce que Fonte en garde : des
 * calories et des protéines pour 100 g (ou 100 ml pour un liquide).
 */
data class FoodProduct(
    val code: String?,
    val name: String,
    val brand: String?,
    val kcalPer100: Int?,
    val proteinPer100: Double?,
    /** Vrai si le produit se mesure en volume (lait, jus…) : il se comptera en cl. */
    val liquid: Boolean,
    val fatPer100: Double? = null,
    val carbsPer100: Double? = null
) {
    /** « Skyr (Danone) » — le nom seul si la marque manque ou y figure déjà. */
    val fullName: String
        get() = if (brand.isNullOrBlank() || name.contains(brand, ignoreCase = true)) name
        else "$name ($brand)"

    val complete: Boolean get() = kcalPer100 != null && proteinPer100 != null

    val unit: MealUnit get() = if (liquid) MealUnit.CENTILITRE else MealUnit.GRAMME

    /** Quantité de référence dans l'unité de Fonte : 100 g, ou 10 cl (= 100 ml). */
    val refQuantity: Double get() = unit.defaultRef
}

/**
 * Client minimal d'Open Food Facts, base ouverte et gratuite. Pas de clé, une seule
 * exigence de leur part : un User-Agent qui nomme l'application.
 */
object OpenFoodFacts {

    private const val BASE = "https://world.openfoodfacts.org"
    private const val FIELDS = "code,product_name,product_name_fr,brands,quantity,nutriments"
    private const val USER_AGENT = "Fonte/1.0 (Android; suivi musculation)"

    class LookupException(message: String) : Exception(message)

    /** Recherche par nom ; les résultats sans calories sont écartés, inutilisables tels quels. */
    suspend fun search(query: String): List<FoodProduct> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val url = "$BASE/cgi/search.pl?search_terms=$encoded&search_simple=1&action=process" +
            "&json=1&page_size=25&lc=fr&fields=$FIELDS"
        rank(parseSearch(get(url)).filter { it.kcalPer100 != null }, q)
    }

    /**
     * Open Food Facts classe par popularité, ce qui fait passer un fromage blanc
     * avant le skyr qu'on a tapé : les produits dont le nom contient la requête
     * remontent, l'ordre de la base est conservé à l'intérieur de chaque groupe.
     */
    fun rank(products: List<FoodProduct>, query: String): List<FoodProduct> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return products
        return products.sortedBy { if (it.name.lowercase().contains(needle)) 0 else 1 }
    }

    /** Produit d'un code-barres, ou null s'il est inconnu de la base. */
    suspend fun byBarcode(code: String): FoodProduct? = withContext(Dispatchers.IO) {
        val clean = code.filter { it.isDigit() }
        if (clean.isEmpty()) return@withContext null
        parseProduct(get("$BASE/api/v2/product/$clean?fields=$FIELDS"))
    }

    private fun get(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status == 404) return "{}"
            if (status !in 200..299) throw LookupException("Open Food Facts a répondu $status")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    // ----------------------------------------------------------------- parsing

    /** Corps d'une recherche : `{"products": [...]}`. */
    fun parseSearch(json: String): List<FoodProduct> {
        val products: JSONArray = JSONObject(json).optJSONArray("products") ?: return emptyList()
        return (0 until products.length()).mapNotNull { i -> productOf(products.optJSONObject(i) ?: return@mapNotNull null) }
    }

    /** Corps d'un produit : `{"status": 1, "product": {...}}`. */
    fun parseProduct(json: String): FoodProduct? {
        val root = JSONObject(json)
        if (root.optInt("status", 1) == 0) return null
        val product = root.optJSONObject("product") ?: return null
        return productOf(product)
    }

    private fun productOf(p: JSONObject): FoodProduct? {
        val name = listOf("product_name_fr", "product_name")
            .map { p.optString(it, "").trim() }
            .firstOrNull { it.isNotEmpty() } ?: return null
        val nutriments = p.optJSONObject("nutriments") ?: JSONObject()

        val kcal = nutriments.optDoubleOrNull("energy-kcal_100g")
            // À défaut, l'énergie en kJ : 1 kcal = 4,184 kJ.
            ?: nutriments.optDoubleOrNull("energy_100g")?.let { it / 4.184 }
        val protein = nutriments.optDoubleOrNull("proteins_100g")
        val fat = nutriments.optDoubleOrNull("fat_100g")
        val carbs = nutriments.optDoubleOrNull("carbohydrates_100g")

        return FoodProduct(
            code = p.optString("code", "").takeIf { it.isNotBlank() },
            name = name,
            brand = p.optString("brands", "").split(',').firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            kcalPer100 = kcal?.let { Math.round(it).toInt() },
            proteinPer100 = protein?.let { Math.round(it * 10) / 10.0 },
            liquid = isLiquid(p.optString("quantity", "")),
            fatPer100 = fat?.let { Math.round(it * 10) / 10.0 },
            carbsPer100 = carbs?.let { Math.round(it * 10) / 10.0 }
        )
    }

    /** « 1 L », « 33 cl », « 500 ml » → liquide ; « 250 g », « 6 × 125 g » → solide. */
    fun isLiquid(quantity: String): Boolean {
        val q = quantity.lowercase().replace(" ", "")
        return Regex("""\d(ml|cl|dl|l)(\b|$|[^a-z])""").containsMatchIn(q) ||
            q.endsWith("l") && q.dropLast(1).lastOrNull()?.isDigit() == true
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value
    }
}
