package com.lifepilot.feature.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.finance.CategoryTotal
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Spending per day as thin columns in one colour. Tapping a column shows that day's total in
 * text above the chart, so the number never depends on reading the bar height.
 */
@Composable
fun DailySpendingChart(daily: List<Long>, month: YearMonth, today: Int?, money: MoneyFormat, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(month) { mutableStateOf<Int?>(null) }
    val locale = currentLocale()
    val max = daily.maxOrNull()?.takeIf { it > 0 } ?: return
    val bar = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    val todayMark = MaterialTheme.colorScheme.onSurfaceVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
        val day = selected
        Text(
            if (day == null) {
                stringResource(R.string.feature_finance_by_day_tap)
            } else {
                stringResource(
                    R.string.feature_finance_day_total,
                    month.atDay(day + 1).format(DateTimeFormatter.ofPattern("d MMM", locale)),
                    money.format(daily[day]),
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (day == null) muted else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("money_day_total"),
        )
        Text(money.format(max), style = MaterialTheme.typography.labelSmall, color = muted)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .testTag("money_daily_chart")
                .semantics { contentDescription = "Spending by day" }
                .pointerInput(daily) {
                    detectTapGestures { offset ->
                        val i = (offset.x / (size.width.toFloat() / daily.size)).toInt().coerceIn(0, daily.lastIndex)
                        selected = if (selected == i || daily[i] == 0L) null else i
                    }
                },
        ) {
            val slot = size.width / daily.size
            val gap = 2.dp.toPx()
            val width = (slot - gap).coerceAtLeast(1f)
            val radius = minOf(2.dp.toPx(), width / 2)
            // Faint line at the top value, so the label above has something to belong to.
            drawLine(axis.copy(alpha = 0.5f), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            daily.forEachIndexed { i, amount ->
                if (amount <= 0) return@forEachIndexed
                val h = (amount.toFloat() / max * size.height).coerceAtLeast(2.dp.toPx())
                val left = i * slot + gap / 2
                val color = if (selected == null || selected == i) bar else bar.copy(alpha = 0.35f)
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = left, top = size.height - h, right = left + width, bottom = size.height,
                            topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                        ),
                    )
                }
                drawPath(path, color)
            }
            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            today?.let { t ->
                val x = (t - 1) * slot + slot / 2
                drawCircle(todayMark, radius = 2.dp.toPx(), center = Offset(x, size.height + 5.dp.toPx()))
            }
        }
        // Day numbers under the first, middle and last columns.
        Row(Modifier.fillMaxWidth().padding(top = LpSpacing.xs)) {
            Text("1", style = MaterialTheme.typography.labelSmall, color = muted)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(((daily.size + 1) / 2).toString(), style = MaterialTheme.typography.labelSmall, color = muted)
            }
            Text(daily.size.toString(), style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}

/** Each category's spending as a bar sized against the largest one, with the amount written out. */
@Composable
fun CategoryBars(totals: List<CategoryTotal>, total: Long, money: MoneyFormat, modifier: Modifier = Modifier) {
    val max = totals.maxOfOrNull { it.amount }?.takeIf { it > 0 } ?: return
    val noCategory = stringResource(R.string.feature_finance_no_category)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
        totals.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs), modifier = Modifier.testTag("money_category_${item.category?.id ?: 0}")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.category?.name ?: noCategory,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(money.format(item.amount), style = MaterialTheme.typography.labelLarge)
                }
                Box(
                    Modifier
                        .fillMaxWidth((item.amount.toFloat() / max).coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    stringResource(R.string.feature_finance_share, if (total > 0) (item.amount * 100 / total).toInt() else 0),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

