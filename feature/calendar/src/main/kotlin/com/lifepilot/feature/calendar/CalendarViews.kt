package com.lifepilot.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.component.TaskRow
import com.lifepilot.core.designsystem.component.color
import com.lifepilot.core.designsystem.component.dueDateLabel
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.domain.model.CalendarEntry
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.durationMinutes
import com.lifepilot.domain.model.toMinuteOfDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private val listPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp)

// ---------------------------------------------------------------- Month

@Composable
internal fun MonthView(
    state: CalendarUiState,
    is24: Boolean,
    onSelect: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
) {
    val dayEntries = state.byDay[state.selected].orEmpty()
    LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        item(key = "grid") { MonthGrid(state, onSelect) }
        item(key = "day_header") {
            DayHeader(
                date = state.selected,
                today = state.today,
                count = dayEntries.size,
                action = stringResource(R.string.feature_calendar_open_day),
                onAction = { onOpenDay(state.selected) },
            )
        }
        if (dayEntries.isEmpty()) {
            item(key = "day_empty") { Hint(stringResource(R.string.feature_calendar_nothing_on_day)) }
        }
        entryItems(dayEntries, state, is24, onOpenTask, onToggleDone, keyPrefix = "m")
    }
}

@Composable
private fun MonthGrid(state: CalendarUiState, onSelect: (LocalDate) -> Unit) {
    val locale = currentLocale()
    Column(Modifier.padding(vertical = LpSpacing.s)) {
        WeekdayLetters(state.from)
        (0 until MONTH_GRID_DAYS / 7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { col ->
                    val date = state.from.plusDays((week * 7 + col).toLong())
                    DayCell(
                        date = date,
                        entries = state.byDay[date].orEmpty(),
                        inMonth = date.month == state.selected.month,
                        isToday = date == state.today,
                        isSelected = date == state.selected,
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** One narrow weekday name per column, starting at [firstDate]. Screen readers skip it; each cell says its own date. */
@Composable
private fun WeekdayLetters(firstDate: LocalDate) {
    val locale = currentLocale()
    Row(Modifier.fillMaxWidth()) {
        (0L until 7L).forEach { offset ->
            Text(
                firstDate.plusDays(offset).dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    entries: List<CalendarEntry>,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val count = entries.size
    val description = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)) + ", " +
        pluralStringResource(R.plurals.feature_calendar_task_count, count, count)
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .aspectRatio(0.9f)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            }
            .testTag("day_${date}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = LpSpacing.xs)
                .size(32.dp)
                .background(
                    when {
                        isSelected -> colors.primary
                        isToday -> colors.primaryContainer
                        else -> Color.Transparent
                    },
                    CircleShape,
                ),
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isSelected -> colors.onPrimary
                    isToday -> colors.onPrimaryContainer
                    inMonth -> colors.onSurface
                    else -> colors.onSurface.copy(alpha = 0.38f)
                },
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
            entries.take(MAX_DOTS).forEach { entry ->
                val done = entry.task.status == TaskStatus.COMPLETED
                Box(
                    Modifier
                        .size(6.dp)
                        .background(if (done) colors.outlineVariant else entry.task.priority.color(), CircleShape),
                )
            }
        }
    }
}

private const val MAX_DOTS = 4

// ---------------------------------------------------------------- Week

@Composable
internal fun WeekView(
    state: CalendarUiState,
    is24: Boolean,
    onSelect: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
) {
    val days = (0L..6L).map { state.from.plusDays(it) }
    LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        item(key = "strip") {
            Column(Modifier.padding(vertical = LpSpacing.s)) {
                WeekdayLetters(state.from)
                Row(Modifier.fillMaxWidth()) {
                days.forEach { date ->
                    DayCell(
                        date = date,
                        entries = state.byDay[date].orEmpty(),
                        inMonth = true,
                        isToday = date == state.today,
                        isSelected = date == state.selected,
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
                }
            }
        }
        days.forEach { date ->
            val entries = state.byDay[date].orEmpty()
            item(key = "h_$date") {
                DayHeader(
                    date = date,
                    today = state.today,
                    count = entries.size,
                    action = stringResource(R.string.feature_calendar_open_day),
                    onAction = { onOpenDay(date) },
                    highlighted = date == state.selected,
                )
            }
            entryItems(entries, state, is24, onOpenTask, onToggleDone, keyPrefix = "w$date")
        }
    }
}

// ---------------------------------------------------------------- Agenda

@Composable
internal fun AgendaView(
    state: CalendarUiState,
    is24: Boolean,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
) {
    val upcoming = state.entries.filter { it.task.isOpen || it.date == state.today }
    if (state.overdue.isEmpty() && upcoming.isEmpty()) {
        LpEmptyState(
            icon = Icons.Outlined.EventAvailable,
            title = stringResource(R.string.feature_calendar_agenda_empty_title),
            message = stringResource(R.string.feature_calendar_agenda_empty),
        )
        return
    }
    LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        if (state.overdue.isNotEmpty()) {
            item(key = "overdue_h") { SectionTitle(stringResource(R.string.feature_calendar_overdue), MaterialTheme.colorScheme.error) }
            items(state.overdue, key = { "o${it.id}" }) { task ->
                TaskRow(task, state.today, state.now, is24, onToggleDone = { onToggleDone(task) }, onClick = { onOpenTask(task.id) })
            }
        }
        upcoming.groupBy { it.date }.forEach { (date, entries) ->
            item(key = "h_$date") { DayHeader(date = date, today = state.today, count = entries.size) }
            entryItems(entries, state, is24, onOpenTask, onToggleDone, keyPrefix = "a$date")
        }
    }
}

// ---------------------------------------------------------------- Day

private val HOUR_HEIGHT = 56.dp
private val TIME_GUTTER = 52.dp
private const val MIN_BLOCK_MINUTES = 25
private const val TWO_LINE_MINUTES = 45

@Composable
internal fun DayView(
    state: CalendarUiState,
    is24: Boolean,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
) {
    val entries = state.byDay[state.selected].orEmpty()
    val untimed = entries.filter { it.task.dueTime == null }
    val timed = entries.filter { it.task.dueTime != null }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_HEIGHT.toPx() }

    // Start at the current hour today, otherwise at wake-up time.
    LaunchedEffect(state.selected) {
        val hour = if (state.selected == state.today) state.now.hour - 1 else state.rhythm.wakeTime.hour
        scroll.scrollTo((hour.coerceIn(0, 23) * hourPx).toInt())
    }

    Column(Modifier.fillMaxSize()) {
        if (untimed.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                modifier = Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
            ) {
                SectionTitle(stringResource(R.string.feature_calendar_any_time))
                untimed.forEach { entry -> EntryRow(entry, state, is24, onOpenTask, onToggleDone) }
            }
            HorizontalDivider()
        } else if (timed.isEmpty()) {
            Hint(stringResource(R.string.feature_calendar_nothing_on_day), Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.s))
        }
        Box(Modifier.weight(1f).verticalScroll(scroll).testTag("day_timeline")) {
            Timeline(state, timed, is24, onOpenTask)
        }
    }
}

