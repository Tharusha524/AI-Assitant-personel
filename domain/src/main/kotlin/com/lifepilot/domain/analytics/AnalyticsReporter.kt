package com.lifepilot.domain.analytics

import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.lifestyle.LifestyleRepository
import com.lifepilot.domain.repository.FocusRepository
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.ZonedDateTime
import javax.inject.Inject

/** Reads one report. The assistant takes this, so its tests can hand it a fixed report. */
fun interface ReportReader {
    suspend fun read(period: ReportPeriod, offset: Int, now: ZonedDateTime): PeriodReport
}

/**
 * Builds [PeriodReport]s from the app's own repositories. The Insights screen, the weekly report
 * notification and the assistant all use this, so they always agree. It only reads.
 */
class AnalyticsReporter @Inject constructor(
    private val tasks: TaskRepository,
    private val habits: HabitRepository,
    private val focus: FocusRepository,
    private val money: MoneyRepository,
    private val lifestyle: LifestyleRepository,
    private val preferences: UserPreferencesRepository,
) : ReportReader {
    /** The report for the [period] at [offset] from the one containing [now], kept up to date. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(period: ReportPeriod, offset: Int, now: ZonedDateTime): Flow<PeriodReport> =
        preferences.preferences
            .map { Settings(it.firstDayOfWeek, it.currencyCode != null, it.lifestyle) }
            .distinctUntilChanged()
            .flatMapLatest { settings ->
                val range = DateRange.of(period, now.toLocalDate(), settings.firstDayOfWeek, offset)
                val previous = range.previous(period)
                val productivity = combine(tasks.observeTasks(), habits.observeHabits(), focus.observeSessions()) { t, h, f -> Triple(t, h, f) }
                val moneyData: Flow<MoneyData?> = if (settings.hasCurrency) {
                    combine(money.observeEntries(previous.start, range.end), money.observeCategories()) { e, c -> MoneyData(e, c) }
                } else {
                    flowOf(null)
                }
                val body = combine(
                    lifestyle.observeWater(range.start, range.end),
                    lifestyle.observeExercise(range.start, range.end),
                    lifestyle.observeSleep(range.start, range.end),
                ) { w, e, s -> Triple(w, e, s) }
                val medicine = combine(lifestyle.observeMedications(), lifestyle.observeDoses(range.start, range.end)) { m, d -> m to d }
                combine(productivity, moneyData, body, medicine) { (t, h, f), m, (w, e, s), (meds, doses) ->
                    PeriodReport.from(
                        period, range, previous, now, settings.firstDayOfWeek,
                        ReportData(t, h, f, m, w, e, s, meds, doses, settings.lifestyle),
                    )
                }
            }

    /** One report, read once. */
    suspend fun report(period: ReportPeriod, offset: Int, now: ZonedDateTime): PeriodReport = observe(period, offset, now).first()

    override suspend fun read(period: ReportPeriod, offset: Int, now: ZonedDateTime): PeriodReport = report(period, offset, now)

    private data class Settings(
        val firstDayOfWeek: java.time.DayOfWeek,
        val hasCurrency: Boolean,
        val lifestyle: com.lifepilot.domain.lifestyle.LifestyleSettings,
    )
}
