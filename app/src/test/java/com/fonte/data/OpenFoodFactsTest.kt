package com.fonte.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFoodFactsTest {

    private val skyr = """
        {"code":"3033490004750","product_name":"Skyr nature","product_name_fr":"Skyr","brands":"Danone,Yoplait",
         "quantity":"450 g","nutriments":{"energy-kcal_100g":57,"proteins_100g":10.2,"energy_100g":241,
         "fat_100g":0.2,"carbohydrates_100g":3.94}}
    """.trimIndent()

    @Test
    fun `parseProduct reads name, brand and nutrition per 100 g`() {
        val product = OpenFoodFacts.parseProduct("""{"status":1,"product":$skyr}""")!!
        assertEquals("Skyr", product.name)
        assertEquals("Danone", product.brand)
        assertEquals("Skyr (Danone)", product.fullName)
        assertEquals(57, product.kcalPer100)
        assertEquals(10.2, product.proteinPer100!!, 0.0)
        assertEquals(0.2, product.fatPer100!!, 0.0)
        assertEquals(3.9, product.carbsPer100!!, 0.0)
        assertFalse(product.liquid)
        assertEquals(MealUnit.GRAMME, product.unit)
        assertEquals(100.0, product.refQuantity, 0.0)
        assertTrue(product.complete)
    }

    @Test
    fun `parseProduct returns null for an unknown barcode`() {
        assertNull(OpenFoodFacts.parseProduct("""{"status":0,"status_verbose":"product not found"}"""))
        assertNull(OpenFoodFacts.parseProduct("{}"))
    }

    @Test
    fun `energy falls back to kilojoules when kcal is missing`() {
        val json = """{"product":{"product_name":"Riz","nutriments":{"energy_100g":1464,"proteins_100g":7}}}"""
        val product = OpenFoodFacts.parseProduct(json)!!
        assertEquals(350, product.kcalPer100)   // 1464 / 4,184 = 349,9
        assertEquals(7.0, product.proteinPer100!!, 0.0)
    }

    @Test
    fun `missing values stay null and the product is incomplete`() {
        val product = OpenFoodFacts.parseProduct("""{"product":{"product_name":"Truc","nutriments":{}}}""")!!
        assertNull(product.kcalPer100)
        assertNull(product.proteinPer100)
        assertNull(product.fatPer100)
        assertNull(product.carbsPer100)
        assertFalse(product.complete)
    }

    @Test
    fun `brand is dropped from the full name when the name already contains it`() {
        val json = """{"product":{"product_name":"Yaourt Danone nature","brands":"Danone"}}"""
        assertEquals("Yaourt Danone nature", OpenFoodFacts.parseProduct(json)!!.fullName)
    }

    @Test
    fun `parseSearch keeps products with a name and skips the nameless`() {
        val json = """{"count":2,"products":[$skyr,{"code":"1","nutriments":{"energy-kcal_100g":10}}]}"""
        val products = OpenFoodFacts.parseSearch(json)
        assertEquals(1, products.size)
        assertEquals("3033490004750", products[0].code)
    }

    @Test
    fun `parseSearch of an empty body is empty`() {
        assertEquals(emptyList<FoodProduct>(), OpenFoodFacts.parseSearch("{}"))
    }

    @Test
    fun `liquids are detected from the quantity string`() {
        assertTrue(OpenFoodFacts.isLiquid("1 L"))
        assertTrue(OpenFoodFacts.isLiquid("33 cl"))
        assertTrue(OpenFoodFacts.isLiquid("500ml"))
        assertTrue(OpenFoodFacts.isLiquid("6 x 20 cl"))
        assertFalse(OpenFoodFacts.isLiquid("250 g"))
        assertFalse(OpenFoodFacts.isLiquid("6 × 125 g"))
        assertFalse(OpenFoodFacts.isLiquid(""))
        assertFalse(OpenFoodFacts.isLiquid("1 kg"))
    }

    @Test
    fun `a liquid product is counted in centilitres with a 10 cl reference`() {
        val json = """{"product":{"product_name":"Lait demi-écrémé","quantity":"1 l",
            "nutriments":{"energy-kcal_100g":46,"proteins_100g":3.2}}}"""
        val product = OpenFoodFacts.parseProduct(json)!!
        assertTrue(product.liquid)
        assertEquals(MealUnit.CENTILITRE, product.unit)
        assertEquals(10.0, product.refQuantity, 0.0)
    }

    @Test
    fun `rank puts products whose name contains the query first, keeping order otherwise`() {
        fun p(name: String) = FoodProduct(null, name, null, 100, 5.0, false)
        val ranked = OpenFoodFacts.rank(listOf(p("Fromage blanc"), p("Skyr nature"), p("Yaourt"), p("SKYR vanille")), "skyr")
        assertEquals(listOf("Skyr nature", "SKYR vanille", "Fromage blanc", "Yaourt"), ranked.map { it.name })
        assertEquals(2, OpenFoodFacts.rank(listOf(p("a"), p("b")), "  ").size)
    }
}
