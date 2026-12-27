package com.lifepilot.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private fun create(text: String) = CommandParser.parse(text) as AgentAction.CreateTask

    @Test
    fun englishReminders() {
        val a = create("Remind me to study Python tomorrow at 8 PM.")
        assertTrue(a.remind)
        assertEquals("study Python tomorrow at 8 PM.", a.title)
        assertTrue(create("Create a reminder for tomorrow at 8 AM").remind)
        assertTrue(create("please remind me about the meeting at 3pm").remind)
    }

    @Test
    fun singlishAndSinhalaReminders() {
        val singlish = create("Heta ude 8ta mata mathak karanna")
        assertTrue(singlish.remind)
        assertEquals("Heta ude 8ta", singlish.title.trim())

        val sinhala = create("මට හෙට උදේ 8ට මතක් කරන්න.")
        assertTrue(sinhala.remind)
        assertEquals("හෙට උදේ 8ට .", sinhala.title.trim().replace(Regex("\\s+"), " "))
    }

    @Test
    fun tasksWithoutReminder() {
        val a = create("add task buy milk")
        assertEquals("buy milk", a.title)
        assertEquals(false, a.remind)
        assertEquals(false, create("task ekak danna bill eka gewanna").remind)
    }

    @Test
    fun questionsAreNotReminders() {
        assertNull(CommandParser.parse("remind me what a closure is"))
        assertNull(CommandParser.parse("What is the capital of Japan?"))
        assertNull(CommandParser.parse("explain recursion"))
    }

    @Test
    fun listingTasksInThreeLanguages() {
        assertEquals(AgentAction.ListTasks(TaskRange.TODAY), CommandParser.parse("What are my tasks today?"))
        assertEquals(AgentAction.ListTasks(TaskRange.TOMORROW), CommandParser.parse("show me tomorrow's tasks"))
        assertEquals(AgentAction.ListTasks(TaskRange.WEEK), CommandParser.parse("what's on my agenda this week"))
        assertEquals(AgentAction.ListTasks(TaskRange.TODAY), CommandParser.parse("Ada mage wada monawada?"))
        assertEquals(AgentAction.ListTasks(TaskRange.TODAY), CommandParser.parse("අද මගේ වැඩ මොනවාද?"))
        assertEquals(AgentAction.ListTasks(TaskRange.TOMORROW), CommandParser.parse("heta wada monawada"))
    }

    @Test
    fun notesMemoryFocusAndCompletion() {
        assertEquals(AgentAction.CreateNote("wifi password is on the fridge"), CommandParser.parse("note: wifi password is on the fridge"))
        assertEquals(AgentAction.Remember("my exam is in March"), CommandParser.parse("Remember that my exam is in March"))
        assertEquals(AgentAction.StartFocus(25), CommandParser.parse("start a focus timer"))
        assertEquals(AgentAction.StartFocus(45), CommandParser.parse("start focus for 45 minutes"))
        assertEquals(AgentAction.CompleteTask("buy milk"), CommandParser.parse("mark buy milk as done"))
        assertEquals(AgentAction.CompleteTask("report"), CommandParser.parse("I finished the report"))
    }

    @Test
    fun finishingSomethingLaterIsNotCompletion() {
        // A plan, not a "done": goes to the model.
        assertNull(CommandParser.parse("finish the report by friday"))
    }

    @Test
    fun weekSummaryInThreeLanguages() {
        assertEquals(AgentAction.WeekSummary(lastWeek = false), CommandParser.parse("How was my week?"))
        assertEquals(AgentAction.WeekSummary(lastWeek = false), CommandParser.parse("show my weekly report"))
        assertEquals(AgentAction.WeekSummary(lastWeek = true), CommandParser.parse("how was last week"))
        assertEquals(AgentAction.WeekSummary(lastWeek = true), CommandParser.parse("giya sathiya kohomada"))
        assertEquals(AgentAction.WeekSummary(lastWeek = false), CommandParser.parse("mage sathiya kohomada"))
        assertEquals(AgentAction.WeekSummary(lastWeek = true), CommandParser.parse("පසුගිය සතිය කොහොමද?"))
        // Still a task list, not a summary.
        assertEquals(AgentAction.ListTasks(TaskRange.WEEK), CommandParser.parse("what's on my agenda this week"))
    }
}
