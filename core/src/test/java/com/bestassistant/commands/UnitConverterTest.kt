package com.bestassistant.commands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UnitConverterTest {

    private fun assertConverts(expected: String, phrase: String) {
        val c = UnitConverter.parse(phrase)
        assertNotNull("not understood: $phrase", c)
        assertEquals(phrase, expected, "${c!!.amount} ${c.from.symbol} = ${c.plainResult} ${c.to.symbol}")
    }

    @Test
    fun unitsInWords() {
        assertConverts("1.0 in = 2.54 cm", "inches to centimeters")
        assertConverts("5.0 cm = 1.9685 in", "five centimeters in inches")
        assertConverts("10.0 mm = 1 cm", "ten millimeters to centimeters")
        assertConverts("10.0 mm = 1 cm", "10 milli meters to centi meters")
    }

    @Test
    fun everyWayToAsk() {
        for (phrase in listOf(
            "how many centimeters is 5 inches", "how many centimeters are there in 5 inches", "5 inches is how many centimeters",
            "how much is 5 inches in centimeters", "what is 5 inches converted to centimeters", "convert 5 inches into centimeters",
        )) assertConverts("5.0 in = 12.7 cm", phrase)
        assertConverts("1.0 in = 2.54 cm", "centimeters in an inch")
        assertConverts("1.0 in = 2.54 cm", "an inch in centimeters")
    }

    @Test
    fun amounts() {
        assertConverts("1000.0 m = 3280.84 ft", "1,000 meters in feet")
        assertConverts("150.0 lb = 68.0389 kg", "one hundred and fifty pounds in kilos")
        assertConverts("2.5 mi = 4.02336 km", "two and a half miles in kilometers")
        assertConverts("0.5 mi = 804.672 m", "half a mile in meters")
        assertConverts("1.5 cup = 354.882 ml", "1 1/2 cups in ml")
        assertConverts("-5.0 °C = 23 °F", "minus 5 celsius in fahrenheit")
        assertConverts("20.0 °C = 68 °F", "20 degrees in fahrenheit")
        assertConverts("70.0 in = 177.8 cm", "5 foot 10 in centimeters")
        assertConverts("70.0 in = 177.8 cm", "5'10\" in cm")
        assertConverts("5.0 km = 3.10686 mi", "5k to miles")
    }

    @Test
    fun notConversions() {
        for (phrase in listOf("inch by inch", "2 apples to oranges", "day to day", "minute to win it", "miles davis", "5 feet apart", "c to k")) {
            assertNull(phrase, UnitConverter.parse(phrase))
        }
    }
}
