package com.lifepilot.agent

import com.lifepilot.agent.knowledge.WebAnswer
import com.lifepilot.agent.knowledge.WebQuestion
import com.lifepilot.agent.phone.FakePhone
import com.lifepilot.agent.phone.PhoneAction
import com.lifepilot.agent.phone.PhoneActions
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.web.LookupResult
import com.lifepilot.domain.web.WebArticle
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Knowledge questions looked up in Wikipedia. The article texts are shortened from the real ones. */
class OnlineAnswerTest {
    private fun article(title: String, text: String) = WebArticle(title, text, "https://en.wikipedia.org/wiki/${title.replace(' ', '_')}")

    private val kidneyDisease = article(
        "Kidney disease",
        "Kidney disease, or renal disease, technically referred to as nephropathy, is damage to or disease of a kidney. " +
            "Nephritis is an inflammatory kidney disease and has several types according to the location of the inflammation. " +
            "Nephrosis is non-inflammatory kidney disease.",
    )
    private val kidneyFailure = article("Kidney failure", "Kidney failure, also known as renal failure, is a medical condition in which the kidneys can no longer adequately filter waste products from the blood.")
    private val everest = article("Mount Everest", "Mount Everest is Earth's highest mountain above sea level. Its elevation (snow height) of 8,848.86 m was most recently established in 2020 by the Chinese and Nepali authorities.")
    private val disaster = article("1996 Mount Everest disaster", "On 10–11 May 1996, eight climbers were caught in a blizzard and died on Mount Everest.")

    private val time = FixedTime()
    private val tasks = FakeTasks()
    private val memories = FakeMemories()
    private val model = FakeModel("""{"type":"reply","text":"My own answer."}""")
    private val phone = FakePhone()
    private val settings = FakeSettings()
    private val online = FakeOnline(LookupResult.Found(listOf(kidneyFailure, kidneyDisease)))
    private val executor = ActionExecutor(tasks, FakeNotes(), FakeHabits(), FakeFocus(), memories, ReportReader { _, _, _ -> error("not used") }, time, PhoneActions(phone, time))
    private val assistant = Assistant(model, executor, settings, memories, tasks, time, helperFor(model), online)

    private suspend fun ask(text: String) = assistant.respond(text, emptyList()).toList().last() as AssistantEvent.Finished

    @Test
    fun nothingIsLookedUpUntilTheUserTurnsItOn() = runTest {
        val answer = ask("what is the kidney problems")
        assertTrue(answer.text, answer.text.startsWith("My own answer.") && "doctor" in answer.text)
        assertTrue(ask("search wikipedia for kidneys").text.startsWith("Looking things up online is off"))
        assertEquals(emptyList<String>(), online.asked)
    }

    @Test
    fun whatIsQuestionsAreAnsweredWithTheArticlesOwnWords() = runTest {
        settings.setOnlineLookup(true)
        val answer = ask("what is the kidney problems")
        assertEquals(listOf("kidney disease"), online.asked)
        assertTrue(answer.text, answer.text.startsWith("Kidney disease, or renal disease"))
        assertTrue(answer.text, answer.text.endsWith("please see a doctor."))
        assertEquals("From Wikipedia: Kidney disease\nhttps://en.wikipedia.org/wiki/Kidney_disease", answer.label)
        assertTrue(model.requests.isEmpty())
    }

    @Test
    fun otherQuestionsAreAnsweredByTheModelFromTheArticle() = runTest {
        settings.setOnlineLookup(true)
        online.result = LookupResult.Found(listOf(disaster, everest))
        model.answer = """{"found": true, "answer": "Mount Everest is 8,848.86 m high [1]."}"""
        val answer = ask("How tall is Mount Everest?")
        assertEquals("Mount Everest", online.asked.single())
        assertEquals("Mount Everest is 8,848.86 m high.", answer.text)
        assertEquals("From Wikipedia: Mount Everest\n${everest.url}", answer.label)
        assertTrue("[1] (document: Mount Everest)" in model.requests.single().messages.last().content)

        // Without a source number, only the article the answer came from is named.
        model.answer = """{"found": true, "answer": "8,848.86 m"}"""
        assertEquals("From Wikipedia: Mount Everest\n${everest.url}", ask("How tall is Mount Everest?").label)

        // A number the article does not have is not believed; the article's own sentence is given.
        model.answer = """{"found": true, "answer": "It is 9,999 m high [1]."}"""
        assertTrue(ask("How tall is Mount Everest?").text.startsWith("Its elevation"))
    }

    @Test
    fun whoIsThePresidentIsAnsweredWithTheName() = runTest {
        settings.setOnlineLookup(true)
        val post = article(
            "President of Sri Lanka",
            "The president of Sri Lanka is the head of state of the Democratic Socialist Republic of Sri Lanka. The powers of the president are set by the current Constitution of Sri Lanka. " +
                "Anura Kumara Dissanayake is the 10th and current president, having assumed office on 23 September 2024.",
        )
        val list = article("List of presidents of Sri Lanka", "The president of Sri Lanka is the elected head of state. The office was created in 1972.")
        online.result = LookupResult.Found(listOf(list, post))
        val answer = ask("who is the president of sri lanka")
        assertTrue(answer.text, answer.text.startsWith("Anura Kumara Dissanayake is the 10th"))
        assertEquals("From Wikipedia: President of Sri Lanka\n${post.url}", answer.label)
        assertTrue(model.requests.isEmpty())
    }

