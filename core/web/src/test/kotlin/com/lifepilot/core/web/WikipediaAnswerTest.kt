package com.lifepilot.core.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikipediaAnswerTest {
    private fun page(title: String, index: Int, extract: String = "Text about $title.", more: String = "") =
        """{"pageid":$index,"title":"$title","index":$index,"extract":"$extract","fullurl":"https://en.wikipedia.org/wiki/$title"$more}"""

    @Test
    fun articlesComeInSearchOrderWithoutListPages() {
        val body = """{"batchcomplete":true,"query":{"pages":[
            ${page("Nephrology", 3)},${page("Kidney", 1)},${page("Kidney_(list)", 2, more = ""","pageprops":{"disambiguation":""}""")},${page("Empty", 4, extract = "")}
        ]}}"""
        val articles = WikipediaAnswer.parse(body)!!
        assertEquals(listOf("Kidney", "Nephrology"), articles.map { it.title })
        assertEquals("https://en.wikipedia.org/wiki/Kidney", articles.first().url)
    }

    @Test
    fun nothingFoundIsNotAnError() = assertEquals(emptyList<Any>(), WikipediaAnswer.parse("""{"batchcomplete":true}"""))

    @Test
    fun wrongAnswersAreRefused() {
        assertNull(WikipediaAnswer.parse("<html>Please log in to this Wi-Fi</html>"))
        assertNull(WikipediaAnswer.parse("""{"error":{"code":"ratelimited"}}"""))
        assertNull(WikipediaAnswer.parse("""{"query":{"pages":"x"}}"""))
    }

    @Test
    fun onlyTheSearchWordsAreInTheAddress() {
        val address = WikipediaLookup.address("kidney disease & more", sinhala = false)
        assertTrue(address, address.startsWith("https://en.wikipedia.org/w/api.php?"))
        assertTrue(address, "gsrsearch=kidney+disease+%26+more&" in address)
        assertTrue(WikipediaLookup.address("වකුගඩු", sinhala = true).startsWith("https://si.wikipedia.org/"))
    }
}
