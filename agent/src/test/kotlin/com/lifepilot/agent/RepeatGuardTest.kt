package com.lifepilot.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatGuardTest {

    private val sentence = "ඔබට පිළිවෙළක් සකස් කිරීමට මට උදව් කළ හැකිය. මම තවත් උදව් කරන්නම්. "

    @Test
    fun ordinaryTextIsNotALoop() {
        val text = "Start small: pick one habit, do it at the same time each day, and track it. " +
            "Reward yourself after a week, and if you miss a day, just start again the next day."
        for (end in 1..text.length) assertNull(RepeatGuard.loopStart(text.take(end)))
    }

    @Test
    fun aRepeatedSentenceIsCaughtWhereItStarts() {
        val looping = sentence + sentence + sentence
        // Fed piece by piece, as the model writes it.
        val end = (1..looping.length).first { RepeatGuard.loopStart(looping.take(it)) != null }
        val cut = RepeatGuard.loopStart(looping.take(end))!!
        assertEquals(sentence.trimEnd(), looping.take(cut).trimEnd())
    }
}
