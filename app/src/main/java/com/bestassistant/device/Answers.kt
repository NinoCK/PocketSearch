package com.bestassistant.device

import com.bestassistant.commands.Command
import com.bestassistant.skills.answer
import com.bestassistant.skills.reply
import com.fastsearch.FastSearchApp

/**
 * The spoken answer to an information request, looked up now: what the overlay shows in a card
 * (weather, Wikipedia, the calendar...), for when there's no card to read from, as in a routine.
 */
class Answers(private val app: FastSearchApp) {

    suspend fun answer(command: Command): String? = app.skills.answer(command) ?: app.skills.reply(command)
}
