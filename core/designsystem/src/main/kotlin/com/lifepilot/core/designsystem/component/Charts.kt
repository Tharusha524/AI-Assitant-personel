package com.lifepilot.core.designsystem.component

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.theme.LpSpacing

/**
 * Thin columns in one colour, one per day (or other step). Tapping a column writes its value in
 * text above the chart, so the number never depends on reading the bar height. Shows nothing when
 * every value is zero; the caller says "nothing yet" instead.
 *
 * Up to [ALL_LABELS_MAX] columns get a label each; longer charts label the first, middle and last.
 */
@Composable
fun LpColumnChart(
    values: List<Long>,
    maxLabel: String,
    hint: String,
    selectedLabel: @Composable (Int) -> String,
    axisLabel: @Composable (Int) -> String,
    description: String,
    modifier: Modifier = Modifier,
    markIndex: Int? = null,
    chartTag: String = "column_chart",
    selectedTag: String = "column_chart_selected",
    resetKey: Any? = null,
) {
    var selected by rememberSaveable(resetKey) { mutableStateOf<Int?>(null) }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: return
    val bar = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
        val index = selected?.takeIf { it in values.indices }
        Text(
            if (index == null) hint else selectedLabel(index),
            style = MaterialTheme.typography.bodySmall,
            color = if (index == null) muted else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(selectedTag),
        )
        Text(maxLabel, style = MaterialTheme.typography.labelSmall, color = muted)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .testTag(chartTag)
                .semantics { contentDescription = description }
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        val i = (offset.x / (size.width.toFloat() / values.size)).toInt().coerceIn(0, values.lastIndex)
                        selected = if (selected == i || values[i] == 0L) null else i
                    }
                },
        ) {
            val slot = size.width / values.size
            val gap = 2.dp.toPx()
            val width = (slot - gap).coerceAtLeast(1f).coerceAtMost(28.dp.toPx())
            val radius = minOf(2.dp.toPx(), width / 2)
            // Faint line at the top value, so the label above has something to belong to.
            drawLine(axis.copy(alpha = 0.5f), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            values.forEachIndexed { i, value ->
                if (value <= 0) return@forEachIndexed
                val h = (value.toFloat() / max * size.height).coerceAtLeast(2.dp.toPx())
                val left = i * slot + (slot - width) / 2
                val color = if (index == null || index == i) bar else bar.copy(alpha = 0.35f)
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
            markIndex?.takeIf { it in values.indices }?.let { m ->
                drawCircle(muted, radius = 2.dp.toPx(), center = Offset(m * slot + slot / 2, size.height + 5.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = LpSpacing.xs)) {
            if (values.size <= ALL_LABELS_MAX) {
                values.indices.forEach { i ->
                    Text(
                        axisLabel(i),
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(axisLabel(0), style = MaterialTheme.typography.labelSmall, color = muted)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(axisLabel((values.size + 1) / 2 - 1), style = MaterialTheme.typography.labelSmall, color = muted)
                }
                Text(axisLabel(values.lastIndex), style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
    }
}

private const val ALL_LABELS_MAX = 12

/**
 * A name and value on one line, a bar sized by [fraction] (0..1) under it, and an optional
 * caption. Used for spending by category and for habit rates. Show the [track] when the bar is
 * a share of a whole (a rate), not when it is only sized against the largest item.
 */
@Composable
fun LpBarRow(label: String, value: String, fraction: Float, modifier: Modifier = Modifier, caption: String? = null, track: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(value, style = MaterialTheme.typography.labelLarge)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .then(if (track) Modifier.background(MaterialTheme.colorScheme.surfaceVariant) else Modifier),
        ) {
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        caption?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
