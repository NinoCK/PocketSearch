package com.bestassistant.commands

import com.fastsearch.search.Calculator
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale

/**
 * Offline unit conversion: "5 km to miles", "100f in c", "how many grams in a pound", "inches to
 * centimeters" (of one), "5 foot 10 in cm".
 * Factors are exact definitions where one exists (inch, pound, US customary volumes).
 */
object UnitConverter {

    enum class Dimension { LENGTH, MASS, VOLUME, TEMPERATURE, SPEED, AREA, DATA, TIME, ENERGY, PRESSURE, POWER }

    data class Unit(val symbol: String, val dimension: Dimension, val factor: Double)

    data class Conversion(
        val amount: Double,
        val from: Unit,
        val to: Unit,
        val result: Double,
    ) {
        fun formattedAmount(locale: Locale = Locale.getDefault()) = Calculator.format(amount, locale)
        fun formattedResult(locale: Locale = Locale.getDefault()) = Calculator.format(round(result), locale)

        /** For the clipboard: no grouping separators. */
        val plainResult: String get() = rounded(result).stripTrailingZeros().toPlainString()
    }

    private fun rounded(value: Double): BigDecimal =
        if (value == 0.0) BigDecimal.ZERO else BigDecimal(value).round(MathContext(SIGNIFICANT_DIGITS))

    private fun round(value: Double): Double = rounded(value).toDouble()

    private fun unit(dimension: Dimension, symbol: String, factor: Double, vararg aliases: String) =
        Unit(symbol, dimension, factor).let { u -> (aliases.toList() + symbol.lowercase()).map { it to u } }