@Composable
private fun Timeline(state: CalendarUiState, timed: List<CalendarEntry>, is24: Boolean, onOpenTask: (Long) -> Unit) {
    val locale = currentLocale()
    val colors = MaterialTheme.colorScheme
    val totalHeight = HOUR_HEIGHT * 24
    Box(Modifier.fillMaxWidth().height(totalHeight + LpSpacing.xl).padding(end = LpSpacing.l)) {
        // Sleep and work hours, lightly shaded, so free time stands out.
        RhythmShading(state.rhythm)
        (0..23).forEach { hour ->
            Row(Modifier.offset(y = HOUR_HEIGHT * hour).fillMaxWidth()) {
                Text(
                    formatTime(LocalTime.of(hour, 0), is24, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.width(TIME_GUTTER).padding(start = LpSpacing.s).offset(y = (-7).dp),
                )
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = TIME_GUTTER)) {
            val laneLayout = layoutLanes(timed)
            timed.forEach { entry ->
                val (lane, lanes) = laneLayout.getValue(entry)
                val start = entry.task.dueTime!!.toMinuteOfDay()
                val minutes = entry.task.durationMinutes().coerceAtLeast(MIN_BLOCK_MINUTES).coerceAtMost(24 * 60 - start)
                val width = maxWidth / lanes
                TimelineBlock(
                    entry = entry,
                    is24 = is24,
                    onClick = { onOpenTask(entry.task.id) },
                    modifier = Modifier
                        .offset(x = width * lane, y = HOUR_HEIGHT * (start / 60f))
                        .width(width)
                        .height(HOUR_HEIGHT * (minutes / 60f))
                        .padding(1.dp),
                )
            }
        }
        if (state.selected == state.today) {
            val y = HOUR_HEIGHT * (state.now.toMinuteOfDay() / 60f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.offset(y = y - 4.dp).padding(start = TIME_GUTTER - 4.dp)) {
                Box(Modifier.size(8.dp).background(colors.error, CircleShape))
                HorizontalDivider(thickness = 2.dp, color = colors.error)
            }
        }
    }
}

@Composable
private fun RhythmShading(rhythm: DayRhythm) {
    val sleepColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
    val workColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
    // Each window may cross midnight, so it can become two pieces of the 0–24 h strip.
    fun pieces(start: LocalTime, end: LocalTime): List<Pair<Int, Int>> {
        val s = start.toMinuteOfDay()
        val e = end.toMinuteOfDay()
        return when {
            s == e -> emptyList()
            s < e -> listOf(s to e)
            else -> listOf(s to 24 * 60, 0 to e)
        }
    }
    val sleep = pieces(rhythm.sleepTime, rhythm.wakeTime)
    val work = pieces(rhythm.workStart, rhythm.workEnd)
    Box(Modifier.fillMaxWidth().padding(start = TIME_GUTTER)) {
        sleep.forEach { (from, to) -> Band(from, to, sleepColor) }
        work.forEach { (from, to) -> Band(from, to, workColor) }
    }
}

@Composable
private fun Band(fromMinute: Int, toMinute: Int, color: Color) {
    Box(
        Modifier
            .offset(y = HOUR_HEIGHT * (fromMinute / 60f))
            .fillMaxWidth()
            .height(HOUR_HEIGHT * ((toMinute - fromMinute) / 60f))
            .background(color),
    )
}

@Composable
private fun TimelineBlock(entry: CalendarEntry, is24: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val task = entry.task
    val done = task.status == TaskStatus.COMPLETED
    val accent = task.priority.color()
    val locale = currentLocale()
    val start = task.dueTime!!
    val end = start.plusMinutes(task.durationMinutes().toLong())
    val timeText = "${formatTime(start, is24, locale)} – ${formatTime(end, is24, locale)}"
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (done) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.testTag("block_${task.id}"),
    ) {
        Row {
            Box(Modifier.width(4.dp).fillMaxSize().background(accent))
            val textColor = MaterialTheme.colorScheme.onPrimaryContainer
            val decoration = if (done) TextDecoration.LineThrough else null
            if (task.durationMinutes() < TWO_LINE_MINUTES) {
                // Too short for two lines: title and start time share one.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = LpSpacing.s)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = decoration,
                        color = textColor,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        " · " + formatTime(start, is24, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            } else {
                Column(Modifier.padding(horizontal = LpSpacing.s, vertical = 2.dp)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = decoration,
                        color = textColor,
                    )
                    Text(timeText, style = MaterialTheme.typography.labelSmall, color = textColor, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Side-by-side lanes for blocks that overlap in time. Returns each entry's lane and how many
 * lanes its group of overlapping blocks needs.
 */
internal fun layoutLanes(timed: List<CalendarEntry>): Map<CalendarEntry, Pair<Int, Int>> {
    fun span(e: CalendarEntry): IntRange {
        val start = e.task.dueTime!!.toMinuteOfDay()
        val minutes = e.task.durationMinutes().coerceAtLeast(MIN_BLOCK_MINUTES)
        return start until minOf(start + minutes, 24 * 60)
    }
    val result = mutableMapOf<CalendarEntry, Pair<Int, Int>>()
    val sorted = timed.sortedBy { span(it).first }
    var group = mutableListOf<Pair<CalendarEntry, Int>>()
    val laneEnds = mutableListOf<Int>()
    var groupEnd = -1

    fun closeGroup() {
        val lanes = laneEnds.size.coerceAtLeast(1)
        group.forEach { (entry, lane) -> result[entry] = lane to lanes }
        group = mutableListOf()
        laneEnds.clear()
    }

    for (entry in sorted) {
        val s = span(entry)
        if (s.first > groupEnd && group.isNotEmpty()) closeGroup()
        val lane = laneEnds.indexOfFirst { it < s.first }.takeIf { it >= 0 } ?: laneEnds.size.also { laneEnds += 0 }
        laneEnds[lane] = s.last
        group += entry to lane
        groupEnd = maxOf(groupEnd, s.last)
    }
    if (group.isNotEmpty()) closeGroup()
    return result
}

// ---------------------------------------------------------------- Shared pieces

private fun LazyListScope.entryItems(
    entries: List<CalendarEntry>,
    state: CalendarUiState,
    is24: Boolean,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
    keyPrefix: String,
) {
    items(entries, key = { "$keyPrefix-${it.task.id}-${it.date}-${it.isRepeat}" }) { entry ->
        EntryRow(entry, state, is24, onOpenTask, onToggleDone)
    }
}

@Composable
private fun EntryRow(
    entry: CalendarEntry,
    state: CalendarUiState,
    is24: Boolean,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
) {
    if (!entry.isRepeat) {
        TaskRow(entry.task, state.today, state.now, is24, onToggleDone = { onToggleDone(entry.task) }, onClick = { onOpenTask(entry.task.id) })
        return
    }
    // A future occurrence of a repeating task: it cannot be ticked off before the current one.
    val task = entry.task
    val locale = currentLocale()
    Surface(
        onClick = { onOpenTask(task.id) },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.padding(LpSpacing.m),
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Repeat, contentDescription = null, tint = task.priority.color())
            }
            Column(Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val time = task.dueTime?.let { formatTime(it, is24, locale) }
                Text(
                    listOfNotNull(time, stringResource(R.string.feature_calendar_repeat_occurrence)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayHeader(
    date: LocalDate,
    today: LocalDate,
    count: Int,
    action: String? = null,
    onAction: () -> Unit = {},
    highlighted: Boolean = false,
) {
    val locale = currentLocale()
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    val title = when (date) {
        today, today.plusDays(1), today.minusDays(1) -> "${dueDateLabel(date, today)} · $weekday"
        else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = LpSpacing.m),
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlighted || date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                pluralStringResource(R.plurals.feature_calendar_task_count, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun SectionTitle(text: String, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = color,
        modifier = Modifier.padding(top = LpSpacing.m).semantics { heading() },
    )
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}
