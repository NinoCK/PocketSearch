package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.CommandParser
import com.bestassistant.commands.Currencies
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.Texts
import com.fastsearch.R
import com.fastsearch.assist.CurrencyUi
import com.fastsearch.data.Contact
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import kotlin.math.abs

/** "100 dollars in euros": with the European Central Bank's reference rates, on a card and read out. */
class CurrencySkill(private val host: SkillHost) : Skill<Command.Currency> {

    override val id = "currency"
    override val type = Command.Currency::class
    override val matchers: List<Matcher> = listOf(CommandParser.matcher("currency"))
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Currency): Set<Requirement> = emptySet()

    // Shown on its card: nothing to run.
    override fun plan(c: Command.Currency, contact: Contact?): Step = Step.Done(null)

    // Answered once the rates have arrived.
    override fun reply(c: Command.Currency, contact: Contact?): String? = null

    override suspend fun answer(c: Command.Currency): String? = fromLoaded(c, load(c))

    /** [c] converted at today's rates, or why it can't be. */
    suspend fun load(c: Command.Currency): CurrencyUi {
        val rates = host.exchangeRates.rates().getOrNull() ?: return CurrencyUi.Unavailable
        val result = rates.convert(c.amount, c.from, c.to) ?: return CurrencyUi.Unsupported(c)
        return CurrencyUi.Ready(c, result, rates.date)
    }

    /** What is said for what the card shows; null while it's loading, or still showing an earlier amount. */
    fun fromLoaded(c: Command.Currency, currency: CurrencyUi): String? = when (currency) {
        is CurrencyUi.Ready -> if (currency.command == c) spoken(c, currency.result) else null
        is CurrencyUi.Unsupported -> host.texts.get(R.string.say_currency_unsupported, c.from, c.to)
        CurrencyUi.Unavailable -> host.texts.get(R.string.say_currency_unavailable)
        is CurrencyUi.Loading -> null
    }

    /** "100 US dollars is 88.87 euros." */
    private fun spoken(c: Command.Currency, result: Double): String {
        val texts = host.texts
        return texts.get(R.string.say_currency, texts.money(c.amount), currencyName(c.from, c.amount), texts.money(result), currencyName(c.to, result))
    }

    private fun currencyName(code: String, amount: Double): String {
        val (one, many) = Currencies.names[code] ?: return code
        return if (amount == 1.0) one else many
    }
}

/** Two decimals for most amounts; small ones keep enough digits to mean something ("0.0056"). */
fun Texts.money(value: Double): String {
    val rounded = if (abs(value) >= 1 || value == 0.0) {
        BigDecimal(value).setScale(2, RoundingMode.HALF_UP)
    } else {
        BigDecimal(value).round(MathContext(3, RoundingMode.HALF_UP))
    }
    // Whole amounts without decimals ("100"), others with all of them ("88.80").
    val whole = rounded.stripTrailingZeros().scale() <= 0
    val format = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = rounded.scale().coerceAtLeast(0)
        minimumFractionDigits = if (whole) 0 else rounded.scale()
    }
    return format.format(rounded)
}
