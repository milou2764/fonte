package com.fonte.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class DateInputTest {
    @Test
    fun `digits round-trip through a date`() {
        assertEquals("14051996", LocalDate(1996, 5, 14).toDigits())
        assertEquals(LocalDate(1996, 5, 14), dateFromDigits("14051996"))
        assertNull(dateFromDigits("1405199"))          // incomplet
        assertNull(dateFromDigits("31021996"))         // 31 février
        assertNull(dateFromDigits("14095199"))         // année absurde
    }
}
