package com.example.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AtypicalRecord
import com.example.data.SnapshotHealthState
import com.example.data.formatRelativeAgeShort
import androidx.compose.foundation.border
import com.example.ui.components.colorForSnapshotState
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.BorderActive
import com.example.ui.theme.*
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ButtonPrimaryBg
import com.example.ui.theme.ButtonPrimaryText
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.AtypicalViewModel
import kotlinx.coroutines.launch


private data class T1GroupUi(
    val groupId: String,
    val all: List<AtypicalRecord>,
    val visible: List<AtypicalRecord>
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AtypicalTab(
    appViewModel: AppViewModel,
    t1ViewModel: AtypicalViewModel = appViewModel.atypicalViewModel
) {
    val records by t1ViewModel.records.collectAsStateWithLifecycle()
    val pendingCount by t1ViewModel.pendingCount.collectAsStateWithLifecycle()
    val isSyncing by t1ViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncState by t1ViewModel.syncState.collectAsStateWithLifecycle()
    val syncError by t1ViewModel.syncError.collectAsStateWithLifecycle()
    val isCloudAuthenticated by t1ViewModel.isCloudAuthenticated.collectAsStateWithLifecycle()
    val streamHealth by t1ViewModel.streamHealth.collectAsStateWithLifecycle()
    val networkInfo by appViewModel.networkTransportInfo.collectAsStateWithLifecycle()
    val cloudEnabled by appViewModel.isCloudOnline.collectAsStateWithLifecycle()
    val isAdmin by appViewModel.isAdminState.collectAsStateWithLifecycle()
    val activeUser by appViewModel.activeUser.collectAsStateWithLifecycle()
    val cloudScope = rememberCoroutineScope()

    var documentNumber by remember { mutableStateOf("") }
    var packageCountText by remember { mutableStateOf("1") }
    var documentType by remember { mutableStateOf("T1") }
    var carrierSide by remember { mutableStateOf("DHL") }
    var notes by remember { mutableStateOf("") }
    var advancedOptionsExpanded by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("WSZYSTKIE") }
    var expandedGroupId by remember { mutableStateOf<String?>(null) }
    var editingGroupId by remember { mutableStateOf<String?>(null) }
    var editDocumentNumber by remember { mutableStateOf("") }
    var editDocumentType by remember { mutableStateOf("T1") }
    var editCarrierSide by remember { mutableStateOf("DHL") }
    var editNotes by remember { mutableStateOf("") }
    var deleteTargetId by remember { mutableStateOf<String?>(null) }
    var photoTargetId by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf("") }

    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetId = photoTargetId
        if (uri != null && targetId != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            t1ViewModel.attachPhoto(targetId, uri.toString())
            appViewModel.speak("Dodano zdjęcie dokumentu")
        }
        photoTargetId = null
    }

    LaunchedEffect(cloudEnabled) {
        t1ViewModel.setCloudEnabled(cloudEnabled)
    }

    val packageCount = packageCountText.toIntOrNull() ?: 0
    val canAddDocument = documentNumber.isNotBlank() &&
        packageCount in 1..AtypicalViewModel.MAX_PACKAGES_PER_DOCUMENT

    val filteredGroups = remember(records, searchText, statusFilter) {
        val query = searchText.trim().uppercase()
        records
            .groupBy { it.documentGroupId.ifBlank { it.id } }
            .mapNotNull { (groupId, groupRecords) ->
                val ordered = groupRecords.sortedBy { it.packageIndex }
                val matching = ordered.filter { record ->
                    val matchesQuery = query.isBlank() ||
                        record.documentNumber.uppercase().contains(query) ||
                        record.id.uppercase().contains(query) ||
                        record.notes.uppercase().contains(query)
                    val matchesStatus = when (statusFilter) {
                        "W MAGAZYNIE" -> record.status == AtypicalViewModel.STATUS_IN_WAREHOUSE
                        "WYDANA" -> record.status == AtypicalViewModel.STATUS_RELEASED
                        else -> true
                    }
                    matchesQuery && matchesStatus
                }
                if (matching.isEmpty()) null else T1GroupUi(groupId, ordered, matching)
            }
            .sortedByDescending { group -> group.all.maxOfOrNull { it.createdAt } ?: 0L }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "t1_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        accentColor = SteelBorder
                    )
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "REJESTR T1 / MRN",
                                color = SteelTextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Osobny rejestr paczek nietypowych", color = SteelTextMuted, fontSize = 11.sp)
                        }
                        IconButton(
                            onClick = {
                                t1ViewModel.synchronizeNow()
                                appViewModel.speak("Synchronizacja rejestru T1")
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Synchronizuj T1", tint = SteelAccent)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SteelSurface2)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val streamAccent = colorForSnapshotState(streamHealth.state)
                        val streamAge = formatRelativeAgeShort(streamHealth.lastServerConfirmedAtMs ?: streamHealth.lastEventAtMs)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (streamHealth.isServerConfirmed && pendingCount == 0) Icons.Outlined.CloudDone else Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = if (pendingCount > 0) SteelWarning else streamAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$syncState • ${networkInfo.transportKind.shortBadge}",
                                color = SteelTextPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${streamHealth.state.badgeLabel} ($streamAge)",
                                color = streamAccent,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "KOLEJKA $pendingCount",
                                color = if (pendingCount > 0) SteelWarning else SteelTextMuted,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isSyncing) Text("SYNC", color = SteelWarning, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (streamHealth.hasPendingWrites) {
                            Text(
                                text = "Zapis SDK Firestore w toku (!hasPendingWrites oczekuje na ACK serwera)",
                                color = SteelWarning,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!isCloudAuthenticated && cloudEnabled) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        cloudScope.launch {
                                            performGoogleSignIn(
                                                context = context,
                                                onSuccess = { _, email ->
                                                    if (!email.isNullOrBlank()) {
                                                        appViewModel.setUserEmail(email)
                                                    }
                                                    cloudScope.launch {
                                                        appViewModel.restoreVerifiedGoogleSession(
                                                            forceTokenRefresh = true,
                                                            autoEnterIfLoggedOut = false
                                                        )
                                                    }
                                                    t1ViewModel.synchronizeNow()
                                                },
                                                onError = { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    },
                                    border = BorderStroke(1.dp, BorderLight),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("ZALOGUJ GOOGLE", color = SteelAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        cloudScope.launch {
                                            performBrowserGoogleSignIn(
                                                context = context,
                                                onSuccess = { _, email ->
                                                    if (!email.isNullOrBlank()) {
                                                        appViewModel.setUserEmail(email)
                                                    }
                                                    cloudScope.launch {
                                                        appViewModel.restoreVerifiedGoogleSession(
                                                            forceTokenRefresh = true,
                                                            autoEnterIfLoggedOut = false
                                                        )
                                                    }
                                                    t1ViewModel.synchronizeNow()
                                                },
                                                onError = { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    },
                                    border = BorderStroke(1.dp, SteelAccent.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("t1_browser_google_button")
                                ) {
                                    Text("PRZEGLĄDARKA", color = SteelAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (syncError.isNotBlank()) Text(syncError, color = SteelDanger, fontSize = 10.sp)
                    Text(
                        "Każda fizyczna paczka otrzymuje własny numer KK-NST. Jeden dokument może grupować wiele paczek.",
                        color = SteelTextMuted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        item(key = "t1_new_document") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        accentColor = SteelBorder
                    )
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        "DODAJ DOKUMENT",
                        color = SteelAccent,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = documentNumber,
                        onValueChange = { documentNumber = it; formError = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Numer T1 / MRN") },
                        colors = t1TextFieldColors()
                    )
                    OutlinedTextField(
                        value = packageCountText,
                        onValueChange = { packageCountText = it.filter(Char::isDigit).take(3); formError = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("Liczba colli / paczek") },
                        colors = t1TextFieldColors()
                    )

                    TextButton(
                        onClick = { advancedOptionsExpanded = !advancedOptionsExpanded },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            if (advancedOptionsExpanded) "UKRYJ OPCJE DODATKOWE" else "OPCJE DODATKOWE",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (advancedOptionsExpanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            T1ChoiceField(
                                label = "TYP DOKUMENTU",
                                value = documentType,
                                options = listOf("T1", "MRN"),
                                modifier = Modifier.weight(1f),
                                onValueChange = { documentType = it }
                            )
                            T1ChoiceField(
                                label = "STRONA",
                                value = carrierSide,
                                options = listOf("DHL", "FEDEX", "INNE"),
                                modifier = Modifier.weight(1f),
                                onValueChange = { carrierSide = it }
                            )
                        }
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Uwagi (opcjonalnie)") },
                            minLines = 2,
                            colors = t1TextFieldColors()
                        )
                    }

                    if (formError.isNotBlank()) Text(formError, color = SteelDanger, fontSize = 10.sp)

                    Button(
                        onClick = {
                            val savedType = documentType
                            val savedCount = packageCount
                            val saved = t1ViewModel.addDocument(
                                documentNumber,
                                packageCount,
                                documentType,
                                carrierSide,
                                notes,
                                activeUser
                            )
                            if (saved) {
                                appViewModel.speak("Dodano dokument $savedType, liczba paczek $savedCount")
                                documentNumber = ""
                                packageCountText = "1"
                                notes = ""
                                documentType = "T1"
                                carrierSide = "DHL"
                                advancedOptionsExpanded = false
                                formError = ""
                            } else {
                                formError = "Wpisz numer dokumentu i liczbę paczek od 1 do 999."
                                appViewModel.speak("Wpisz numer dokumentu i liczbę paczek")
                            }
                        },
                        enabled = canAddDocument,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonPrimaryBg,
                            contentColor = ButtonPrimaryText,
                            disabledContainerColor = SteelBorder,
                            disabledContentColor = SteelTextMuted
                        )
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("ZAPISZ DOKUMENT I UTWÓRZ PACZKI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item(key = "t1_search") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        accentColor = SteelBorder
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Szukaj: T1 / MRN / KK-NST") },
                    trailingIcon = if (searchText.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchText = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Wyczyść wyszukiwanie",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else null,
                    colors = t1TextFieldColors()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("WSZYSTKIE", "W MAGAZYNIE", "WYDANA").forEach { filter ->
                        val chipSelected = statusFilter == filter
                        FilterChip(
                            selected = chipSelected,
                            onClick = { statusFilter = filter },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = SteelSurface1,
                                labelColor = TextSecondary,
                                selectedContainerColor = SteelSurface2,
                                selectedLabelColor = SteelTextPrimary
                            ),
                            border = BorderStroke(1.dp, if (chipSelected) BorderActive else SteelBorder),
                            label = {
                                Text(
                                    when (filter) {
                                        "W MAGAZYNIE" -> "W MAGAZYNIE"
                                        "WYDANA" -> "WYDANE"
                                        else -> "WSZYSTKIE"
                                    },
                                    fontSize = 10.sp
                                )
                            }
                        )
                    }
                }
                Text(
                    "DOKUMENTY: ${filteredGroups.size}   •   PACZKI: ${filteredGroups.sumOf { it.visible.size }}",
                    color = SteelTextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (filteredGroups.isEmpty()) {
            item(key = "t1_empty") {
                val hasActiveFilters = searchText.isNotBlank() || statusFilter != "WSZYSTKIE"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = SteelBorder
                        )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = SteelTextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            "BRAK WYNIKÓW",
                            color = TextSecondary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Dodaj dokument lub zmień kryteria wyszukiwania.", color = SteelTextMuted, fontSize = 11.sp)
                        if (hasActiveFilters) {
                            OutlinedButton(
                                onClick = {
                                    searchText = ""
                                    statusFilter = "WSZYSTKIE"
                                },
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WYCZYŚĆ FILTRY", color = SteelAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredGroups, key = { it.groupId }) { group ->
                T1DocumentCard(
                    group = group,
                    expanded = expandedGroupId == group.groupId,
                    isAdmin = isAdmin,
                    onToggleExpanded = {
                        expandedGroupId = if (expandedGroupId == group.groupId) null else group.groupId
                    },
                    onEditGroup = {
                        val first = group.all.first()
                        editDocumentNumber = first.documentNumber
                        editDocumentType = first.documentType
                        editCarrierSide = first.carrierSide
                        editNotes = first.notes
                        editingGroupId = group.groupId
                    },
                    onStatusChange = { record, status ->
                        t1ViewModel.updatePackageStatus(record.id, status)
                        val spokenStatus = if (status == AtypicalViewModel.STATUS_RELEASED) "wydana" else "w magazynie"
                        appViewModel.speak("Zmieniono status paczki na $spokenStatus")
                    },
                    onPickPhoto = { recordId ->
                        photoTargetId = recordId
                        photoPicker.launch(arrayOf("image/*"))
                    },
                    onDelete = { recordId -> deleteTargetId = recordId }
                )
            }
        }
    }

    val editingGroup = editingGroupId
    if (editingGroup != null) {
        AlertDialog(
            onDismissRequest = { editingGroupId = null },
            title = { Text("EDYTUJ DOKUMENT", color = SteelTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Zmiana obejmie wszystkie paczki należące do tego dokumentu.", color = SteelTextMuted, fontSize = 11.sp)
                    OutlinedTextField(
                        value = editDocumentNumber,
                        onValueChange = { editDocumentNumber = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Numer T1 / MRN") },
                        colors = t1TextFieldColors()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T1ChoiceField("TYP", editDocumentType, listOf("T1", "MRN"), Modifier.weight(1f)) { editDocumentType = it }
                        T1ChoiceField("STRONA", editCarrierSide, listOf("DHL", "FEDEX", "INNE"), Modifier.weight(1f)) { editCarrierSide = it }
                    }
                    OutlinedTextField(
                        value = editNotes,
                        onValueChange = { editNotes = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Uwagi") },
                        minLines = 2,
                        colors = t1TextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updatedOk = t1ViewModel.updateDocumentGroup(
                            editingGroup,
                            editDocumentNumber,
                            editDocumentType,
                            editCarrierSide,
                            editNotes
                        )
                        if (updatedOk) {
                            appViewModel.speak("Zaktualizowano dokument $editDocumentType")
                        }
                        editingGroupId = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ButtonPrimaryBg,
                        contentColor = ButtonPrimaryText
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ZAPISZ ZMIANY", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingGroupId = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    val deleteId = deleteTargetId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetId = null },
            title = { Text("USUNĄĆ PACZKĘ?", color = SteelTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Operacja zostanie zapisana w kolejce i usunięcie zostanie wysłane do Firestore po połączeniu.", color = SteelTextMuted) },
            confirmButton = {
                Button(
                    onClick = {
                        if (t1ViewModel.deletePackage(deleteId, isAdmin || activeUser.isNotBlank())) {
                            appViewModel.speak("Usunięto paczkę z rejestru")
                        }
                        deleteTargetId = null
                    },
                    enabled = isAdmin || activeUser.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SteelDanger, contentColor = OnNeonInk),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("USUŃ", fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { deleteTargetId = null },
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
private fun T1DocumentCard(
    group: T1GroupUi,
    expanded: Boolean,
    isAdmin: Boolean,
    onToggleExpanded: () -> Unit,
    onEditGroup: () -> Unit,
    onStatusChange: (AtypicalRecord, String) -> Unit,
    onPickPhoto: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val first = group.all.first()
    val inWarehouse = group.all.count { it.status == AtypicalViewModel.STATUS_IN_WAREHOUSE }
    val released = group.all.count { it.status == AtypicalViewModel.STATUS_RELEASED }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SteelSurface1)
            .border(1.dp, if (expanded) BorderActive else SteelBorder, RoundedCornerShape(14.dp))
    ) {
        Column {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        first.documentNumber,
                        color = SteelTextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(if (expanded) "ZWIŃ  ▴" else "ROZWIŃ  ▾", color = SteelAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Text("${first.documentType}  •  ${first.carrierSide}", color = SteelTextMuted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("PACZKI: ${group.all.size}", color = SteelTextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("NA STANIE: $inWarehouse", color = SteelSuccess, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("WYDANE: $released", color = SteelTextMuted, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                if (group.visible.size < group.all.size) {
                    Text("FILTR POKAZUJE ${group.visible.size} Z ${group.all.size} PACZEK", color = SteelAccent, fontSize = 9.sp)
                }
            }

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onEditGroup,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("EDYTUJ DOKUMENT", color = SteelAccent, fontSize = 9.sp)
                    }
                }

                group.visible.forEach { record ->
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SteelSurface2)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(record.id, color = SteelAccent, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("PACZKA ${record.packageIndex} / ${record.packageTotal}", color = SteelTextMuted, fontSize = 9.sp)
                            }
                            Text(
                                record.status,
                                color = if (record.status == AtypicalViewModel.STATUS_IN_WAREHOUSE) SteelSuccess else SteelTextMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (record.photoUri.isNotBlank()) {
                            val context = LocalContext.current
                            val photoRequest = remember(record.photoUri, context) {
                                ImageRequest.Builder(context)
                                    .data(Uri.parse(record.photoUri))
                                    .crossfade(160)
                                    .build()
                            }
                            AsyncImage(
                                model = photoRequest,
                                contentDescription = "Zdjęcie paczki ${record.id}",
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    onStatusChange(
                                        record,
                                        if (record.status == AtypicalViewModel.STATUS_IN_WAREHOUSE) {
                                            AtypicalViewModel.STATUS_RELEASED
                                        } else {
                                            AtypicalViewModel.STATUS_IN_WAREHOUSE
                                        }
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    if (record.status == AtypicalViewModel.STATUS_IN_WAREHOUSE) "OZNACZ WYDANĄ" else "PRZYWRÓĆ",
                                    color = SteelAccent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = { onPickPhoto(record.id) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, tint = SteelTextMuted, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(if (record.photoUri.isBlank()) "ZDJĘCIE" else "ZMIEŃ ZDJĘCIE", color = SteelTextMuted, fontSize = 9.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDelete(record.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Usuń paczkę", tint = SteelDanger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun T1ChoiceField(
    label: String,
    value: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = SteelTextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Text(value, color = SteelTextPrimary, fontSize = 10.sp, maxLines = 1)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = SteelSurface2,
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option, fontSize = 12.sp, color = SteelTextPrimary) },
                        onClick = {
                            onValueChange(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun t1TextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = SteelTextPrimary,
    unfocusedTextColor = SteelTextPrimary,
    focusedContainerColor = SurfaceInput,
    unfocusedContainerColor = SurfaceInput,
    focusedBorderColor = SteelAccent,
    unfocusedBorderColor = BorderLight.copy(alpha = 0.75f),
    focusedLabelColor = SteelAccent,
    unfocusedLabelColor = TextSecondary.copy(alpha = 0.9f),
    cursorColor = SteelAccent
)
