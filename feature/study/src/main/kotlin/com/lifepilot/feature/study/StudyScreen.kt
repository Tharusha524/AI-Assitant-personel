package com.lifepilot.feature.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.RevisionSession
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.ai.EngineState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Everything the study screen can ask the view model to do. */
data class StudyActions(
    val onBack: () -> Unit = {},
    val onTopic: (String) -> Unit = {},
    val onDocument: (Long?) -> Unit = {},
    val onQuiz: () -> Unit = {},
    val onFlashcards: () -> Unit = {},
    val onPlan: (LocalDate) -> Unit = {},
    val onStop: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onAnswer: (Int) -> Unit = {},
    val onNext: () -> Unit = {},
    val onFlip: () -> Unit = {},
    val onMoveCard: (Int) -> Unit = {},
    val onSaveCards: (String) -> Unit = {},
    val onAddPlan: ((RevisionSession) -> String) -> Unit = {},
    val onOpenModels: () -> Unit = {},
)

@Composable
fun StudyScreen(onBack: () -> Unit, onOpenModels: () -> Unit, viewModel: StudyViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StudyContent(
        state,
        StudyActions(
            onBack = onBack,
            onTopic = viewModel::setTopic,
            onDocument = viewModel::chooseDocument,
            onQuiz = viewModel::startQuiz,
            onFlashcards = viewModel::startFlashcards,
            onPlan = viewModel::startPlan,
            onStop = viewModel::stop,
            onClose = viewModel::close,
            onAnswer = viewModel::answer,
            onNext = viewModel::nextQuestion,
            onFlip = viewModel::flip,
            onMoveCard = viewModel::moveCard,
            onSaveCards = viewModel::saveCardsAsNote,
            onAddPlan = viewModel::addPlanTasks,
            onOpenModels = onOpenModels,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyContent(state: StudyUiState, actions: StudyActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_study_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_study_title)) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(LpSpacing.l),
                verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
            ) {
                when (val work = state.work) {
                    StudyWork.Idle -> {
                        SourcePicker(state, actions)
                        Tools(state, actions)
                    }
                    is StudyWork.Working -> Working(work, state.engine, actions.onStop)
                    is StudyWork.Quiz -> QuizView(work, state, actions)
                    is StudyWork.Cards -> CardsView(work, state, actions)
                    is StudyWork.Plan -> PlanView(work, state, actions)
                    is StudyWork.Failed -> FailedView(work, actions)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcePicker(state: StudyUiState, actions: StudyActions) {
    Text(stringResource(R.string.feature_study_what), style = MaterialTheme.typography.titleMedium)
    val useDocument = state.documentId != null
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !useDocument,
            onClick = { actions.onDocument(null) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            modifier = Modifier.testTag("study_use_topic"),
        ) { Text(stringResource(R.string.feature_study_topic)) }
        SegmentedButton(
            selected = useDocument,
            onClick = { state.documents.firstOrNull()?.let { actions.onDocument(it.id) } },
            enabled = state.documents.isNotEmpty(),
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            modifier = Modifier.testTag("study_use_document"),
        ) { Text(stringResource(R.string.feature_study_document)) }
    }
    if (!useDocument) {
        OutlinedTextField(
            value = state.topic,
            onValueChange = actions.onTopic,
            label = { Text(stringResource(R.string.feature_study_topic_label)) },
            placeholder = { Text(stringResource(R.string.feature_study_topic_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("study_topic"),
        )
        if (state.documents.isEmpty()) {
            Text(stringResource(R.string.feature_study_no_documents), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        var open by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
            OutlinedTextField(
                value = state.subject,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.feature_study_document)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).testTag("study_document"),
            )
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.documents.forEach { doc ->
                    DropdownMenuItem(text = { Text(doc.title) }, onClick = { open = false; actions.onDocument(doc.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tools(state: StudyUiState, actions: StudyActions) {
    var pickDate by rememberSaveable { mutableStateOf(false) }
    ToolCard(Icons.Outlined.Quiz, R.string.feature_study_quiz, R.string.feature_study_quiz_text, state.canStart, "study_quiz", actions.onQuiz)
    ToolCard(Icons.Outlined.Style, R.string.feature_study_cards, R.string.feature_study_cards_text, state.canStart, "study_cards", actions.onFlashcards)
    ToolCard(Icons.Outlined.CalendarMonth, R.string.feature_study_plan, R.string.feature_study_plan_text, state.canStart, "study_plan") { pickDate = true }
    Text(stringResource(R.string.feature_study_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (pickDate) {
        val firstDay = state.today.plusDays(1)
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = state.today.plusDays(7).toMillis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= firstDay.toMillis()
                override fun isSelectableYear(year: Int) = year >= state.today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickDate = false
                        picker.selectedDateMillis?.let { actions.onPlan(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    },
                    enabled = picker.selectedDateMillis != null,
                    modifier = Modifier.testTag("study_exam_ok"),
                ) { Text(stringResource(R.string.feature_study_make_plan)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.feature_study_cancel)) } },
        ) {
            DatePicker(picker, title = { Text(stringResource(R.string.feature_study_exam_date), Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

private fun LocalDate.toMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
private fun ToolCard(icon: ImageVector, title: Int, text: Int, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        enabled = enabled,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(Modifier.padding(LpSpacing.m), horizontalArrangement = Arrangement.spacedBy(LpSpacing.m), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Working(work: StudyWork.Working, engine: EngineState, onStop: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = LpSpacing.xl).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
    ) {
        CircularProgressIndicator()
        val what = when (work.tool) {
            StudyTool.QUIZ -> pluralStringResource(R.plurals.feature_study_writing_quiz, work.total, work.ready, work.total)
            StudyTool.FLASHCARDS -> pluralStringResource(R.plurals.feature_study_writing_cards, work.total, work.ready, work.total)
            StudyTool.PLAN -> stringResource(R.string.feature_study_writing_plan)
        }
        Text(if (engine == EngineState.Loading) stringResource(R.string.feature_study_loading) else what, textAlign = TextAlign.Center, modifier = Modifier.testTag("study_working"))
        if (work.tool != StudyTool.PLAN && work.total > 0) {
            LinearProgressIndicator(progress = { work.ready.toFloat() / work.total }, modifier = Modifier.fillMaxWidth())
        }
        Text(stringResource(R.string.feature_study_slow), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        OutlinedButton(onClick = onStop, modifier = Modifier.testTag("study_stop")) { Text(stringResource(R.string.feature_study_stop)) }
    }
}

/** Where the result came from, and a close button back to the tools. */
@Composable
private fun ResultHeader(title: String, state: StudyUiState, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(state.subject, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("study_close")) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_study_close))
        }
    }
    val note = when {
        !state.fromDocument -> R.string.feature_study_from_model
        !state.complete -> R.string.feature_study_from_parts
        else -> null
    }
    note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun QuizView(quiz: StudyWork.Quiz, state: StudyUiState, actions: StudyActions) {
    ResultHeader(stringResource(R.string.feature_study_quiz), state, actions.onClose)
    if (quiz.finished) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(LpSpacing.l).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text(
                    stringResource(R.string.feature_study_score, quiz.score, quiz.questions.size),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.testTag("study_score"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    Button(onClick = actions.onQuiz) { Text(stringResource(R.string.feature_study_new_quiz)) }
                    OutlinedButton(onClick = actions.onClose) { Text(stringResource(R.string.feature_study_done)) }
                }
            }
        }
        return
    }
    val question = quiz.questions[quiz.index]
    Text(stringResource(R.string.feature_study_question_of, quiz.index + 1, quiz.questions.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Text(question.question, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("study_question"))
    question.options.forEachIndexed { i, option ->
        val chosen = quiz.chosen
        val right = chosen != null && i == question.answer
        val wrong = chosen == i && i != question.answer
        Surface(
            onClick = { actions.onAnswer(i) },
            enabled = chosen == null,
            shape = MaterialTheme.shapes.medium,
            color = when {
                right -> MaterialTheme.colorScheme.primaryContainer
                wrong -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("study_option_$i"),
        ) {
            Row(Modifier.padding(LpSpacing.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                when {
                    right -> Icon(Icons.Outlined.CheckCircle, stringResource(R.string.feature_study_right), tint = MaterialTheme.colorScheme.primary)
                    wrong -> Icon(Icons.Outlined.Cancel, stringResource(R.string.feature_study_wrong), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (quiz.chosen != null) {
        Text(
            stringResource(if (quiz.chosen == question.answer) R.string.feature_study_correct else R.string.feature_study_answer_was, question.options[question.answer]),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("study_feedback").semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(onClick = actions.onNext, modifier = Modifier.fillMaxWidth().testTag("study_next")) {
            Text(stringResource(if (quiz.index == quiz.questions.lastIndex) R.string.feature_study_see_score else R.string.feature_study_next))
        }
    }
}

@Composable
private fun CardsView(cards: StudyWork.Cards, state: StudyUiState, actions: StudyActions) {
    ResultHeader(stringResource(R.string.feature_study_cards), state, actions.onClose)
    val card = cards.cards[cards.index]
    Text(stringResource(R.string.feature_study_card_of, cards.index + 1, cards.cards.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Surface(
        onClick = actions.onFlip,
        shape = MaterialTheme.shapes.large,
        color = if (cards.flipped) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp).testTag("study_card"),
    ) {
        Column(Modifier.padding(LpSpacing.l), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LpSpacing.m, Alignment.CenterVertically)) {
            Text(
                if (cards.flipped) card.back else card.front,
                style = if (cards.flipped) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                stringResource(if (cards.flipped) R.string.feature_study_tap_front else R.string.feature_study_tap_back),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { actions.onMoveCard(-1) }, enabled = cards.index > 0, modifier = Modifier.weight(1f).testTag("study_prev")) {
            Text(stringResource(R.string.feature_study_previous))
        }
        Button(onClick = { actions.onMoveCard(1) }, enabled = cards.index < cards.cards.lastIndex, modifier = Modifier.weight(1f).testTag("study_next_card")) {
            Text(stringResource(R.string.feature_study_next))
        }
    }
    val noteTitle = stringResource(R.string.feature_study_cards_note, state.subject)
    if (cards.savedNote) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
            Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.feature_study_saved), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        TextButton(onClick = { actions.onSaveCards(noteTitle) }, modifier = Modifier.testTag("study_save_cards")) {
            Icon(Icons.AutoMirrored.Outlined.NoteAdd, null, Modifier.size(18.dp))
            Text(stringResource(R.string.feature_study_save_cards), Modifier.padding(start = LpSpacing.xs))
        }
    }
}

@Composable
private fun PlanView(plan: StudyWork.Plan, state: StudyUiState, actions: StudyActions) {
    ResultHeader(stringResource(R.string.feature_study_plan), state, actions.onClose)
    val locale = currentLocale()
    val format = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val studyTitle = stringResource(R.string.feature_study_task_title)
    val reviewTitle = stringResource(R.string.feature_study_review_title)
    val titleOf = { s: RevisionSession -> if (s.finalReview) reviewTitle.format(plan.subject) else studyTitle.format(s.topics.joinToString(", ")) }
    plan.sessions.forEachIndexed { i, s ->
        Row(Modifier.fillMaxWidth().testTag("study_session_$i"), horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            Text(s.date.format(format), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 96.dp))
            Text(titleOf(s), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
    when (val added = plan.added) {
        null -> Button(onClick = { actions.onAddPlan(titleOf) }, modifier = Modifier.fillMaxWidth().testTag("study_add_plan")) {
            Text(pluralStringResource(R.plurals.feature_study_add_tasks, plan.sessions.size, plan.sessions.size))
        }
        0 -> CircularProgressIndicator(Modifier.size(24.dp))
        else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
            Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                pluralStringResource(R.plurals.feature_study_added, added, added),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("study_plan_added"),
            )
        }
    }
}

@Composable
private fun FailedView(failed: StudyWork.Failed, actions: StudyActions) {
    Text(
        stringResource(
            when (failed.error) {
                HelperError.NO_MODEL -> R.string.feature_study_no_model
                HelperError.CANCELLED -> R.string.feature_study_stopped
                HelperError.DOCUMENT_GONE -> R.string.feature_study_document_gone
                HelperError.NOT_FOUND, HelperError.FAILED -> R.string.feature_study_failed
            },
        ),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag("study_failed"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        if (failed.error == HelperError.NO_MODEL) {
            Button(onClick = actions.onOpenModels) { Text(stringResource(R.string.feature_study_add_model)) }
        }
        OutlinedButton(onClick = actions.onClose, modifier = Modifier.testTag("study_back_to_tools")) { Text(stringResource(R.string.feature_study_back_to_tools)) }
    }
}
