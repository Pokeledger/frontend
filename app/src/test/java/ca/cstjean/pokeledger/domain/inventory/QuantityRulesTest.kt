package ca.cstjean.pokeledger.domain.inventory

import org.junit.Assert.assertEquals
import org.junit.Test

class QuantityRulesTest {
    private fun invalid(text: String) = (QuantityRules.parse(text) as QuantityInput.Invalid).error

    @Test
    fun wholePositiveNumbers_areValid() {
        assertEquals(QuantityInput.Valid(1), QuantityRules.parse("1"))
        assertEquals(QuantityInput.Valid(25), QuantityRules.parse(" 25 "))
        assertEquals(QuantityInput.Valid(3), QuantityRules.parse("+3"))
    }

    @Test
    fun thereIsNoCeilingOfTenThousand() {
        assertEquals(QuantityInput.Valid(10_001), QuantityRules.parse("10001"))
        assertEquals(QuantityInput.Valid(Int.MAX_VALUE), QuantityRules.parse("2147483647"))
    }

    @Test
    fun empty_isRequired() {
        assertEquals(QuantityError.REQUIRED, invalid(""))
        assertEquals(QuantityError.REQUIRED, invalid("   "))
    }

    @Test
    fun decimalsAndText_areNotIntegers() {
        assertEquals(QuantityError.NOT_INTEGER, invalid("1.5"))
        assertEquals(QuantityError.NOT_INTEGER, invalid("2,0"))
        assertEquals(QuantityError.NOT_INTEGER, invalid("abc"))
        assertEquals(QuantityError.NOT_INTEGER, invalid("-"))
        assertEquals(QuantityError.NOT_INTEGER, invalid("1 2"))
    }

    @Test
    fun zeroAndNegatives_areNotPositive() {
        assertEquals(QuantityError.NOT_POSITIVE, invalid("0"))
        assertEquals(QuantityError.NOT_POSITIVE, invalid("-4"))
        assertEquals(QuantityError.NOT_POSITIVE, invalid("-99999999999"))
    }

    @Test
    fun beyondTheIntRange_isTooLarge() {
        assertEquals(QuantityError.TOO_LARGE, invalid("2147483648"))
        assertEquals(QuantityError.TOO_LARGE, invalid("99999999999999999999"))
    }
}
