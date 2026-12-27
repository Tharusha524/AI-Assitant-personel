package com.lifepilot.agent

import com.lifepilot.agent.knowledge.AssistantMode
import com.lifepilot.agent.knowledge.Grounding
import com.lifepilot.agent.knowledge.plainText
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.RevisionPlanner
import com.lifepilot.agent.knowledge.RevisionSession
import com.lifepilot.agent.knowledge.SourcePicker
import com.lifepilot.agent.knowledge.StudyFormats
import com.lifepilot.agent.knowledge.StudyOutcome
import com.lifepilot.agent.knowledge.StudySource
import com.lifepilot.agent.knowledge.TextEvent
import com.lifepilot.agent.knowledge.TextTask
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.FinishReason
import com.lifepilot.domain.ai.GenerationRequest
import com.lifepilot.domain.ai.GenerationResult
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.ModelUnavailableException
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.model.NoteDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Gives the answers in order; a [FinishReason] instead of text ends that request with it. */
private class ScriptedModel(vararg answers: Any) : LanguageModel {
    private val queue = ArrayDeque(answers.toList())
    val requests = mutableListOf<GenerationRequest>()
    var unavailable = false
    override val state: StateFlow<EngineState> = MutableStateFlow(EngineState.Idle)
    override suspend fun generate(request: GenerationRequest, onText: (String) -> Unit): GenerationResult {
        if (unavailable) throw ModelUnavailableException("No model")
        requests += request
        return when (val next = queue.removeFirstOrNull() ?: "") {
            is FinishReason -> GenerationResult("", next, 0, 0, 0, 1)
            else -> {
                val text = next.toString()
                text.chunked(4).forEach(onText)
                GenerationResult(text, FinishReason.STOP, 100, 10, 0, 1)
            }
        }
    }
    override fun cancel() = Unit
    override suspend fun unload() = Unit
}

class KnowledgeHelperTest {
    private val docs = FakeDocuments()
    private val notes = FakeNotes()
    private val memories = FakeMemories()

    private fun sentences(n: Int, topic: String) = (1..n).joinToString(" ") { "Sentence $it is about $topic and fact number $it." }

    @Test
    fun askUsesOnlyMatchingPartsAndKeepsTheCitedSources() = runTest {
        val id = docs.put("Biology", listOf(sentences(30, "cells"), "Photosynthesis happens in chloroplasts inside leaves."))
        notes.create(NoteDraft(title = "Shopping", body = "Buy rice"))
        val model = ScriptedModel("""{"found": true, "answer": "Photosynthesis happens in chloroplasts [1]."}""")
        val helper = helperFor(model, notes = notes, memories = memories, documents = docs)

        val done = helper.write(TextTask.Ask("where does photosynthesis happen?")).last() as TextEvent.Finished
        assertEquals("Photosynthesis happens in chloroplasts [1].", done.text)
        assertEquals(1, done.sources.size)
        assertEquals(id, done.sources.single().itemId)
        assertEquals(2, done.sources.single().page)
        val prompt = model.requests.single().messages.last().content
        assertTrue(prompt.contains("[1] (document: Biology, page 2)"))
        assertFalse("unrelated note was sent", prompt.contains("Buy rice"))
        assertEquals(ChatRole.SYSTEM, model.requests.single().messages.first().role)
        assertEquals(Grounding.GRAMMAR, model.requests.single().grammar)
    }

    @Test
    fun inventedNamesOrNumbersAreReportedAsNotFound() = runTest {
        docs.put("Biology", listOf("Photosynthesis happens in chloroplasts. Chlorophyll absorbs light. Oxygen is released."))
        val model = ScriptedModel(
            """{"found": true, "answer": "Photosynthesis was discovered by **Virgil von Koenigswald** in 1862 [1]."}""",
            """{"found": true, "answer": "In 1771 it was found [1]."}""",
            """{"found": true, "answer": "Oxygen is released. Chlorophyll absorbs light [1]."}""",
        )
        val helper = helperFor(model, documents = docs)
        assertEquals(TextEvent.Failed(HelperError.NOT_FOUND), helper.write(TextTask.Ask("who discovered photosynthesis?")).last())
        assertEquals(TextEvent.Failed(HelperError.NOT_FOUND), helper.write(TextTask.Ask("when was photosynthesis found?")).last())
        // Names from the sources, and capitals at the start of sentences, are fine.
        assertTrue(helper.write(TextTask.Ask("what does chlorophyll do in photosynthesis?")).last() is TextEvent.Finished)
    }

