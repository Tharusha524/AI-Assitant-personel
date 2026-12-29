package com.lifepilot.agent

import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.ReplyLanguage
import com.lifepilot.domain.analytics.DateRange
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportData
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.analytics.previous
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.model.TaskStatus
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AssistantTest {

    private val time = FixedTime()
    private val tasks = FakeTasks()
    private val notes = FakeNotes()
    private val habits = FakeHabits()
    private val focus = FakeFocus()
    private val memories = FakeMemories()
    private val model = FakeModel()
    // The real report maths over the fake tasks; Monday is the first day of the week.
    private val reports = ReportReader { period, offset, now ->
        val range = DateRange.of(period, now.toLocalDate(), DayOfWeek.MONDAY, offset)
        PeriodReport.from(
            period, range, range.previous(period), now, DayOfWeek.MONDAY,
            ReportData(tasks.tasks.value, emptyList(), emptyList(), null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), LifestyleSettings()),
        )
    }
    private val executor = ActionExecutor(tasks, notes, habits, focus, memories, reports, time, com.lifepilot.agent.phone.PhoneActions(com.lifepilot.agent.phone.FakePhone(), time))
    private val assistant = Assistant(model, executor, FakeSettings(), memories, tasks, time, helperFor(model), FakeOnline())

    private val today = LocalDate.of(2026, 12, 26)

    private suspend fun finished(text: String) =
        assistant.respond(text, emptyList()).filterIsInstance<AssistantEvent.Finished>().last()

    @Test
    fun englishReminderCreatesARealTaskWithoutTheModel() = runTest {
        val result = finished("Remind me to study Python tomorrow at 8 PM")

        val task = tasks.tasks.value.single()
        assertEquals("Study Python", task.title)
        assertEquals(today.plusDays(1), task.dueDate)
        assertEquals(LocalTime.of(20, 0), task.dueTime)
        assertEquals(0, task.reminderMinutesBefore)
        assertEquals(ActionExecutor.LABEL_REMINDER_ADDED, result.label)
        assertTrue(result.text, result.text.contains("tomorrow at 8:00 PM"))
        assertTrue(model.requests.isEmpty())
    }

    @Test
    fun sinhalaReminderAnswersInSinhala() = runTest {
        val result = finished("මට හෙට උදේ 8ට මතක් කරන්න.")
        val task = tasks.tasks.value.single()
        assertEquals(today.plusDays(1), task.dueDate)
        assertEquals(LocalTime.of(8, 0), task.dueTime)
        assertTrue(result.text, result.text.startsWith("හරි."))
    }

    @Test
    fun singlishReminderAnswersInSinglish() = runTest {
        val result = finished("Heta ude 8ta mata mathak karanna")
        assertEquals(LocalTime.of(8, 0), tasks.tasks.value.single().dueTime)
        assertTrue(result.text, result.text.startsWith("Hari."))
    }

    @Test
    fun timeThatHasPassedIsRefused() = runTest {
        val result = finished("remind me to call the bank today at 9:00 am")
        assertTrue(tasks.tasks.value.isEmpty())
        assertTrue(result.text, result.text.contains("already passed"))
    }

    @Test
    fun listsTodaysTasks() = runTest {
        finished("add task pay electricity bill today")
        val result = finished("What are my tasks today?")
        assertTrue(result.text, result.text.contains("Pay electricity bill"))
    }

    @Test
    fun modelToolCallRunsTheAction() = runTest {
        model.answer = """{"type":"create_task","title":"Submit assignment","when":"next friday","remind":false}"""
        val result = finished("I need to submit my assignment by next friday")
        val task = tasks.tasks.value.single()
        assertEquals("Submit assignment", task.title)
        assertEquals(LocalDate.of(2027, 1, 1), task.dueDate)
        assertEquals(ActionExecutor.LABEL_TASK_ADDED, result.label)
        assertEquals(1, model.requests.size)
        assertNotNull(model.requests.single().grammar)
    }

    @Test
    fun modelReplyIsStreamedAndNotTreatedAsAnAction() = runTest {
        model.answer = """{"type":"reply","text":"A closure is a function that keeps the variables around it.\nUseful!"}"""
        val events = assistant.respond("what is a closure in JavaScript", emptyList()).toList()
        val streamed = events.filterIsInstance<AssistantEvent.Partial>().joinToString("") { it.text }
        assertEquals("A closure is a function that keeps the variables around it.\nUseful!", streamed)
        val done = events.last() as AssistantEvent.Finished
        assertEquals(streamed, done.text)
        assertNull(done.label)
        assertTrue(tasks.tasks.value.isEmpty())
    }

    @Test
    fun deletingNeedsConfirmation() = runTest {
        finished("add task old plan")
        model.answer = """{"type":"delete_task","query":"old plan"}"""
        val ask = finished("get rid of the old plan task")
        assertNotNull(ask.pending)
        val pending = ask.pending!!
        assertEquals(1, tasks.tasks.value.size) // nothing deleted yet

        val declined = assistant.decline(pending)
        assertEquals(1, tasks.tasks.value.size)
        assertTrue(declined.text.contains("didn't change"))

        assistant.confirm(pending)
        assertTrue(tasks.tasks.value.isEmpty())
    }

    @Test
    fun rememberedFactsReachTheModelLater() = runTest {
        finished("Remember that I study at SLIIT")
        assertEquals("I study at SLIIT", memories.memories.value.single().text)

        model.answer = """{"type":"reply","text":"ok"}"""
        finished("which university do I study at?")
        val system = model.requests.single().messages.first { it.role == ChatRole.SYSTEM }.content
        assertTrue(system.contains("I study at SLIIT"))
    }

    @Test
    fun brokenModelOutputSaysSoInsteadOfPretending() = runTest {
        model.answer = "not json at all"
        val result = finished("do something clever")
        assertTrue(result.text.contains("didn't work"))
        assertTrue(tasks.tasks.value.isEmpty())
    }

    @Test
    fun habitAndFocusActions() = runTest {
        model.answer = """{"type":"log_habit","query":"water"}"""
        finished("I drank my water")
        assertTrue(today in habits.habits.value.single().checks)

        finished("start focus for 50 minutes")
        assertEquals(50, focus.started)
    }

    @Test
    fun ambiguousMatchAsksWhichOne() = runTest {
        finished("add task call Nimal")
        finished("add task call Kamal")
        val result = finished("mark call as done")
        assertTrue(result.text, result.text.startsWith("Which one"))
        assertTrue(tasks.tasks.value.all { it.isOpen })
    }

    @Test
    fun warmUpReadsOnlyTheFixedStartOfARealPrompt() = runTest {
        assistant.warmUp()
        model.answer = """{"type":"reply","text":"Hi"}"""
        finished("tell me a joke")

        val (warm, real) = model.requests
        assertEquals(0, warm.maxTokens)
        assertNull(warm.grammar)
        // The engine reuses the longest shared start, so the warm-up text must be one.
        assertTrue(real.messages.first().content.startsWith(warm.messages.single().content))
    }

    @Test
    fun noWarmUpInBatterySaverOrWithoutAModel() = runTest {
        val saver = FakeSettings().apply { settings.value = settings.value.copy(batterySaver = true) }
        Assistant(model, executor, saver, memories, tasks, time, helperFor(model), FakeOnline()).warmUp()
        Assistant(model, executor, FakeSettings(model = null), memories, tasks, time, helperFor(model), FakeOnline()).warmUp()
        assertTrue(model.requests.isEmpty())
    }

    @Test
    fun dateWordsTheUserNeverSaidAreDropped() = runTest {
        model.answer = """{"type":"create_task","title":"Learn Python","when":"today 7 pm","remind":true}"""
        finished("learning python should be on my list")

        val task = tasks.tasks.value.single()
        assertEquals("Learn Python", task.title)
        assertNull(task.dueDate)
        assertNull(task.reminderMinutesBefore)
    }

    @Test
    fun dateWordsTheUserSaidAreKept() = runTest {
        model.answer = """{"type":"create_task","title":"Call the bank","when":"monday morning","remind":false}"""
        finished("could you put call the bank on my list for Monday morning")

        assertEquals(LocalDate.of(2026, 12, 28), tasks.tasks.value.single().dueDate)
    }

    @Test
    fun aWrongDateFromTheModelIsReplacedByTheUsersOwn() = runTest {
        model.answer = """{"type":"create_task","title":"Buy milk","when":"today","remind":false}"""
        finished("Could you put buy milk on my list for friday")

        val task = tasks.tasks.value.single()
        assertEquals("Buy milk", task.title)
        assertEquals(LocalDate.of(2027, 1, 1), task.dueDate)
    }

    @Test
    fun aReplyThatLoopsIsCutAfterTheFirstTime() = runTest {
        val sentence = "You can plan your day, add tasks and set reminders with me. "
        model.answer = """{"type":"reply","text":"${sentence.repeat(4)}"}"""
        val result = finished("what can you do")

        assertEquals(sentence.trim(), result.text)
    }

    @Test
    fun confirmationsFollowTheReplyLanguageSetting() = runTest {
        val sinhala = FakeSettings().apply { settings.value = settings.value.copy(replyLanguage = ReplyLanguage.SINHALA) }
        val result = Assistant(model, executor, sinhala, memories, tasks, time, helperFor(model), FakeOnline())
            .respond("Remind me to buy rice tomorrow at 8 PM", emptyList()).filterIsInstance<AssistantEvent.Finished>().last()

        assertEquals("Buy rice", tasks.tasks.value.single().title)
        assertTrue(result.text, result.text.any { it in '\u0D80'..'\u0DFF' })
    }

    @Test
    fun tasksWithTheSameNameAreToldApartByTheirDate() = runTest {
        finished("Remind me to buy rice tomorrow at 9 AM")
        finished("Remind me to buy rice on monday at 6 PM")

        model.answer = """{"type":"delete_task","query":"buy rice"}"""
        val ask = finished("delete the buy rice task")
        assertTrue(ask.text, ask.text.contains("Buy rice (tomorrow at 9:00 AM)") && ask.text.contains("Buy rice (Mon 28 Dec at 6:00 PM)"))

        assertEquals(listOf("Buy rice (tomorrow at 9:00 AM)", "Buy rice (Mon 28 Dec at 6:00 PM)"), ask.choices.map { it.label })

        // Tapping a button picks that exact task, with no model involved.
        val tapped = assistant.choose(ask.choices[1])
        val chosen = tapped.pending as PendingAction.DeleteTask
        assertEquals(LocalDate.of(2026, 12, 28), tasks.tasks.value.single { it.id == chosen.taskId }.dueDate)

        // Typing the date also works, even when the model leaves it out of the query.
        val confirm = finished("the one on monday")
        val pending = confirm.pending as PendingAction.DeleteTask
        assertEquals(LocalDate.of(2026, 12, 28), tasks.tasks.value.single { it.id == pending.taskId }.dueDate)
    }

    @Test
    fun howWasMyWeekReadsTheRealReportWithoutTheModel() = runTest {
        tasks.create(com.lifepilot.domain.model.TaskDraft(title = "Gym"))
        tasks.create(com.lifepilot.domain.model.TaskDraft(title = "Read"))
        // Both done this week (Monday 21 – Sunday 27 December); today is Saturday the 26th.
        val doneAt = today.minusDays(1).atTime(9, 0).atZone(ZoneId.of("Asia/Colombo")).toInstant()
        tasks.tasks.value = tasks.tasks.value.map { it.copy(status = TaskStatus.COMPLETED, completedAt = doneAt) }

        val result = finished("How was my week?")
        assertTrue(result.text, result.text.startsWith("This week so far: 2 tasks done"))
        assertTrue(model.requests.isEmpty())

        val last = finished("how was last week")
        assertEquals("Nothing was recorded last week.", last.text)
    }

    @Test
    fun codeModeWarnsAboutDangerousCommands() = kotlinx.coroutines.test.runTest {
        val risky = FakeModel("Use:\n```\ngit reset --hard HEAD\n```")
        val assistant = Assistant(risky, executor, FakeSettings(), memories, tasks, time, helperFor(risky), FakeOnline())
        val done = assistant.respond("undo my last commit", emptyList(), com.lifepilot.agent.knowledge.AssistantMode.CODE)
            .toList().last() as AssistantEvent.Finished
        assertTrue(done.label!!.startsWith("⚠"))
        assertTrue(done.label!!.contains("git reset --hard"))
        assertTrue(risky.requests.single().messages.first().content.contains("developer helper"))
    }

    @Test
    fun filesModeNamesEachDocumentOnceWithItsPages() = kotlinx.coroutines.test.runTest {
        val docs = FakeDocuments()
        docs.put("Biology", listOf("Photosynthesis makes oxygen in the leaves.", "Plants need light and water.", "Photosynthesis also makes glucose for the plant."))
        val grounded = FakeModel("{\"found\": true, \"answer\": \"It makes oxygen [1] and glucose [2].\"}")
        val assistant = Assistant(grounded, executor, FakeSettings(), memories, tasks, time, helperFor(grounded, documents = docs), FakeOnline())
        val done = assistant.respond("What does photosynthesis make?", emptyList(), com.lifepilot.agent.knowledge.AssistantMode.MY_FILES)
            .toList().last() as AssistantEvent.Finished
        assertEquals("From: Biology (p. 1, 3)", done.label)
    }
}
