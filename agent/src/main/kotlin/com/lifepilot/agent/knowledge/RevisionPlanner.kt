package com.lifepilot.agent.knowledge

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One study day of a revision plan. The last one before the exam is a review of everything. */
data class RevisionSession(val date: LocalDate, val topics: List<String>, val finalReview: Boolean = false)

/**
 * Spreads topics over the days before an exam. The dates are worked out here, never by the
 * model: the model only suggests the topics.
 */
object RevisionPlanner {
    /** Days from [today] to the day before [exam]; 0 if the exam is today or past. */
    fun studyDays(today: LocalDate, exam: LocalDate): Int = ChronoUnit.DAYS.between(today, exam).toInt().coerceAtLeast(0)

    /** How many topics to ask for: one per day, the last day kept for review, 2 to 6. */
    fun topicCount(today: LocalDate, exam: LocalDate): Int = (studyDays(today, exam) - 1).coerceIn(2, MAX_TOPICS)

    fun plan(topics: List<String>, today: LocalDate, exam: LocalDate): List<RevisionSession> {
        val days = studyDays(today, exam)
        if (days == 0 || topics.isEmpty()) return emptyList()
        if (days == 1) return listOf(RevisionSession(today, topics, finalReview = true))
        // Keep the last day for review; spread the topics evenly over the others.
        val studyDays = days - 1
        val sessions = if (topics.size <= studyDays) {
            topics.mapIndexed { i, topic -> RevisionSession(today.plusDays((i.toLong() * studyDays) / topics.size), listOf(topic)) }
        } else {
            topics.withIndex().groupBy { (i, _) -> i * studyDays / topics.size }
                .map { (day, group) -> RevisionSession(today.plusDays(day.toLong()), group.map { it.value }) }
        }
        return sessions + RevisionSession(exam.minusDays(1), topics, finalReview = true)
    }

    const val MAX_TOPICS = 6
}
