package com.pepperwood.sitesurvey.ui.runs

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.db.RunEntity
import com.pepperwood.sitesurvey.data.db.RunSummary
import com.pepperwood.sitesurvey.domain.model.groupReadings
import com.pepperwood.sitesurvey.data.repo.toKnown
import com.pepperwood.sitesurvey.ui.components.ReadingGroups
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun RunsScreen(contentPadding: PaddingValues, onOpen: (Long) -> Unit) {
    val app = LocalContext.current.applicationContext as SurveyApplication
    val vm: RunsViewModel = viewModel(factory = RunsViewModel.factory(app))
    val runs by vm.runs.collectAsState()
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { Text("Runs", style = MaterialTheme.typography.headlineMedium) }
        items(runs, key = { it.id }) { run ->
            RunSummaryCard(
                name = run.name,
                time = formatTime(run.createdAtEpochMs),
                scans = run.scanCount,
                results = run.resultCount,
                open = run.endedAtEpochMs == null,
                onOpen = { onOpen(run.id) },
            )
        }
    }
}

@Composable
fun RunDetailScreen(
    runId: Long,
    contentPadding: PaddingValues,
    onMessage: (String) -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SurveyApplication
    val vm: RunDetailViewModel = viewModel(key = "run-$runId", factory = RunDetailViewModel.factory(app, runId))
    val run by vm.run.collectAsState()
    val groups by vm.groups.collectAsState()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val current = run
    var name by remember(current?.name) { mutableStateOf(current?.name.orEmpty()) }
    var notes by remember(current?.notes) { mutableStateOf(current?.notes.orEmpty()) }
    var threshold by remember(current?.deadZoneThresholdDbm) { mutableStateOf(current?.deadZoneThresholdDbm?.toString() ?: "-75") }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val csv = vm.csv()
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            onMessage("Saved CSV")
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete this run?") },
            text = { Text("Scans in this run are deleted from the phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        vm.delete()
                        onDeleted()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(threshold, { threshold = it }, label = { Text("Dead-zone threshold (dBm)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { vm.save(name, notes, threshold.toIntOrNull() ?: -75) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Save details") }
            Text("CSV leaves position, noise, RTT, throughput, and ping empty until those are computed. RTT lab rows live in their own table.")
            Button(onClick = {
                scope.launch {
                    val csv = vm.csv()
                    val file = File(context.cacheDir, "exports/pepperwood-run-$runId.csv")
                    file.parentFile?.mkdirs()
                    file.writeText(csv)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Export CSV"))
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Share CSV") }
            OutlinedButton(onClick = { create.launch("pepperwood-run-$runId.csv") }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Save CSV")
            }
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Delete run") }
        }
        item { ReadingGroups(groups) }
    }
}

@Composable
fun RunSummaryCard(
    name: String,
    time: String,
    scans: Int,
    results: Int,
    open: Boolean,
    onOpen: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    "$scans",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(time, style = MaterialTheme.typography.bodySmall)
                Text("$results results", style = MaterialTheme.typography.labelLarge)
            }
            if (open) Text("Open", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

class RunsViewModel(app: SurveyApplication) : ViewModel() {
    val runs = app.container.repository.observeRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    companion object {
        fun factory(app: SurveyApplication) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = RunsViewModel(app) as T
        }
    }
}

class RunDetailViewModel(private val app: SurveyApplication, private val runId: Long) : ViewModel() {
    val run = app.container.repository.observeRun(runId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val groups = kotlinx.coroutines.flow.combine(
        app.container.repository.observeLatest(runId),
        app.container.repository.observeAps(),
    ) { latest, aps -> groupReadings(latest.readings, aps.map { it.toKnown() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(name: String, notes: String, threshold: Int) {
        viewModelScope.launch { app.container.repository.updateRun(runId, name, notes, threshold) }
    }

    suspend fun csv(): String = app.container.repository.csvForRun(runId)

    suspend fun delete() = app.container.repository.deleteRun(runId)

    companion object {
        fun factory(app: SurveyApplication, runId: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = RunDetailViewModel(app, runId) as T
        }
    }
}

private fun formatTime(epochMs: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMs))
