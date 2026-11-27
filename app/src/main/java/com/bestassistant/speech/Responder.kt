package com.bestassistant.speech

import android.content.Context
import com.fastsearch.R
import com.fastsearch.search.Calculator

/**
 * What the assistant says back when no skill does: an app it opens, a sum, or nothing found.
 * Every reply is a fixed sentence template filled in with the facts at hand, so the same request
 * always gets the same kind of answer: no generated text. Each skill says what its requests say.
 */
class Responder(private val strings: () -> Context) {

    private fun s(id: Int, vararg args: Any): String = strings().getString(id, *args)

    fun forApp(label: String) = s(R.string.say_open_app, label)

    fun forCalculation(result: Calculator.Result) = s(R.string.say_calculation, result.formatted)

    fun forNothing(query: String) = s(R.string.say_nothing, query)

    fun forNoApp(name: String) = s(R.string.say_no_app, name)

    fun forFailure(message: String) = message
}