    @Test
    fun groundingRulesAndPlainText() {
        assertTrue(Grounding.unsupported("Found by Jan Ingenhousz [1].", "plants make sugar"))
        assertFalse(Grounding.unsupported("Leaves use Chlorophyll [2].", "chlorophyll in leaves"))
        assertFalse(Grounding.unsupported("It has two stages.", "two stages"))
        assertTrue(Grounding.unsupported("It takes 45 minutes.", "it takes a while"))
        assertFalse(Grounding.unsupported("ඔක්සිජන් නිකුත් වේ.", "ඔක්සිජන්"))
        assertEquals(null, Grounding.parse("""{"found": false}"""))
        assertEquals("Yes", Grounding.parse("""{"found": true, "answer": " Yes "}"""))
        assertEquals("Bold and\n- item\nTitle", "**Bold** and\n* item\n## Title".plainText())
    }

    @Test
    fun nothingMatchingNeedsNoModelAndNotFoundAnswersShowNoSources() = runTest {
        docs.put("Biology", listOf("Cells divide by mitosis."))
        val model = ScriptedModel("""{"found": false}""")
        val helper = helperFor(model, documents = docs)

        assertEquals(TextEvent.Failed(HelperError.NOT_FOUND), helper.write(TextTask.Ask("volcano eruptions")).last())
        assertTrue(model.requests.isEmpty())

        assertEquals(TextEvent.Failed(HelperError.NOT_FOUND), helper.write(TextTask.Ask("how do cells eat?")).last())
        assertEquals(1, model.requests.size)
    }

    @Test
    fun longDocumentSummaryReadsPartsFromStartToEndAndSaysSo() = runTest {
        val pages = (1..30).map { sentences(12, "chapter $it") }
        val id = docs.put("Long book", pages)
        val model = ScriptedModel("- Point one")
        val events = helperFor(model, documents = docs).write(TextTask.Summary(id)).toList()

        assertEquals(TextEvent.Reading, events.first())
        val done = events.last() as TextEvent.Finished
        assertFalse(done.complete)
        val prompt = model.requests.single().messages.last().content
        assertTrue(prompt.length < 4_500)
        assertTrue(prompt.contains("chapter 1 "))
        assertTrue("the end of the book is read too", prompt.contains("chapter 2") && Regex("chapter (2[5-9]|30)").containsMatchIn(prompt))
    }

    @Test
    fun tooLongPromptIsRetriedWithLessText() = runTest {
        val id = docs.put("Book", (1..10).map { sentences(15, "topic $it") })
        val model = ScriptedModel(FinishReason.PROMPT_TOO_LONG, "- Short summary")
        val done = helperFor(model, documents = docs).write(TextTask.Summary(id)).last() as TextEvent.Finished
        assertEquals("- Short summary", done.text)
        assertEquals(2, model.requests.size)
        assertTrue(model.requests[1].messages.last().content.length < model.requests[0].messages.last().content.length)
    }

    @Test
    fun missingModelAndDeletedDocumentAreReported() = runTest {
        val model = ScriptedModel().apply { unavailable = true }
        val id = docs.put("Doc", listOf("Some text here about things."))
        assertEquals(TextEvent.Failed(HelperError.NO_MODEL), helperFor(model, documents = docs).write(TextTask.StudyNotes(id)).last())
        assertEquals(TextEvent.Failed(HelperError.DOCUMENT_GONE), helperFor(ScriptedModel(), documents = docs).write(TextTask.Summary(99)).last())
    }

    @Test
    fun codeModeHasItsOwnPromptAndNoFileSearch() = runTest {
        notes.create(NoteDraft(title = "SQL join", body = "My notes about SQL join"))
        val model = ScriptedModel("Use ```SELECT * FROM a JOIN b ON a.id = b.a_id```")
        val helper = helperFor(model, notes = notes, documents = docs)
        val history = listOf(Turn(ChatRole.USER, "hi"), Turn(ChatRole.ASSISTANT, "Hello"))

        val done = helper.write(TextTask.Converse(AssistantMode.CODE, "how to SQL join two tables", history)).last() as TextEvent.Finished
        assertTrue(done.sources.isEmpty())
        val messages = model.requests.single().messages
        assertTrue(messages.first().content.contains("developer helper"))
        assertEquals(listOf("hi", "Hello"), messages.drop(1).dropLast(1).map { it.content })
        assertFalse(messages.last().content.contains("My notes"))

        // The study mode does use the user's own notes when they match.
        val study = helperFor(ScriptedModel("A join combines rows."), notes = notes, documents = docs)
        val studied = study.write(TextTask.Converse(AssistantMode.STUDY, "explain SQL join", emptyList())).last() as TextEvent.Finished
        assertEquals(KnowledgeSource.NOTE, studied.sources.single().source)
    }