    private val units: Map<String, Unit> = buildList {
        val l = Dimension.LENGTH
        addAll(unit(l, "µm", 1e-6, "um", "micrometer", "micrometre", "micron"))
        addAll(unit(l, "mm", 0.001, "millimeter", "millimetre"))
        addAll(unit(l, "cm", 0.01, "centimeter", "centimetre"))
        addAll(unit(l, "dm", 0.1, "decimeter", "decimetre"))
        addAll(unit(l, "m", 1.0, "meter", "metre", "mtr"))
        addAll(unit(l, "km", 1000.0, "kilometer", "kilometre", "kms", "klick"))
        addAll(unit(l, "in", 0.0254, "inch", "inches", "\""))
        addAll(unit(l, "ft", 0.3048, "foot", "feet", "'"))
        addAll(unit(l, "yd", 0.9144, "yard", "yds"))
        addAll(unit(l, "mi", 1609.344, "mile"))
        addAll(unit(l, "nmi", 1852.0, "nautical mile"))

        val w = Dimension.MASS
        addAll(unit(w, "mg", 1e-6, "milligram", "milligramme"))
        addAll(unit(w, "g", 1e-3, "gram", "gramme", "gr"))
        addAll(unit(w, "kg", 1.0, "kilogram", "kilogramme", "kilo", "kgs"))
        addAll(unit(w, "t", 1000.0, "tonne", "metric ton", "ton"))
        addAll(unit(w, "oz", 0.028349523125, "ounce"))
        addAll(unit(w, "lb", 0.45359237, "pound", "lbs"))
        addAll(unit(w, "st", 6.35029318, "stone"))

        val v = Dimension.VOLUME
        addAll(unit(v, "ml", 0.001, "milliliter", "millilitre", "cc"))
        addAll(unit(v, "cl", 0.01, "centiliter", "centilitre"))
        addAll(unit(v, "dl", 0.1, "deciliter", "decilitre"))
        addAll(unit(v, "L", 1.0, "l", "liter", "litre", "ltr"))
        addAll(unit(v, "m³", 1000.0, "m3", "cubic meter", "cubic metre"))
        addAll(unit(v, "cm³", 0.001, "cm3", "cubic centimeter", "cubic centimetre"))
        addAll(unit(v, "tsp", 0.00492892159375, "teaspoon"))
        addAll(unit(v, "tbsp", 0.01478676478125, "tablespoon"))
        addAll(unit(v, "fl oz", 0.0295735295625, "floz", "fluid ounce"))
        addAll(unit(v, "cup", 0.2365882365))
        addAll(unit(v, "pt", 0.473176473, "pint"))
        addAll(unit(v, "qt", 0.946352946, "quart"))
        addAll(unit(v, "gal", 3.785411784, "gallon"))

        val t = Dimension.TEMPERATURE
        addAll(unit(t, "°C", 1.0, "c", "celsius", "centigrade"))
        addAll(unit(t, "°F", 1.0, "f", "fahrenheit"))
        addAll(unit(t, "K", 1.0, "k", "kelvin"))

        val s = Dimension.SPEED
        addAll(unit(s, "m/s", 1.0, "mps", "meter per second", "metre per second", "meters per second", "metres per second"))
        addAll(unit(s, "ft/s", 0.3048, "fps", "foot per second", "feet per second"))
        addAll(unit(s, "km/h", 1 / 3.6, "kmh", "kph", "kmph", "km per hour", "kilometer per hour", "kilometre per hour", "kilometers per hour", "kilometres per hour"))
        addAll(unit(s, "mph", 0.44704, "mile per hour", "miles per hour", "mi/h"))
        addAll(unit(s, "kn", 1852.0 / 3600, "knot", "kt", "kts"))

        val a = Dimension.AREA
        addAll(unit(a, "m²", 1.0, "m2", "sqm", "square meter", "square metre", "sq m"))
        addAll(unit(a, "cm²", 1e-4, "cm2", "square centimeter", "square centimetre", "sq cm"))
        addAll(unit(a, "in²", 0.00064516, "in2", "square inch", "square inches", "sq in"))
        addAll(unit(a, "yd²", 0.83612736, "yd2", "square yard", "sq yd"))
        addAll(unit(a, "km²", 1e6, "km2", "square kilometer", "square kilometre", "sq km"))
        addAll(unit(a, "ft²", 0.09290304, "ft2", "sqft", "square foot", "square feet", "sq ft"))
        addAll(unit(a, "mi²", 2589988.110336, "mi2", "square mile", "sq mi"))
        addAll(unit(a, "ac", 4046.8564224, "acre"))
        addAll(unit(a, "ha", 10000.0, "hectare"))

        val d = Dimension.DATA
        addAll(unit(d, "bit", 0.125))
        addAll(unit(d, "B", 1.0, "b", "byte"))
        addAll(unit(d, "kB", 1e3, "kb", "kilobyte"))
        addAll(unit(d, "MB", 1e6, "mb", "megabyte"))
        addAll(unit(d, "GB", 1e9, "gb", "gigabyte", "gig"))
        addAll(unit(d, "TB", 1e12, "tb", "terabyte"))
        addAll(unit(d, "KiB", 1024.0, "kib", "kibibyte"))
        addAll(unit(d, "MiB", 1048576.0, "mib", "mebibyte"))
        addAll(unit(d, "GiB", 1073741824.0, "gib", "gibibyte"))

        val time = Dimension.TIME
        addAll(unit(time, "ms", 0.001, "millisecond"))
        addAll(unit(time, "s", 1.0, "sec", "second", "secs"))
        addAll(unit(time, "min", 60.0, "minute", "mins"))
        addAll(unit(time, "h", 3600.0, "hr", "hour", "hrs"))
        addAll(unit(time, "days", 86400.0, "day", "d"))
        addAll(unit(time, "weeks", 604800.0, "week", "wk"))
        addAll(unit(time, "months", 31556952.0 / 12, "month"))
        addAll(unit(time, "years", 31556952.0, "year", "yr"))

        val e = Dimension.ENERGY
        addAll(unit(e, "J", 1.0, "j", "joule"))
        addAll(unit(e, "kJ", 1000.0, "kj", "kilojoule"))
        addAll(unit(e, "cal", 4.184, "calorie"))
        addAll(unit(e, "kcal", 4184.0, "kilocalorie"))
        addAll(unit(e, "kWh", 3.6e6, "kwh", "kilowatt hour"))

        val p = Dimension.PRESSURE
        addAll(unit(p, "Pa", 1.0, "pascal"))
        addAll(unit(p, "kPa", 1e3, "kilopascal"))
        addAll(unit(p, "bar", 1e5))
        addAll(unit(p, "psi", 6894.757293168, "pounds per square inch"))
        addAll(unit(p, "atm", 101325.0, "atmosphere"))

        val w2 = Dimension.POWER
        addAll(unit(w2, "W", 1.0, "w", "watt"))
        addAll(unit(w2, "kW", 1e3, "kilowatt"))
        addAll(unit(w2, "hp", 745.6998715822702, "horsepower", "horse power"))
    }.toMap()