    @Test
    fun withoutInternetTheModelAnswersAndSaysSo() = runTest {
        settings.setOnlineLookup(true)
        online.result = LookupResult.Unavailable
        val answer = ask("what is a kidney")
        assertTrue(answer.text, answer.text.startsWith("My own answer.\n\nI could not reach the internet"))
        assertTrue(answer.text, "doctor" in answer.text)
        assertNull(answer.label)
        assertTrue(ask("look up kidneys on wikipedia").text.startsWith("I could not reach Wikipedia"))
    }

    @Test
    fun whenNothingFitsHeOffersGoogleAndOnlyOpensItAfterYes() = runTest {
        settings.setOnlineLookup(true)
        online.result = LookupResult.Found(listOf(disaster))
        val answer = ask("what is a quokka")
        assertEquals(PendingAction.Phone(PhoneAction.SearchWeb("quokka"), InputLanguage.ENGLISH), answer.pending)
        assertEquals(emptyList<String>(), phone.did)
        assistant.confirm(answer.pending!!)
        assertEquals(listOf("google quokka"), phone.did)
    }

    @Test
    fun peopleTheUserToldAboutAreNotSearchedFor() = runTest {
        settings.setOnlineLookup(true)
        memories.add("Nimal is my football coach")
        ask("who is Nimal")
        assertEquals(emptyList<String>(), online.asked)
    }

    @Test
    fun sinhalaIsLookedUpInTheSinhalaWikipedia() = runTest {
        settings.setOnlineLookup(true)
        online.result = LookupResult.Found(listOf(article("ඩෙංගු", "ඩෙංගු උණ රෝගය වයිරසයක් මගින් බෝවන රෝගයකි. රෝග ලක්ෂණ ලෙස තද උණ ඇති වේ.")))
        val answer = ask("ඩෙංගු කියන්නේ මොකක්ද?")
        assertEquals("ඩෙංගු", online.asked.single())
        assertTrue(answer.text, answer.text.startsWith("ඩෙංගු උණ රෝගය වයිරසයක්") && "වෛද්" in answer.text)
        assertTrue(answer.label!!.startsWith("විකිපීඩියාවෙන්: ඩෙංගු\n"))
    }

    @Test
    fun knowledgeQuestionsAndTheirSearchWords() {
        mapOf(
            "what is the kidney problems" to "kidney disease",
            "What are the symptoms of diabetes?" to "symptoms of diabetes",
            "who invented the telephone" to "invented the telephone",
            "What's photosynthesis" to "photosynthesis",
            "Why is the sky blue?" to "sky blue",
            "how many bones are in the human body" to "bones are in the human body",
            "hey robo, can you tell me what is dengue" to "dengue",
            "tell me about cricket" to "cricket",
            "do you know who is Nelson Mandela" to "Nelson Mandela",
            "define osmosis" to "osmosis",
            "what does photosynthesis mean" to "photosynthesis",
            "how to treat a fever" to "treat a fever",
            "search the internet for black holes" to "black holes",
            "diabetes kiyanne mokakda" to "diabetes",
            "mata cricket gana kiyanna" to "cricket",
            "ශ්‍රී ලංකාවේ අගනුවර මොකක්ද?" to "ශ්‍රී ලංකාවේ අගනුවර",
            "මට වකුගඩු රෝග ගැන කියන්න" to "වකුගඩු රෝග",
        ).forEach { (said, query) -> assertEquals(said, query, WebQuestion.of(said)?.query) }
        assertTrue(WebQuestion.of("what is dengue")!!.definition)
        assertFalse(WebQuestion.of("what is the capital of France")!!.definition)
        assertTrue(WebQuestion.of("වකුගඩු කියන්නේ මොකක්ද")!!.sinhala)
    }

    @Test
    fun nothingAboutTheUserIsAKnowledgeQuestion() {
        listOf(
            "what is my name", "who am i", "how are you", "what is your name", "what's the time", "what is the weather today", "how can I sleep better",
            "what should I eat", "why is my wife angry", "what is that", "how is it going", "what's up", "what is the most beautiful country in the world",
            "what is 25 * 4", "who is 0771234567", "I like cricket", "hello", "thanks", "what is due this week", "how to cook rice", "who is my doctor",
            "oyata kohomada", "mage nama mokakda", "මගේ නම මොකක්ද", "ඔයාගේ නම මොකක්ද", "අද දිනය කීයද", "what is LifePilot",
        ).forEach { assertNull(it, WebQuestion.of(it)) }
    }

    @Test
    fun googleCommandsOpenTheBrowserAndAppsStillOpen() {
        fun parsed(text: String) = (CommandParser.parse(text) as? AgentAction.Phone)?.action
        assertEquals(PhoneAction.SearchWeb("kidney problems"), parsed("search google for kidney problems"))
        assertEquals(PhoneAction.SearchWeb("cheap phones"), parsed("google cheap phones"))
        assertEquals(PhoneAction.SearchWeb("cheap phones"), parsed("search cheap phones on google"))
        assertEquals(PhoneAction.OpenApp("google maps"), parsed("open google maps"))
        assertNull(parsed("google is slow today"))
    }

    @Test
    fun sentencesAreKeptWhole() {
        assertEquals(
            listOf("Dr. Smith (born 1950) found it.", "It is 3.5 m long.", "See vs. others."),
            WebAnswer.sentences("Dr. Smith ( ; listen) (born 1950) found it. It is 3.5 m long.\nSee vs. others."),
        )
        assertNotNull(WebAnswer.definition(WebQuestion.of("what is mount everest")!!, listOf(disaster, everest))?.takeIf { it.article == everest })
    }
}
