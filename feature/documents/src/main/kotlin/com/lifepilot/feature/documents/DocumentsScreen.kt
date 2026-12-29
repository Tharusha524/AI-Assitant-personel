package com.lifepilot.feature.documents

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.IndexProgress
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.knowledge.SearchHit
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Every file type the picker offers. Old .doc files are not offered: they cannot be read. */
private val PICKER_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "text/plain",
    "text/markdown",
    "text/*",
)

@Composable
fun DocumentsScreen(
    onBack: () -> Unit,
    onOpenDocument: (Long, Int?) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenMemory: () -> Unit,
    viewModel: DocumentsViewModel = hiltViewModel(),
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(uri.toString())
    }
    val context = LocalContext.current
    val openText = stringResource(R.string.feature_documents_open)
    val errors = errorTexts()
    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is DocumentsEvent.Added -> {
                    val result = snackbar.showSnackbar(context.getString(R.string.feature_documents_added, event.title), actionLabel = openText, duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) onOpenDocument(event.id, null)
                }
                is DocumentsEvent.Failed -> snackbar.showSnackbar(errors.getValue(event.error), duration = SnackbarDuration.Long)
            }
        }
    }
    DocumentsContent(
        documents = documents,
        query = query,
        results = results,
        importing = importing,
        snackbar = snackbar,
        onBack = onBack,
        onQuery = viewModel::setQuery,
        onImport = { picker.launch(PICKER_TYPES) },
        onOpenHit = { hit ->
            when (hit.item.source) {
                KnowledgeSource.NOTE -> onOpenNote(hit.item.itemId)
                KnowledgeSource.MEMORY -> onOpenMemory()
                KnowledgeSource.DOCUMENT -> onOpenDocument(hit.item.itemId, hit.item.chunkIndex)
            }
        },
        onOpenDocument = { onOpenDocument(it, null) },
        preparing = preparing,
    )
}

@Composable
private fun errorTexts(): Map<DocumentReadError, String> = mapOf(
    DocumentReadError.UNSUPPORTED to stringResource(R.string.feature_documents_error_unsupported),
    DocumentReadError.TOO_LARGE to stringResource(R.string.feature_documents_error_too_large),
    DocumentReadError.NO_TEXT to stringResource(R.string.feature_documents_error_no_text),
    DocumentReadError.PASSWORD to stringResource(R.string.feature_documents_error_password),
    DocumentReadError.UNREADABLE to stringResource(R.string.feature_documents_error_unreadable),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsContent(
    documents: List<Document>?,
    query: String,
    results: SearchState?,
    importing: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onImport: () -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onOpenDocument: (Long) -> Unit,
    preparing: IndexProgress? = null,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_documents_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_documents_title)) },
            )
        },
        floatingActionButton = {
            if (query.isBlank()) {
                ExtendedFloatingActionButton(
                    onClick = { if (!importing) onImport() },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text(stringResource(R.string.feature_documents_import)) },
                    modifier = Modifier.testTag("documents_import"),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, stringResource(R.string.feature_documents_clear)) }
                    }
                },
                placeholder = { Text(stringResource(R.string.feature_documents_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l, vertical = LpSpacing.s).testTag("documents_search"),
            )
            if (importing) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                    Text(stringResource(R.string.feature_documents_importing), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("documents_importing"))
                }
            }
            preparing?.let {
                Text(
                    stringResource(R.string.feature_documents_preparing, it.done, it.total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l).testTag("documents_preparing"),
                )
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when {
                    query.isNotBlank() -> SearchResults(results, onOpenHit)
                    documents == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                    documents.isEmpty() -> LpEmptyState(
                        Icons.Outlined.Description,
                        stringResource(R.string.feature_documents_empty),
                        stringResource(R.string.feature_documents_empty_text),
                        modifier = Modifier.testTag("documents_empty"),
                    )
                    else -> DocumentList(documents, onOpenDocument)
                }
            }
        }
    }
}

@Composable
private fun DocumentList(documents: List<Document>, onOpen: (Long) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("documents_list"),
    ) {
        items(documents, key = { it.id }) { doc ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onOpen(doc.id) }.padding(vertical = LpSpacing.s).testTag("document_${doc.id}"),
            ) {
                Icon(Icons.Outlined.Description, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(start = LpSpacing.m)) {
                    Text(doc.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(documentInfo(doc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** "PDF · 12 pages · 1.2 MB · 27 Dec". */
@Composable
internal fun documentInfo(doc: Document): String {
    val context = LocalContext.current
    val locale = currentLocale()
    val kind = stringResource(
        when (doc.kind) {
            DocumentKind.TEXT -> R.string.feature_documents_kind_text
            DocumentKind.MARKDOWN -> R.string.feature_documents_kind_markdown
            DocumentKind.PDF -> R.string.feature_documents_kind_pdf
            DocumentKind.DOCX -> R.string.feature_documents_kind_docx
        },
    )
    val pages = doc.pageCount?.let { pluralStringResource(R.plurals.feature_documents_pages, it, it) }
    val date = doc.addedAt.atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    return listOfNotNull(kind, pages, Formatter.formatShortFileSize(context, doc.sizeBytes), date).joinToString(" · ")
}

@Composable
private fun SearchResults(results: SearchState?, onOpen: (SearchHit) -> Unit) {
    val hits = results?.hits
    if (hits == null) {
        Text(stringResource(R.string.feature_documents_searching), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(LpSpacing.l))
        return
    }
    if (hits.isEmpty()) {
        Text(
            stringResource(R.string.feature_documents_no_results, results.query),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(LpSpacing.l).testTag("documents_no_results"),
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = LpSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("documents_results"),
    ) {
        item {
            Text(
                pluralStringResource(R.plurals.feature_documents_results, hits.size, hits.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(hits) { hit -> HitRow(hit, onOpen) }
    }
}

@Composable
private fun HitRow(hit: SearchHit, onOpen: (SearchHit) -> Unit) {
    val item = hit.item
    val (icon: ImageVector, source) = when (item.source) {
        KnowledgeSource.NOTE -> Icons.AutoMirrored.Outlined.StickyNote2 to stringResource(R.string.feature_documents_source_note)
        KnowledgeSource.MEMORY -> Icons.Outlined.Psychology to stringResource(R.string.feature_documents_source_memory)
        KnowledgeSource.DOCUMENT -> Icons.Outlined.Description to stringResource(R.string.feature_documents_source_document)
    }
    val title = when {
        item.source == KnowledgeSource.MEMORY -> source
        item.title.isBlank() -> stringResource(R.string.feature_documents_untitled_note)
        else -> item.title
    }
    val where = listOfNotNull(source.takeIf { item.source != KnowledgeSource.MEMORY }, item.page?.let { stringResource(R.string.feature_documents_page, it) }, stringResource(R.string.feature_documents_similar).takeIf { hit.byMeaning })
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = { onOpen(hit) },
        modifier = Modifier.fillMaxWidth().testTag("hit_${item.source.name.lowercase()}_${item.itemId}_${item.chunkIndex ?: 0}"),
    ) {
        Row(Modifier.padding(LpSpacing.m), horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (where.isNotEmpty()) {
                    Text(where.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(hit.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
