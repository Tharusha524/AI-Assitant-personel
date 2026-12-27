package com.lifepilot.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.component.LpBarRow
import com.lifepilot.core.designsystem.component.LpColumnChart
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.MoneyFormat
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.finance.CategoryTotal
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Spending per day of the month, on the shared column chart. Tapping a day shows its total. */
@Composable
fun DailySpendingChart(daily: List<Long>, month: YearMonth, today: Int?, money: MoneyFormat, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val max = daily.maxOrNull() ?: 0L
    LpColumnChart(
        values = daily,
        maxLabel = money.format(max),
        hint = stringResource(R.string.feature_finance_by_day_tap),
        selectedLabel = { day ->
            stringResource(
                R.string.feature_finance_day_total,
                month.atDay(day + 1).format(DateTimeFormatter.ofPattern("d MMM", locale)),
                money.format(daily[day]),
            )
        },
        axisLabel = { (it + 1).toString() },
        description = "Spending by day",
        modifier = modifier,
        markIndex = today?.minus(1),
        chartTag = "money_daily_chart",
        selectedTag = "money_day_total",
        resetKey = month,
    )
}

/** Each category's spending as a bar sized against the largest one, with the amount written out. */
@Composable
fun CategoryBars(totals: List<CategoryTotal>, total: Long, money: MoneyFormat, modifier: Modifier = Modifier) {
    val max = totals.maxOfOrNull { it.amount }?.takeIf { it > 0 } ?: return
    val noCategory = stringResource(R.string.feature_finance_no_category)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
        totals.forEach { item ->
            LpBarRow(
                label = item.category?.name ?: noCategory,
                value = money.format(item.amount),
                fraction = item.amount.toFloat() / max,
                caption = stringResource(R.string.feature_finance_share, if (total > 0) (item.amount * 100 / total).toInt() else 0),
                modifier = Modifier.testTag("money_category_${item.category?.id ?: 0}"),
            )
        }
    }
}
