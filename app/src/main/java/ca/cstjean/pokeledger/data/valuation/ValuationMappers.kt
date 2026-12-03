package ca.cstjean.pokeledger.data.valuation

import ca.cstjean.pokeledger.data.valuation.remote.CollectionValuationDto
import ca.cstjean.pokeledger.data.valuation.remote.ValuedPossessionDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import ca.cstjean.pokeledger.domain.valuation.ReferencePrice
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession
import java.math.BigDecimal
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Currency
import kotlinx.serialization.SerializationException

internal fun CollectionValuationDto.toDomain(): CollectionValuation {
    val digits = try {
        Currency.getInstance(currency).defaultFractionDigits
    } catch (_: IllegalArgumentException) {
        invalidValuation()
    }
    if (digits !in 0..MoneyFormat.MAX_FRACTION_DIGITS) invalidValuation()
    val at = instant(estimatedAt)
    val mapped = items.map { it.toDomain(digits, at) }
    if (mapped.distinctBy { it.id }.size != mapped.size ||
        mapped.distinctBy { it.cardId to it.finish }.size != mapped.size
    ) {
        invalidValuation()
    }
    val amount = total?.let { money(it, digits) }
    val known = mapped.mapNotNull { it.subtotal }
    if (known.isEmpty()) {
        if (amount != null) invalidValuation()
    } else if (amount == null ||
        amount.compareTo(known.fold(BigDecimal.ZERO, BigDecimal::add)) != 0
    ) {
        invalidValuation()
    }
    return CollectionValuation(currency, at, amount, mapped)
}

private fun ValuedPossessionDto.toDomain(digits: Int, at: Instant): ValuedPossession {
    if (id.isBlank() || cardId.isBlank() || name.isBlank()) invalidValuation()
    if (quantity < 1) invalidValuation()
    val kind = Finish.fromApi(finish) ?: invalidValuation()
    val missing = when (missingReason) {
        null -> null
        "unknown" -> MissingPriceReason.UNKNOWN
        "source_unavailable" -> MissingPriceReason.SOURCE_UNAVAILABLE
        else -> invalidValuation()
    }
    if ((price == null) == (missing == null)) invalidValuation()
    val reference = price?.let {
        val date = instant(it.referencedAt)
        if (it.source.isBlank() || date > at) invalidValuation()
        ReferencePrice(money(it.amount, digits), it.source, date, it.referencedAtIsReadDate)
    }
    return ValuedPossession(id, cardId, name, setName, number, kind, quantity, reference, missing)
}

private fun money(text: String, digits: Int): BigDecimal {
    if (!MoneyFormat.DECIMAL.matches(text)) invalidValuation()
    val amount = text.toBigDecimal()
    if (amount.scale() > digits) invalidValuation()
    return amount
}

private fun instant(text: String): Instant = try {
    Instant.parse(text)
} catch (_: DateTimeParseException) {
    invalidValuation()
}

private fun invalidValuation(): Nothing = throw SerializationException("Invalid valuation snapshot")

private object MoneyFormat {
    const val MAX_FRACTION_DIGITS = 3
    val DECIMAL = Regex("(0|[1-9][0-9]{0,29})(\\.[0-9]{1,3})?")
}
