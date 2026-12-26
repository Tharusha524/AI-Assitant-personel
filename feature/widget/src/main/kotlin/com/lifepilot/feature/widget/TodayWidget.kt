package com.lifepilot.feature.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lifepilot.core.notifications.ReminderIntents
import com.lifepilot.domain.model.TodayWidgetState
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The "Today" home screen widget: today's and overdue tasks, tick to complete. */
class TodayWidget : GlanceAppWidget() {

    // Drawn for its real size, so it shows as many rows as fit.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val sync = WidgetEntryPoint.get(context).widgetSync()
        val initial = sync.currentState()
        provideContent {
            // Watched, not read once: Glance keeps drawing the same content for a while after
            // a tap, and a one-time read would keep showing the old list.
            val state by remember { sync.states() }.collectAsState(initial)
            GlanceTheme { Content(state) }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MidnightRefresh.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MidnightRefresh.cancel(context)
    }
}

/** The tick box on a row: completes the task (a repeating task gets its next occurrence). */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TASK_ID] ?: return
        val entryPoint = WidgetEntryPoint.get(context)
        // A task deleted or completed in the app a moment ago returns null: nothing to do.
        runCatching { entryPoint.tasks().complete(taskId) }
        entryPoint.widgetSync().refreshNow()
    }

    companion object {
        val TASK_ID = ActionParameters.Key<Long>("taskId")
    }
}

@Composable
private fun Content(state: TodayWidgetState) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        Header(state)
        Spacer(GlanceModifier.height(6.dp))
        when (state) {
            TodayWidgetState.Locked -> Message(context.getString(R.string.widget_today_locked))
            is TodayWidgetState.Tasks -> TaskList(state)
        }
    }
}

@Composable
private fun Header(state: TodayWidgetState) {
    val context = LocalContext.current
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openApp(context, screen = null))),
        ) {
            Text(
                text = context.getString(R.string.widget_today_title),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
            if (state is TodayWidgetState.Tasks && state.plannedToday > 0) {
                Text(
                    text = context.getString(R.string.widget_today_progress, state.completedToday, state.plannedToday),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
        }
        if (state is TodayWidgetState.Tasks) {
            Text(
                text = "+",
                style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier
                    .background(GlanceTheme.colors.primary)
                    .cornerRadius(18.dp)
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .semantics { contentDescription = context.getString(R.string.widget_today_add) }
                    .clickable(actionStartActivity(openApp(context, screen = ReminderIntents.SCREEN_NEW_TASK))),
            )
        }
    }
}

@Composable
private fun TaskList(state: TodayWidgetState.Tasks) {
    val context = LocalContext.current
    if (state.rows.isEmpty()) {
        val text = if (state.completedToday > 0) R.string.widget_today_all_done else R.string.widget_today_empty
        Message(context.getString(text))
        return
    }
    val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    // A plain column, not a scrolling list: on Android 11 and older a tick box inside a widget
    // list can lose which row it belongs to, so a tap did nothing. Rows that do not fit are
    // counted in the "+N more" line instead.
    val fit = maxOf(1, ((LocalSize.current.height - HEADER_HEIGHT) / ROW_HEIGHT).toInt())
    val shown = if (state.rows.size > fit) state.rows.take(maxOf(1, fit - 1)) else state.rows
    val more = state.rows.size - shown.size + state.moreCount
    Column {
        shown.forEach { row ->
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckBox(
                    checked = false,
                    onCheckedChange = actionRunCallback<CompleteTaskAction>(actionParametersOf(CompleteTaskAction.TASK_ID to row.taskId)),
                    modifier = GlanceModifier.semantics {
                        contentDescription = context.getString(R.string.widget_today_complete, row.title)
                    },
                )
                Spacer(GlanceModifier.width(4.dp))
                Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openTask(context, row.taskId)))) {
                    Text(
                        text = row.title,
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                    )
                    val detail = when {
                        row.overdue -> context.getString(R.string.widget_today_overdue)
                        else -> row.time?.format(timeFormat)
                    }
                    if (detail != null) {
                        Text(
                            text = detail,
                            style = TextStyle(
                                color = if (row.overdue) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 12.sp,
                            ),
                        )
                    }
                }
            }
        }
        if (more > 0) {
            Text(
                text = context.getString(R.string.widget_today_more, more),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp),
                modifier = GlanceModifier.padding(top = 4.dp).clickable(actionStartActivity(openApp(context, screen = null))),
            )
        }
    }
}

@Composable
private fun Message(text: String) {
    val context = LocalContext.current
    Text(
        text = text,
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
        modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openApp(context, screen = null))),
    )
}

private fun launchIntent(context: Context): Intent =
    (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

/** A distinct data URI per target keeps Android from merging the widget's PendingIntents. */
private fun openApp(context: Context, screen: String?): Intent = launchIntent(context).apply {
    data = Uri.parse("lifepilot://widget/${screen ?: "home"}")
    if (screen != null) putExtra(ReminderIntents.EXTRA_OPEN_SCREEN, screen)
}

private fun openTask(context: Context, taskId: Long): Intent = launchIntent(context).apply {
    data = Uri.parse("lifepilot://widget/task/$taskId")
    putExtra(ReminderIntents.EXTRA_OPEN_TASK_ID, taskId)
}

/** Space taken by the title line and padding, and by one task row (a row with a time is taller). */
private val HEADER_HEIGHT = 56.dp
private val ROW_HEIGHT = 40.dp