    fun findUnit(raw: String): Unit? {
        val text = raw.trim().lowercase(Locale.ROOT)
            .removePrefix("degrees ").removePrefix("degree ").removePrefix("deg ").removePrefix("°")
            .removePrefix("a ").removePrefix("an ").removePrefix("one ")
            .trim().trimEnd('.')
        if (text.isEmpty()) return null
        units[text]?.let { return it }
        // Plurals: "miles", "inches", "grams".
        if (text.endsWith("es")) units[text.dropLast(2)]?.let { return it }
        if (text.endsWith("s")) units[text.dropLast(1)]?.let { return it }
        return null
    }

    private const val NUMBER = "-?\\d+(?:[.,]\\d+)?"

    /** What's said before the conversion itself: "convert ...", "how tall is ...", "what's ...". */
    private val lead = Regex(
        "^(?:convert|change|calculate|work out|give me|show me|tell me|what is|what are|what's|whats|" +
            "how (?:much|far|long|tall|high|wide|deep|heavy|big|fast|hot|cold|warm|old) (?:is|are|would)) ",
    )

    /** What stands between the two units: "5 inches [to] centimeters", "10 cm [is how many] inches". */
    private val between = Regex(
        " (?:(?:converted |changed )?(?:to|into)|(?:is |are |be )?in(?: to)?|as|=|->|→|" +
            "(?:is|are|equals?|makes?) how (?:many|much)|equals?) ",
    )

    /** "how many centimeters [are there in] 5 inches"; "how many ounces does a pound have". */
    private val howMany = Regex(
        "^how (?:many|much) (.+?) (?:(?:is|are|equals?|makes?(?: up)?|does|do|fit)(?: (?:there )?(?:in|to|per))?|in|per|to) (.+?)(?: (?:have|has|equal|make|contain))?$",
    )
    private val quantity = Regex("^(?:($NUMBER) ?|an? )?(.+)$")

    /** "5 foot 10", "5 feet 10 inches", "5'10\"", "2 pounds 3 ounces": one amount in two units. */
    private val compound = Regex("^($NUMBER) ?([a-z]+|') ?(?:and )?($NUMBER)(?: ?([a-z]+|\"|''))?$")
    private val below = Regex("\\b(?:minus|negative) (?=\\d)")
    private val anHour = Regex("(?<=[a-z]) an? (?=hour|second)")
    private val halfA = Regex("^(?:a )?(half|quarter|third)(?: of)?(?: an?)? ")
    private val threeQuartersOf = Regex("^(?:three|3) quarters of an? ")
    private val parts = mapOf("half" to "0.5 ", "quarter" to "0.25 ", "third" to "0.333333 ")

    /** Speech recognizers sometimes write one unit as two words: "centi meters". */
    private val splitUnit = Regex("\\b(micro|milli|centi|deci|kilo) (?=meter|metre|gram|liter|litre|watt)")

