package com.bestassistant.skills

import java.util.Locale

/** "Never mind", in answer to a question such as "When is it?". */
private val CANCEL_WORDS = setOf("cancel", "never mind", "nevermind", "forget it", "no", "nothing", "stop")

/** Whether [answer] calls off what PocketSearch was asking about. */
fun isCancel(answer: String, locale: Locale): Boolean = answer.trim().lowercase(locale).trimEnd('.', '!') in CANCEL_WORDS