    @Test
    fun quizKeepsOnlyValidQuestionsAndShufflesOptions() = runTest {
        val raw = """{"questions":[
            {"q":"What makes leaves green?","options":["Chlorophyll","Water","Salt","Sand"],"answer":0},
            {"q":"Broken","options":["A","A","B","C"],"answer":1},
            {"q":"Where is energy made?","options":["Nucleus","Mitochondria","Wall","Vacuole"],"answer":1}
        ]}"""
        val quiz = StudyFormats.parseQuiz(raw, Random(3))
        assertEquals(2, quiz.size)
        assertEquals("Chlorophyll", quiz[0].options[quiz[0].answer])
        assertEquals("Mitochondria", quiz[1].options[quiz[1].answer])
        // Over many questions the right answer is not always in the same place.
        val places = (1..20).map { StudyFormats.parseQuiz(raw, Random(it)).first().answer }.toSet()
        assertTrue(places.size > 1)
    }

    @Test
    fun optionLabelsAreRemovedAndAboveOptionsKeepTheirOrder() {
        val raw = """{"questions":[
            {"q":"Which limit the rate?","options":["a. Light","b. Water","c. Salt","d. All of the above"],"answer":3},
            {"q":"Where?","options":["A) Stroma","(b) Nucleus","3. Wall","Root"],"answer":0}
        ]}"""
        repeat(5) { seed ->
            val quiz = StudyFormats.parseQuiz(raw, Random(seed))
            assertEquals(listOf("Light", "Water", "Salt", "All of the above"), quiz[0].options)
            assertEquals(3, quiz[0].answer)
            assertEquals(setOf("Stroma", "Nucleus", "Wall", "Root"), quiz[1].options.toSet())
            assertEquals("Stroma", quiz[1].options[quiz[1].answer])
        }
    }

    @Test
    fun cutOffAnswersKeepTheFinishedItems() {
        val cut = """{"cards":[{"front":"Cell","back":"The unit of life."},{"front":"Atom","back":"The smal"""
        assertEquals(1, StudyFormats.parseFlashcards(cut).size)
        assertEquals(1, StudyFormats.finishedCount(cut, "cards"))
        assertEquals(listOf("Cells", "Atoms \"and\" bonds"), StudyFormats.parseTopics("""{"topics":["Cells","Atoms \"and\" bonds","""))
        assertTrue(StudyFormats.parseQuiz("nonsense").isEmpty())
    }

    @Test
    fun grammarsAskForExactlyTheCount() {
        val g = StudyFormats.quizGrammar(3)
        assertEquals(3, Regex("\\bitem\\b").findAll(g.lineSequence().first()).count())
        assertTrue(g.contains("[0-3]"))
        assertTrue(StudyFormats.topicsGrammar(2).startsWith("root ::= \"{\" ws \"\\\"topics\\\":\""))
    }

    @Test
    fun studyToolsWorkFromATopicOrADocument() = runTest {
        val cards = """{"cards":[{"front":"Cell","back":"Unit of life."},{"front":"Atom","back":"Smallest part."}]}"""
        val model = ScriptedModel(cards, cards)
        val helper = helperFor(model, documents = docs)
        var progress = 0
        val fromTopic = helper.flashcards(StudySource.Topic("biology basics"), count = 2) { progress = it } as StudyOutcome.Success
        assertEquals(2, fromTopic.value.size)
        assertFalse(fromTopic.fromDocument)
        assertEquals(2, progress)
        assertTrue(model.requests[0].grammar!!.contains("front"))
        assertTrue(model.requests[0].messages.last().content.startsWith("Topic: biology basics"))

        val id = docs.put("Cells", listOf("A cell is the unit of life."))
        val fromDoc = helper.flashcards(StudySource.Document(id), count = 2) as StudyOutcome.Success
        assertTrue(fromDoc.fromDocument)
        assertTrue(model.requests[1].messages.last().content.contains("A cell is the unit of life."))

        assertEquals(StudyOutcome.Failure(HelperError.FAILED), helperFor(ScriptedModel("""{"cards":[]}""")).flashcards(StudySource.Topic("x")))
    }

