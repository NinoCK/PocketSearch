package com.bestassistant.skills

import java.util.Locale

/** "Never mind" in answer to a question back ("When should I remind you?", "What is it called?"). */
fun isCancel(answer: String, locale: Locale): Boolean = answer.trim().lowercase(locale).trimEnd('.', '!') in CANCEL_WORDS

private val CANCEL_WORDS = setOf("cancel", "never mind", "nevermind", "forget it", "no", "nothing", "stop")
