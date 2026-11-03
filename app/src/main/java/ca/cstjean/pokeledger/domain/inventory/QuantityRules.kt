package ca.cstjean.pokeledger.domain.inventory

enum class QuantityError { REQUIRED, NOT_INTEGER, NOT_POSITIVE, TOO_LARGE }

sealed interface QuantityInput {
    data class Valid(val value: Int) : QuantityInput

    data class Invalid(val error: QuantityError) : QuantityInput
}

/** The quantity to add: a whole number of at least 1. There is no ceiling below the Int range. */
object QuantityRules {
    private val wholeNumber = Regex("[+-]?\\d+")

    fun parse(text: String): QuantityInput {
        val trimmed = text.trim()
        val value = trimmed.toIntOrNull()
        return when {
            trimmed.isEmpty() -> QuantityInput.Invalid(QuantityError.REQUIRED)

            !wholeNumber.matches(trimmed) -> QuantityInput.Invalid(QuantityError.NOT_INTEGER)

            // Digits that do not fit in an Int: too negative, or too large.
            value == null && trimmed.startsWith("-") ->
                QuantityInput.Invalid(QuantityError.NOT_POSITIVE)

            value == null -> QuantityInput.Invalid(QuantityError.TOO_LARGE)

            value <= 0 -> QuantityInput.Invalid(QuantityError.NOT_POSITIVE)

            else -> QuantityInput.Valid(value)
        }
    }
}
