package com.lifepilot.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenAnswerTest {

    @Test
    fun shortAnswersAreYesOrNo() {
        listOf("Yes.", "yeah", "OK do it", "Sure!", "ow", "හරි").forEach { assertEquals(it, true, SpokenAnswer.of(it)) }
        listOf("No", "no thanks", "Cancel.", "don't", "එපා", "never mind").forEach { assertEquals(it, false, SpokenAnswer.of(it)) }
    }

    @Test
    fun longerSentencesAreNewRequests() {
        assertNull(SpokenAnswer.of("remind me to call amma tomorrow"))
        assertNull(SpokenAnswer.of("yes and also add milk to my shopping list"))
        assertNull(SpokenAnswer.of("nothing"))
        assertNull(SpokenAnswer.of("notes"))
        assertNull(SpokenAnswer.of(""))
    }
}
