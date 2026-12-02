package com.pepperwood.sitesurvey.ui.ap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pepperwood.sitesurvey.SurveyApplication
import com.pepperwood.sitesurvey.data.db.ApRegistryEntity
import com.pepperwood.sitesurvey.domain.model.mountLabel
import com.pepperwood.sitesurvey.domain.registry.ApDraft
import com.pepperwood.sitesurvey.domain.registry.toWriteOrNull
import com.pepperwood.sitesurvey.domain.registry.validateApDraft
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Composable
fun ApScreen(contentPadding: PaddingValues) {
    val app = LocalContext.current.applicationContext as SurveyApplication
    val vm: ApViewModel = viewModel(factory = ApViewModel.factory(app))
    val aps by vm.aps.collectAsState()
    var editing by remember { mutableStateOf<ApDraft?>(null) }
    val draft = editing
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
            Text("Access points", style = MaterialTheme.typography.headlineMedium)
            Text("Heights and positions stay editable. x/y stay approximate until the map is scaled.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { editing = blankDraft((aps.maxOfOrNull { it.sortOrder } ?: 0) + 1) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Add AP") }
            OutlinedButton(onClick = vm::restoreMissing, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Add missing seeded APs") }
        }
        if (draft != null) {
            item {
                Editor(draft, aps.filter { it.id != draft.id }.flatMap { listOfNotNull(it.bssid1, it.bssid2, it.bssid3) + it.aliasBssids.split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(), onChange = { editing = it }, onSave = {
                    vm.save(it)
                    editing = null
                }, onDelete = {
                    vm.delete(it.id)
                    editing = null
                })
            }
        }
        items(aps, key = { it.id }) { ap ->
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        com.pepperwood.sitesurvey.ui.components.ApAvatar(ap.name)
                        Column(Modifier.weight(1f)) {
                            Text(ap.name, style = MaterialTheme.typography.titleMedium)
                            Text(ap.model, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.pepperwood.sitesurvey.ui.components.StatusPill(
                            "${mountLabel(ap.mount)} ${ap.zM} m",
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        com.pepperwood.sitesurvey.ui.components.StatusPill(
                            if (ap.positionConfirmed) "Confirmed" else "Unconfirmed",
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(listOfNotNull(ap.bssid1, ap.bssid2, ap.bssid3).joinToString("  "), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    if (ap.aliasBssids.isNotBlank()) Text("Alias ${ap.aliasBssids}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    if (ap.notes.isNotBlank()) Text(ap.notes, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { editing = ap.toDraft() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Edit") }
                }
            }
        }
    }
}

@Composable
private fun Editor(
    draft: ApDraft,
    otherBssids: Set<String>,
    onChange: (ApDraft) -> Unit,
    onSave: (ApDraft) -> Unit,
    onDelete: (ApDraft) -> Unit,
) {
    val errors = validateApDraft(draft, otherBssids)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (draft.id == 0L) "New AP" else "Edit ${draft.name}", style = MaterialTheme.typography.titleMedium)
            field("Name", draft.name) { onChange(draft.copy(name = it)) }
            field("Model", draft.model) { onChange(draft.copy(model = it)) }
            field("BSSID 1", draft.bssid1) { onChange(draft.copy(bssid1 = it)) }
            field("BSSID 2", draft.bssid2) { onChange(draft.copy(bssid2 = it)) }
            field("BSSID 3", draft.bssid3) { onChange(draft.copy(bssid3 = it)) }
            field("Alias BSSIDs", draft.aliasBssids) { onChange(draft.copy(aliasBssids = it)) }
            field("Height z (m)", draft.zM) { onChange(draft.copy(zM = it)) }
            field("x (m)", draft.xM) { onChange(draft.copy(xM = it)) }
            field("y (m)", draft.yM) { onChange(draft.copy(yM = it)) }
            field("Mount", draft.mount) { onChange(draft.copy(mount = it)) }
            RowSwitch("Marker confirmed", draft.positionConfirmed) { onChange(draft.copy(positionConfirmed = it)) }
            RowSwitch("Metres approximate", draft.xyApproximate) { onChange(draft.copy(xyApproximate = it)) }
            RowSwitch("Active", draft.active) { onChange(draft.copy(active = it)) }
            field("Notes", draft.notes) { onChange(draft.copy(notes = it)) }
            errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { onSave(draft) }, enabled = errors.isEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Save") }
            if (draft.id != 0L) OutlinedButton(onClick = { onDelete(draft) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Delete") }
        }
    }
}

@Composable
private fun field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun RowSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(value, onChange)
    }
}

class ApViewModel(private val app: SurveyApplication) : ViewModel() {
    val aps = app.container.repository.observeAps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(draft: ApDraft) {
        val write = draft.toWriteOrNull() ?: return
        viewModelScope.launch { app.container.repository.saveAp(write) }
    }

    fun delete(id: Long) {
        if (id == 0L) return
        viewModelScope.launch { app.container.repository.deleteAp(id) }
    }

    fun restoreMissing() {
        viewModelScope.launch { app.container.repository.restoreMissingSeed() }
    }

    companion object {
        fun factory(app: SurveyApplication) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ApViewModel(app) as T
        }
    }
}

private fun blankDraft(sort: Int) = ApDraft(0, "", "", "", "", "", "", "2.4", "", "", "ceiling", false, true, "", true, sort)

private fun ApRegistryEntity.toDraft() = ApDraft(
    id = id,
    name = name,
    model = model,
    bssid1 = bssid1.orEmpty(),
    bssid2 = bssid2.orEmpty(),
    bssid3 = bssid3.orEmpty(),
    aliasBssids = aliasBssids,
    zM = zM.toString(),
    xM = xM?.toString().orEmpty(),
    yM = yM?.toString().orEmpty(),
    mount = mount,
    positionConfirmed = positionConfirmed,
    xyApproximate = xyApproximate,
    notes = notes,
    active = active,
    sortOrder = sortOrder,
)
