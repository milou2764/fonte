package com.fonte.data

import com.fonte.i18n.S

import com.fonte.platform.httpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    private val FIELDS get() = "code,product_name,product_name_${S.lang.code},brands,quantity,nutriments"
    private const val USER_AGENT = "Fonte/1.0 (Android/iOS; suivi musculation)"

    class LookupException(message: String) : Exception(message)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Recherche par nom ; les résultats sans calories sont écartés, inutilisables tels quels. */
    suspend fun search(query: String): List<FoodProduct> {
        val q = query.trim()
        val encoded = q.encodeURLParameter()
        val url = "$BASE/cgi/search.pl?search_terms=$encoded&search_simple=1&action=process" +
            "&json=1&page_size=25&lc=${S.lang.code}&fields=$FIELDS"
        return rank(parseSearch(get(url)).filter { it.kcalPer100 != null }, q)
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
    suspend fun byBarcode(code: String): FoodProduct? {
        val clean = code.filter { it.isDigit() }
        if (clean.isEmpty()) return null
        return parseProduct(get("$BASE/api/v2/product/$clean?fields=$FIELDS"))
    }

    private suspend fun get(url: String): String {
        val response = httpClient().get(url) {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
        }
        val status = response.status.value
        if (status == 404) return "{}"
        if (status !in 200..299) throw LookupException(S.f("open_food_facts_a_repondu", status))
        return response.bodyAsText()
    }

    // ----------------------------------------------------------------- parsing

    /** Corps d'une recherche : `{"products": [...]}`. */
    fun parseSearch(body: String): List<FoodProduct> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val products: JsonArray = root["products"] as? JsonArray ?: return emptyList()
        return products.mapNotNull { (it as? JsonObject)?.let(::productOf) }
    }

    /** Corps d'un produit : `{"status": 1, "product": {...}}`. */
    fun parseProduct(body: String): FoodProduct? {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        if (root.int("status", 1) == 0) return null
        val product = root["product"] as? JsonObject ?: return null
        return productOf(product)
    }

    private fun productOf(p: JsonObject): FoodProduct? {
        val name = listOf("product_name_${S.lang.code}", "product_name")
            .map { p.string(it).trim() }
            .firstOrNull { it.isNotEmpty() } ?: return null
        val nutriments = p["nutriments"] as? JsonObject ?: JsonObject(emptyMap())

        val kcal = nutriments.double("energy-kcal_100g")
            // À défaut, l'énergie en kJ : 1 kcal = 4,184 kJ.
            ?: nutriments.double("energy_100g")?.let { it / 4.184 }
        val protein = nutriments.double("proteins_100g")
        val fat = nutriments.double("fat_100g")
        val carbs = nutriments.double("carbohydrates_100g")

        return FoodProduct(
            code = p.string("code").takeIf { it.isNotBlank() },
            name = name,
            brand = p.string("brands").split(',').firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            kcalPer100 = kcal?.let { Math.round(it).toInt() },
            proteinPer100 = protein?.let { Math.round(it * 10) / 10.0 },
            liquid = isLiquid(p.string("quantity")),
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

    // Les nombres arrivent tantôt en nombre, tantôt en chaîne : on lit les deux.
    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: ""

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }

    private fun JsonObject.int(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: default
}