    @Test
    fun revisionPlanSpreadsTopicsAndKeepsTheLastDayForReview() {
        val today = LocalDate.of(2026, 12, 27)
        val exam = today.plusDays(5)
        assertEquals(4, RevisionPlanner.topicCount(today, exam))
        val plan = RevisionPlanner.plan(listOf("A", "B", "C", "D"), today, exam)
        assertEquals((0L..3L).map { today.plusDays(it) } + exam.minusDays(1), plan.map { it.date })
        assertTrue(plan.last().finalReview)
        assertEquals(listOf("A", "B", "C", "D"), plan.last().topics)

        // More topics than days: some days get two.
        val tight = RevisionPlanner.plan(listOf("A", "B", "C", "D"), today, today.plusDays(3))
        assertEquals(listOf(listOf("A", "B"), listOf("C", "D")), tight.dropLast(1).map { it.topics })
        assertTrue(tight.all { it.date < today.plusDays(3) })

        assertEquals(listOf(RevisionSession(today, listOf("A"), finalReview = true)), RevisionPlanner.plan(listOf("A"), today, today.plusDays(1)))
        assertTrue(RevisionPlanner.plan(listOf("A"), today, today).isEmpty())
        assertEquals(2, RevisionPlanner.topicCount(today, today.plusDays(1)))
        assertEquals(RevisionPlanner.MAX_TOPICS, RevisionPlanner.topicCount(today, today.plusDays(60)))
    }

    @Test
    fun dangerousCommandsAreFound() {
        assertEquals(listOf("git reset --hard"), com.lifepilot.agent.knowledge.DangerCheck.find("Run:\n```\n    git reset --hard HEAD\n```"))
        assertTrue(com.lifepilot.agent.knowledge.DangerCheck.find("git reset --soft HEAD~1").isEmpty())
        assertEquals(listOf("git push --force"), com.lifepilot.agent.knowledge.DangerCheck.find("git push origin main --force"))
        assertEquals(listOf("rm -rf"), com.lifepilot.agent.knowledge.DangerCheck.find("rm -rf build/"))
        assertEquals(listOf("DROP"), com.lifepilot.agent.knowledge.DangerCheck.find("DROP TABLE users;"))
        assertEquals(listOf("DELETE without WHERE"), com.lifepilot.agent.knowledge.DangerCheck.find("DELETE FROM users;"))
        assertTrue(com.lifepilot.agent.knowledge.DangerCheck.find("DELETE FROM users WHERE id = 3;").isEmpty())
        assertEquals(listOf("UPDATE without WHERE"), com.lifepilot.agent.knowledge.DangerCheck.find("UPDATE users SET name = 'a';"))
        assertTrue(com.lifepilot.agent.knowledge.DangerCheck.find("UPDATE users SET name = 'a' WHERE id = 1;").isEmpty())
        assertTrue(com.lifepilot.agent.knowledge.DangerCheck.find("SELECT * FROM a JOIN b ON a.id = b.a_id").isEmpty())
    }

    @Test
    fun devRecipesMatchCommonQuestionsOnly() {
        val r = com.lifepilot.agent.knowledge.DevRecipes
        assertTrue(r.match("How do I undo my last git commit but keep the changes?")!!.text.contains("git reset --soft HEAD~1"))
        assertTrue(r.match("fix the wrong commit message")!!.text.contains("--amend"))
        assertTrue(r.match("what is a left join in sql")!!.text.contains("LEFT JOIN"))
        assertTrue(r.match("git push rejected non-fast-forward")!!.text.contains("pull --rebase"))
        assertEquals(null, r.match("write a kotlin function that reverses a string"))
        assertEquals(null, r.match("why does my git login screen crash"))
        // No recipe tells the user to run a command that deletes work without a warning.
        r.ALL.forEach { recipe ->
            val danger = com.lifepilot.agent.knowledge.DangerCheck.find(recipe.text)
            assertTrue("${recipe.text} -> $danger", danger.isEmpty())
        }
    }

    @Test
    fun codeModeGivesTheModelTheCheckedRecipe() = runTest {
        val model = ScriptedModel("Use:\n```\ngit reset --soft HEAD~1\n```")
        val events = helperFor(model).write(TextTask.Converse(AssistantMode.CODE, "how do i undo my last commit?", emptyList())).toList()
        assertTrue(events.last() is TextEvent.Finished)
        assertTrue(model.requests.single().messages.last().content.contains("git reset --soft HEAD~1"))
    }

    @Test
    fun cutStopsAtSentenceOrWordEdges() {
        val text = "First sentence here. Second sentence is longer than the first one."
        assertEquals("First sentence here. …", SourcePicker.cut(text, 30))
        assertEquals(text, SourcePicker.cut(text, 200))
        assertNull(Regex("Seco$").find(SourcePicker.cut(text, 26)))
    }
}