    fun parse(raw: String): Conversion? {
        // Every conversion has at least a unit on each side of something: most requests don't get further.
        if (' ' !in raw) return null
        val text = Spoken.amounts(raw).replace(below, "-").replace(splitUnit, "$1")
        howMany.matchEntire(text)?.let { m -> convertFrom(m.groupValues[2], m.groupValues[1])?.let { return it } }

        val asked = lead.replaceFirst(text, "").removePrefix("the ")
        for (m in generateSequence(between.find(asked)) { between.find(asked, it.range.first + 1) }) {
            val from = asked.substring(0, m.range.first)
            val to = asked.substring(m.range.last + 1).removeSuffix(" be")
            // "centimeters in an inch" asks how many there are in one; "an inch in centimeters" is one inch.
            if (m.value == " in " && onePattern.containsMatchIn(to) && !hasAmount(from)) convertFrom(to, from)?.let { return it }
            convertFrom(from, to)?.let { return it }
        }
        return null
    }

    private val onePattern = Regex("^(?:an?|1) ")
    private fun hasAmount(text: String) = onePattern.containsMatchIn(text) || text.firstOrNull()?.let { it.isDigit() || it == '-' } == true

    /** [spoken] is an amount of something ("5 inches", "half a mile", "an inch", or just "inches": one), [to] a unit. */
    private fun convertFrom(spoken: String, to: String): Conversion? {
        val text = threeQuartersOf.replace(spoken.trim().replace(anHour, " per "), "0.75 ")
            .replace(halfA) { parts.getValue(it.groupValues[1]) }
        val target = to.trim().replace(anHour, " per ").replace("feet and inches", "feet")
        compound.matchEntire(text)?.let { m -> twoUnits(m, target)?.let { return it } }
        val m = quantity.matchEntire(text) ?: return null
        val written = m.groupValues[1]
        // Without an amount, two letters ("c in k") are more likely anything else.
        if (written.isEmpty() && !hasAmount(text) && text.length < 2 && target.length < 2) return null
        return convert(if (written.isEmpty()) 1.0 else amount(written) ?: return null, m.groupValues[2], target)
    }

    /** Both parts of "5 feet 10 inches" in the smaller unit: 70 inches. */
    private fun twoUnits(m: MatchResult, to: String): Conversion? {
        val big = findUnit(m.groupValues[2]) ?: return null
        val smallName = m.groupValues[4].replace("''", "\"").ifEmpty { if (big.symbol == "ft") "in" else return null }
        val small = findUnit(smallName) ?: return null
        if (big.dimension != small.dimension || big.factor <= small.factor || big.dimension == Dimension.TEMPERATURE) return null
        val total = (amount(m.groupValues[1]) ?: return null) * big.factor / small.factor + (amount(m.groupValues[3]) ?: return null)
        return convert(rounded(total).toDouble(), smallName, to)
    }

    private fun amount(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

    fun convert(amount: Double, fromText: String, toText: String): Conversion? {
        var from = findUnit(fromText)
        var to = findUnit(toText)
        // "20 degrees in fahrenheit": of the other scale.
        if (fromText.trim() in setOf("degree", "degrees", "°")) from = when (to?.symbol) {
            "°F" -> units["c"]
            "°C" -> units["f"]
            else -> null
        }
        // "8 ounces in milliliters", "how many ounces in a cup": fluid ounces.
        if (from?.symbol == "oz" && to?.dimension == Dimension.VOLUME) from = units["fl oz"]
        if (to?.symbol == "oz" && from?.dimension == Dimension.VOLUME) to = units["fl oz"]
        // "5k to miles" is a run, not a temperature.
        if (from?.symbol == "K" && to?.dimension == Dimension.LENGTH) from = units["km"]
        if (from == null || to == null || from.dimension != to.dimension || from == to) return null
        val result = if (from.dimension == Dimension.TEMPERATURE) {
            fromKelvin(toKelvin(amount, from.symbol), to.symbol)
        } else {
            amount * from.factor / to.factor
        }
        return Conversion(amount, from, to, result)
    }

    private fun toKelvin(value: Double, symbol: String) = when (symbol) {
        "°C" -> value + 273.15
        "°F" -> (value - 32) * 5 / 9 + 273.15
        else -> value
    }

    private fun fromKelvin(value: Double, symbol: String) = when (symbol) {
        "°C" -> value - 273.15
        "°F" -> (value - 273.15) * 9 / 5 + 32
        else -> value
    }

    private const val SIGNIFICANT_DIGITS = 6
}
