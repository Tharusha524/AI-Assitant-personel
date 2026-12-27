package com.lifepilot.feature.analytics

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.util.MoneyFormat
import com.lifepilot.domain.analytics.Highlight
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Words for one highlight; null when it cannot be shown (money without a currency). */
@Composable
internal fun highlightText(h: Highlight, money: MoneyFormat?, locale: Locale): String? = when (h) {
    is Highlight.TasksDone -> when {
        h.before == 0 -> stringResource(R.string.feature_analytics_hl_tasks, h.count)
        h.count > h.before -> stringResource(R.string.feature_analytics_hl_tasks_up, h.count, h.before)
        h.count < h.before -> stringResource(R.string.feature_analytics_hl_tasks_down, h.count, h.before)
        else -> stringResource(R.string.feature_analytics_hl_tasks_same, h.count)
    }
    is Highlight.BestDay -> stringResource(
        R.string.feature_analytics_hl_best_day,
        h.date.format(DateTimeFormatter.ofPattern("EEEE", locale)),
        h.tasks,
    )
    is Highlight.FocusTime -> when {
        h.before == 0L || h.minutes == h.before -> stringResource(R.string.feature_analytics_hl_focus, duration(h.minutes))
        h.minutes > h.before -> stringResource(R.string.feature_analytics_hl_focus_up, duration(h.minutes), duration(h.before))
        else -> stringResource(R.string.feature_analytics_hl_focus_down, duration(h.minutes), duration(h.before))
    }
    is Highlight.StrongHabit -> stringResource(R.string.feature_analytics_hl_strong_habit, h.title, h.percent)
    is Highlight.WeakHabit -> stringResource(R.string.feature_analytics_hl_weak_habit, h.title, h.percent)
    is Highlight.Spending -> money?.let {
        when {
            h.before == 0L || h.amount == h.before -> stringResource(R.string.feature_analytics_hl_spent, it.format(h.amount))
            h.amount > h.before -> stringResource(R.string.feature_analytics_hl_spent_up, it.format(h.amount), it.format(h.before))
            else -> stringResource(R.string.feature_analytics_hl_spent_down, it.format(h.amount), it.format(h.before))
        }
    }
    is Highlight.WaterGoal -> stringResource(R.string.feature_analytics_hl_water, h.days, h.of)
    is Highlight.ShortSleep -> stringResource(R.string.feature_analytics_hl_short_sleep, duration(h.averageMinutes.toLong()))
    is Highlight.Overdue -> stringResource(R.string.feature_analytics_hl_overdue, h.count)
}
