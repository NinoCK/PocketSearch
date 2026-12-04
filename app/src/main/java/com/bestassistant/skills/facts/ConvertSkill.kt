package com.bestassistant.skills.facts

import com.bestassistant.commands.Command
import com.bestassistant.commands.match.KnowledgeMatchers
import com.bestassistant.commands.UnitConverter
import com.bestassistant.commands.route.Matcher
import com.bestassistant.integration.Step
import com.bestassistant.skills.Kind
import com.bestassistant.skills.Requirement
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.fastsearch.R
import com.fastsearch.data.Contact

/** "5 km in miles", "how many ounces in a pound": the conversion, on screen and read out in words. */
class ConvertSkill(private val host: SkillHost) : Skill<Command.Convert> {

    override val id = "convert"
    override val type = Command.Convert::class
    override val matchers: List<Matcher> = listOf(KnowledgeMatchers.conversion)
    override val kind = Kind.INFORMATION

    override fun needs(c: Command.Convert): Set<Requirement> = emptySet()

    // Shown in its row: nothing to run.
    override fun plan(c: Command.Convert, contact: Contact?): Step = Step.Done(null)

    /** "5 kilometers is 3.11 miles." */
    override fun reply(c: Command.Convert, contact: Contact?): String {
        val conversion = c.conversion
        return host.texts.get(
            R.string.say_conversion,
            conversion.formattedAmount(),
            unitName(conversion.from, conversion.amount),
            conversion.formattedResult(),
            unitName(conversion.to, conversion.result),
        )
    }

    /** Units read as words ("3.1 miles"), singular for exactly one. */
    private fun unitName(unit: UnitConverter.Unit, amount: Double): String {
        val (one, many) = unitNames[unit.symbol] ?: return unit.symbol
        return if (amount == 1.0) one else many
    }

    private companion object {
        val unitNames = mapOf(
            "µm" to ("micrometer" to "micrometers"), "dm" to ("decimeter" to "decimeters"),
            "cm³" to ("cubic centimeter" to "cubic centimeters"), "cm²" to ("square centimeter" to "square centimeters"),
            "in²" to ("square inch" to "square inches"), "yd²" to ("square yard" to "square yards"),
            "ft/s" to ("foot per second" to "feet per second"), "months" to ("month" to "months"),
            "Pa" to ("pascal" to "pascals"), "kPa" to ("kilopascal" to "kilopascals"), "bar" to ("bar" to "bar"),
            "psi" to ("PSI" to "PSI"), "atm" to ("atmosphere" to "atmospheres"),
            "W" to ("watt" to "watts"), "kW" to ("kilowatt" to "kilowatts"), "hp" to ("horsepower" to "horsepower"),
            "mm" to ("millimeter" to "millimeters"), "cm" to ("centimeter" to "centimeters"), "m" to ("meter" to "meters"),
            "km" to ("kilometer" to "kilometers"), "in" to ("inch" to "inches"), "ft" to ("foot" to "feet"),
            "yd" to ("yard" to "yards"), "mi" to ("mile" to "miles"), "nmi" to ("nautical mile" to "nautical miles"),
            "mg" to ("milligram" to "milligrams"), "g" to ("gram" to "grams"), "kg" to ("kilogram" to "kilograms"),
            "t" to ("tonne" to "tonnes"), "oz" to ("ounce" to "ounces"), "lb" to ("pound" to "pounds"), "st" to ("stone" to "stone"),
            "ml" to ("milliliter" to "milliliters"), "cl" to ("centiliter" to "centiliters"), "dl" to ("deciliter" to "deciliters"),
            "L" to ("liter" to "liters"), "m³" to ("cubic meter" to "cubic meters"), "tsp" to ("teaspoon" to "teaspoons"),
            "tbsp" to ("tablespoon" to "tablespoons"), "fl oz" to ("fluid ounce" to "fluid ounces"), "cup" to ("cup" to "cups"),
            "pt" to ("pint" to "pints"), "qt" to ("quart" to "quarts"), "gal" to ("gallon" to "gallons"),
            "°C" to ("degree Celsius" to "degrees Celsius"), "°F" to ("degree Fahrenheit" to "degrees Fahrenheit"),
            "K" to ("kelvin" to "kelvin"), "m/s" to ("meter per second" to "meters per second"),
            "km/h" to ("kilometer per hour" to "kilometers per hour"), "mph" to ("mile per hour" to "miles per hour"),
            "kn" to ("knot" to "knots"), "m²" to ("square meter" to "square meters"), "km²" to ("square kilometer" to "square kilometers"),
            "ft²" to ("square foot" to "square feet"), "mi²" to ("square mile" to "square miles"), "ac" to ("acre" to "acres"),
            "ha" to ("hectare" to "hectares"), "bit" to ("bit" to "bits"), "B" to ("byte" to "bytes"), "kB" to ("kilobyte" to "kilobytes"),
            "MB" to ("megabyte" to "megabytes"), "GB" to ("gigabyte" to "gigabytes"), "TB" to ("terabyte" to "terabytes"),
            "KiB" to ("kibibyte" to "kibibytes"), "MiB" to ("mebibyte" to "mebibytes"), "GiB" to ("gibibyte" to "gibibytes"),
            "ms" to ("millisecond" to "milliseconds"), "s" to ("second" to "seconds"), "min" to ("minute" to "minutes"),
            "h" to ("hour" to "hours"), "days" to ("day" to "days"), "weeks" to ("week" to "weeks"), "years" to ("year" to "years"),
            "J" to ("joule" to "joules"), "kJ" to ("kilojoule" to "kilojoules"), "cal" to ("calorie" to "calories"),
            "kcal" to ("kilocalorie" to "kilocalories"), "kWh" to ("kilowatt hour" to "kilowatt hours"),
        )
    }
}
