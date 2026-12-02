package com.buildinggovernance.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private enum class BuildingSubTab(val label: String) {
    Apartments("Căn hộ"),
    Stacks("Trục (Stack)"),
    Towers("Tháp & Diện tích"),
    Profile("Hồ sơ"),
    Board("Ban Quản trị"),
}

@Composable
fun BuildingScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("building", "create")
    val canUpdate = viewModel.can("building", "update")
    val canDelete = viewModel.can("building", "delete")
    val canExport = viewModel.can("building", "export")

    var subTab by remember { mutableStateOf(BuildingSubTab.Apartments) }
    var profile by remember(wsId) { mutableStateOf<BuildingProfile?>(null) }
    var towers by remember(wsId) { mutableStateOf<List<Tower>>(emptyList()) }
    var floors by remember(wsId) { mutableStateOf<List<FloorItem>>(emptyList()) }
    var stacks by remember(wsId) { mutableStateOf<List<ApartmentStack>>(emptyList()) }
    var apartments by remember(wsId) { mutableStateOf<List<Apartment>>(emptyList()) }
    var boardMembers by remember(wsId) { mutableStateOf<List<BoardMember>>(emptyList()) }

    var selectedTowerId by remember(wsId) { mutableStateOf("") }
    var searchCode by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var contactFilter by remember { mutableStateOf<Boolean?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var pendingExportResource by remember { mutableStateOf<String?>(null) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val res = pendingExportResource
        pendingExportResource = null
        if (uri != null && res != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { token, api -> api.exportCsv(token, wsId, res) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất tệp CSV thành công."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            val loadedProfile = viewModel.runAuthed { t, a -> a.building(t, wsId) }
            val loadedTowers = viewModel.runAuthed { t, a -> a.towers(t, wsId) }
            val loadedStacks = viewModel.runAuthed { t, a -> a.stacks(t, wsId) }
            val loadedApts = viewModel.runAuthed { t, a -> a.apartments(t, wsId) }
            val loadedBoard = viewModel.runAuthed { t, a -> a.boardMembers(t, wsId) }
            val activeTowerId = selectedTowerId.takeIf { id -> loadedTowers.any { it.id == id } }
                ?: loadedTowers.firstOrNull()?.id.orEmpty()

            profile = loadedProfile
            towers = loadedTowers
            selectedTowerId = activeTowerId
            stacks = loadedStacks
            apartments = loadedApts
            boardMembers = loadedBoard
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu tòa nhà."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(wsId, reloadKey, selectedTowerId) {
        if (wsId.isBlank() || selectedTowerId.isBlank()) {
            floors = emptyList()
            return@LaunchedEffect
        }
        try {
            floors = viewModel.runAuthed { t, a -> a.floors(t, wsId, selectedTowerId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách tầng."
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = subTab.ordinal, edgePadding = 12.dp) {
            BuildingSubTab.entries.forEach { tab ->
                Tab(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    text = { Text(tab.label) },
                )
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            when (subTab) {
                BuildingSubTab.Apartments -> ApartmentsSection(
                    apartments = apartments,
                    towers = towers,
                    floors = floors,
                    stacks = stacks,
                    selectedTowerId = selectedTowerId,
                    onSelectTower = { selectedTowerId = it },
                    searchCode = searchCode,
                    onSearchChange = { searchCode = it },
                    statusFilter = statusFilter,
                    onStatusFilter = { statusFilter = it },
                    contactFilter = contactFilter,
                    onContactFilter = { contactFilter = it },
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    canDelete = canDelete,
                    canExport = canExport,
                    saving = saving,
                    onExport = { pendingExportResource = "apartments"; exportPicker.launch("apartments.csv") },
                    onAttachments = { apt ->
                        viewModel.openOverlay(OverlayDestination.Attachments("apartment", apt.id, apt.apartmentCode))
                    },
                    onSaveApartment = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createApartment(t, wsId, payload) }
                                    info = "Đã tạo căn hộ mới."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateApartment(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật căn hộ ${existing.apartmentCode}."
                                }
                                reloadKey += 1
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu căn hộ."
                            } finally { saving = false }
                        }
                    },
                    onDeleteApartment = { apt ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteApartment(t, wsId, apt.id, apt.updatedAt) }
                                info = "Đã xóa mềm căn hộ ${apt.apartmentCode}."
                                reloadKey += 1
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể xóa căn hộ."
                            } finally { saving = false }
                        }
                    },
                )

                BuildingSubTab.Stacks -> StacksSection(
                    towers = towers,
                    stacks = stacks,
                    selectedTowerId = selectedTowerId,
                    onSelectTower = { selectedTowerId = it },
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    saving = saving,
                    onSaveStack = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createStack(t, wsId, payload) }
                                    info = "Đã tạo trục căn hộ."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateStack(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật trục (các căn hộ ghi đè riêng được giữ nguyên)."
                                }
                                reloadKey += 1
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu trục."
                            } finally { saving = false }
                        }
                    },
                )

                BuildingSubTab.Towers -> TowersSection(
                    towers = towers,
                    floors = floors,
                    apartments = apartments,
                    selectedTowerId = selectedTowerId,
                    onSelectTower = { selectedTowerId = it },
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    canDelete = canDelete,
                    saving = saving,
                    onSaveTower = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    val created = viewModel.runAuthed { t, a -> a.createTower(t, wsId, payload) }
                                    selectedTowerId = created.id
                                    info = "Đã tạo tháp ${created.code}."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateTower(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật tháp ${existing.code}."
                                }
                                reloadKey += 1
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu tháp."
                            } finally { saving = false }
                        }
                    },
                    onDeleteTower = { tw ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteTower(t, wsId, tw.id, tw.updatedAt) }
                                info = "Đã xóa mềm tháp ${tw.code}."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                BuildingSubTab.Profile -> ProfileSection(
                    profile = profile,
                    towers = towers,
                    apartmentsCount = apartments.size,
                    canUpdate = canUpdate,
                    saving = saving,
                    onSave = { payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                profile = viewModel.runAuthed { t, a -> a.updateBuilding(t, wsId, profile?.updatedAt, payload) }
                                info = "Đã cập nhật hồ sơ tòa nhà."
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu hồ sơ."
                            } finally { saving = false }
                        }
                    },
                )

                BuildingSubTab.Board -> BoardMembersSection(
                    members = boardMembers,
                    apartments = apartments,
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    canDelete = canDelete,
                    canExport = canExport,
                    saving = saving,
                    onExport = { pendingExportResource = "board-members"; exportPicker.launch("ban-quan-tri.csv") },
                    onSave = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createBoardMember(t, wsId, payload) }
                                    info = "Đã thêm thành viên BQT."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateBoardMember(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật thông tin thành viên BQT."
                                }
                                reloadKey += 1
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu thành viên BQT."
                            } finally { saving = false }
                        }
                    },
                    onDelete = { bm ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteBoardMember(t, wsId, bm.id, bm.updatedAt) }
                                info = "Đã xóa mềm hồ sơ ${bm.fullName}."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun ApartmentsSection(
    apartments: List<Apartment>,
    towers: List<Tower>,
    floors: List<FloorItem>,
    stacks: List<ApartmentStack>,
    selectedTowerId: String,
    onSelectTower: (String) -> Unit,
    searchCode: String,
    onSearchChange: (String) -> Unit,
    statusFilter: String?,
    onStatusFilter: (String?) -> Unit,
    contactFilter: Boolean?,
    onContactFilter: (Boolean?) -> Unit,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (Apartment) -> Unit,
    onSaveApartment: (Apartment?, JSONObject) -> Unit,
    onDeleteApartment: (Apartment) -> Unit,
) {
    var editing by remember { mutableStateOf<Apartment?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Apartment?>(null) }

    val filtered = remember(apartments, searchCode, selectedTowerId, statusFilter, contactFilter) {
        apartments.filter { apt ->
            (searchCode.isBlank() || apt.apartmentCode.contains(searchCode.trim(), ignoreCase = true)) &&
                (selectedTowerId.isBlank() || apt.towerId == selectedTowerId) &&
                (statusFilter == null || apt.status == statusFilter) &&
                (contactFilter == null ||
                    (contactFilter && (apt.contactName.isNotBlank() || apt.contactPhone.isNotBlank())) ||
                    (!contactFilter && apt.contactName.isBlank() && apt.contactPhone.isBlank()))
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Căn hộ (${filtered.size}/${apartments.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("Xuất CSV") }
            if (canCreate && towers.isNotEmpty()) Button(onClick = { showCreate = true }) { Text("+ Căn hộ") }
        }
    }
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = searchCode,
        onValueChange = onSearchChange,
        label = { Text("Tìm mã căn hộ (vd: 1205-A)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))

    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(selected = selectedTowerId.isBlank(), onClick = { onSelectTower("") }, label = { Text("Mọi tháp") })
        towers.forEach { tw ->
            FilterChip(selected = selectedTowerId == tw.id, onClick = { onSelectTower(tw.id) }, label = { Text("Tháp ${tw.code}") })
        }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(selected = statusFilter == null, onClick = { onStatusFilter(null) }, label = { Text("Mọi trạng thái") })
        listOf("owner_occupied", "rented", "vacant", "not_handed_over", "unknown").forEach { st ->
            FilterChip(selected = statusFilter == st, onClick = { onStatusFilter(if (statusFilter == st) null else st) }, label = { Text(apartmentStatusLabel(st)) })
        }
        FilterChip(
            selected = contactFilter == true,
            onClick = { onContactFilter(if (contactFilter == true) null else true) },
            label = { Text("Có liên hệ") },
        )
    }

    Spacer(Modifier.height(8.dp))
    if (filtered.isEmpty()) {
        EmptyStateCard("Chưa có căn hộ khớp bộ lọc", "Hãy tạo tháp trước rồi thêm căn hộ. Mã căn hộ như 1205-A được server tự sinh.")
    } else {
        filtered.forEach { apt ->
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(apt.apartmentCode, style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            apartmentStatusLabel(apt.status),
                            when (apt.status) {
                                "owner_occupied" -> BrandSuccessContainer
                                "rented" -> BrandPrimaryContainer
                                "not_handed_over" -> BrandWarningContainer
                                else -> BrandSurfaceVariant
                            },
                            when (apt.status) {
                                "owner_occupied" -> BrandSuccess
                                "rented" -> BrandPrimary
                                "not_handed_over" -> BrandWarning
                                else -> BrandMutedText
                            },
                        )
                    }
                    val meta = buildList {
                        if (apt.effectiveApartmentType.isNotBlank()) add(apt.effectiveApartmentType)
                        apt.effectiveAreaSqm?.let { add("$it m²") }
                        if (apt.apartmentTypeOverride.isNotBlank() || apt.areaSqmOverride != null) add("Ghi đè riêng")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    if (apt.status in listOf("owner_occupied", "rented") && apt.contactName.isNotBlank()) {
                        Text("Liên hệ: ${apt.contactName} · ${apt.contactPhone}", style = MaterialTheme.typography.bodyMedium)
                    } else if (apt.contactName.isNotBlank()) {
                        Text("Liên hệ lưu giữ (đã ẩn): ${apt.contactName} · ${apt.contactPhone}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    }
                    if (apt.handoverDate.isNotBlank()) Text("Bàn giao: ${apt.handoverDate}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canUpdate) TextButton(enabled = !saving, onClick = { editing = apt }) { Text("Sửa") }
                        TextButton(onClick = { onAttachments(apt) }) { Text("Tệp") }
                        if (canDelete) TextButton(enabled = !saving, onClick = { deleteTarget = apt }) { Text("Xóa", color = BrandError) }
                    }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        ApartmentFormDialog(
            existing = editing,
            towers = towers,
            floors = floors,
            stacks = stacks,
            defaultTowerId = editing?.towerId ?: selectedTowerId.ifBlank { towers.firstOrNull()?.id.orEmpty() },
            onDismiss = { showCreate = false; editing = null },
            onSubmit = { payload ->
                onSaveApartment(editing, payload)
                showCreate = false
                editing = null
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa căn hộ ${target.apartmentCode}?",
            message = "Bản ghi sẽ được xóa mềm và lưu lại lịch sử kiểm toán.",
            confirmText = "Xóa",
            onConfirm = { onDeleteApartment(target); deleteTarget = null },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun ApartmentFormDialog(
    existing: Apartment?,
    towers: List<Tower>,
    floors: List<FloorItem>,
    stacks: List<ApartmentStack>,
    defaultTowerId: String,
    onDismiss: () -> Unit,
    onSubmit: (JSONObject) -> Unit,
) {
    var towerId by remember { mutableStateOf(defaultTowerId) }
    var floorId by remember { mutableStateOf(existing?.floorId ?: floors.firstOrNull { it.towerId == towerId }?.id.orEmpty()) }
    var aptNum by remember { mutableStateOf(existing?.apartmentNumber?.toString() ?: "") }
    var status by remember { mutableStateOf(existing?.status ?: "unknown") }
    var useOverride by remember { mutableStateOf(existing != null && (existing.apartmentTypeOverride.isNotBlank() || existing.areaSqmOverride != null)) }
    var typeOverride by remember { mutableStateOf(existing?.apartmentTypeOverride ?: "") }
    var areaOverride by remember { mutableStateOf(existing?.areaSqmOverride?.toString() ?: "") }
    var contactName by remember { mutableStateOf(existing?.contactName ?: "") }
    var contactPhone by remember { mutableStateOf(existing?.contactPhone ?: "") }
    var contactEmail by remember { mutableStateOf(existing?.contactEmail ?: "") }
    var contactNotes by remember { mutableStateOf(existing?.contactNotes ?: "") }
    var handoverDate by remember { mutableStateOf(existing?.handoverDate ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var confirmReplaceContact by remember { mutableStateOf(false) }

    val matchingStack = remember(towerId, aptNum, stacks) {
        val num = aptNum.toIntOrNull()
        if (num != null) stacks.firstOrNull { it.towerId == towerId && it.stackNumber == num } else null
    }
    val towerFloors = remember(floors, towerId) { floors.filter { it.towerId == towerId } }
    LaunchedEffect(towerId, towerFloors) {
        if (existing == null && towerFloors.none { it.id == floorId }) {
            floorId = towerFloors.firstOrNull()?.id.orEmpty()
        }
    }

    val needsContact = status == "owner_occupied" || status == "rented"
    val canSave = (existing != null || (towerId.isNotBlank() && floorId.isNotBlank() && aptNum.toIntOrNull()?.let { it in 1..99 } == true)) &&
        (!needsContact || (contactName.isNotBlank() && contactPhone.isNotBlank()))

    fun buildAndSubmit() {
        val p = JSONObject().put("status", status)
        if (existing == null) {
            p.put("tower_id", towerId)
                .put("floor_id", floorId)
                .put("apartment_number", aptNum.toInt())
        }
        if (useOverride) {
            p.put("apartment_type_override", typeOverride.trim().ifBlank { JSONObject.NULL })
            p.put("area_sqm_override", areaOverride.toDoubleOrNull() ?: JSONObject.NULL)
        } else if (existing != null) {
            p.put("apartment_type_override", JSONObject.NULL)
            p.put("area_sqm_override", JSONObject.NULL)
        }
        if (needsContact) {
            p.put("contact_name", contactName.trim())
            p.put("contact_phone", contactPhone.trim())
            if (contactEmail.isNotBlank()) p.put("contact_email", contactEmail.trim()) else if (existing != null) p.put("contact_email", JSONObject.NULL)
            if (contactNotes.isNotBlank()) p.put("contact_notes", contactNotes.trim()) else if (existing != null) p.put("contact_notes", JSONObject.NULL)
        }
        if (handoverDate.isNotBlank()) p.put("handover_date", handoverDate.trim())
        if (notes.isNotBlank()) p.put("notes", notes.trim())
        onSubmit(p)
    }

    if (confirmReplaceContact) {
        ConfirmDialog(
            title = "Thay thế thông tin liên hệ?",
            message = "Căn hộ này đang lưu liên hệ cũ (${existing?.contactName} · ${existing?.contactPhone}). Bạn chắc chắn muốn thay bằng liên hệ mới?",
            confirmText = "Thay thế",
            onConfirm = { confirmReplaceContact = false; buildAndSubmit() },
            onDismiss = { confirmReplaceContact = false },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Thêm căn hộ" else "Sửa ${existing.apartmentCode}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing == null) {
                    Text("Chọn Tháp:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        towers.forEach { tw ->
                            FilterChip(selected = towerId == tw.id, onClick = { towerId = tw.id }, label = { Text("Tháp ${tw.code}") })
                        }
                    }
                    Text("Chọn Tầng:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        towerFloors.take(15).forEach { fl ->
                            FilterChip(selected = floorId == fl.id, onClick = { floorId = fl.id }, label = { Text("${fl.floorNumber}") })
                        }
                    }
                    OutlinedTextField(
                        value = aptNum,
                        onValueChange = { aptNum = it.filter(Char::isDigit) },
                        label = { Text("Số căn hộ (1–99)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (matchingStack != null && (matchingStack.apartmentType.isNotBlank() || matchingStack.areaSqm != null)) {
                    Text(
                        "Thừa kế trục ${matchingStack.stackNumber}: ${matchingStack.apartmentType} · ${matchingStack.areaSqm ?: "-"} m²",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandPrimary,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ghi đè loại / diện tích riêng")
                    Switch(checked = useOverride, onCheckedChange = { useOverride = it })
                }
                if (useOverride) {
                    OutlinedTextField(typeOverride, { typeOverride = it }, label = { Text("Loại căn hộ riêng (vd: Penthouse)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(areaOverride, { areaOverride = it }, label = { Text("Diện tích riêng (m²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }

                Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("unknown", "not_handed_over", "owner_occupied", "rented", "vacant").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(apartmentStatusLabel(st)) })
                    }
                }
                if (needsContact) {
                    Text(
                        if (status == "owner_occupied") "Liên hệ chủ sở hữu đang ở:" else "Liên hệ người thuê hiện tại:",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    OutlinedTextField(contactName, { contactName = it }, label = { Text("Họ tên *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(contactPhone, { contactPhone = it }, label = { Text("Số điện thoại *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(contactEmail, { contactEmail = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(contactNotes, { contactNotes = it }, label = { Text("Ghi chú liên hệ") }, modifier = Modifier.fillMaxWidth())
                } else if (existing != null && existing.contactName.isNotBlank()) {
                    Text(
                        "Liên hệ cũ (${existing.contactName}) được giữ lại an toàn khi ẩn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                }
                OutlinedTextField(handoverDate, { handoverDate = it }, label = { Text("Ngày bàn giao căn hộ (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = canSave, onClick = {
                val replaced = existing != null && existing.contactName.isNotBlank() && needsContact &&
                    (existing.contactName != contactName.trim() || existing.contactPhone != contactPhone.trim())
                if (replaced) confirmReplaceContact = true else buildAndSubmit()
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun StacksSection(
    towers: List<Tower>,
    stacks: List<ApartmentStack>,
    selectedTowerId: String,
    onSelectTower: (String) -> Unit,
    canCreate: Boolean,
    canUpdate: Boolean,
    saving: Boolean,
    onSaveStack: (ApartmentStack?, JSONObject) -> Unit,
) {
    var editing by remember { mutableStateOf<ApartmentStack?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    val filtered = if (selectedTowerId.isBlank()) stacks else stacks.filter { it.towerId == selectedTowerId }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Trục căn hộ (${filtered.size})", style = MaterialTheme.typography.titleLarge)
        if (canCreate && towers.isNotEmpty()) Button(onClick = { showCreate = true }) { Text("+ Trục") }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = selectedTowerId.isBlank(), onClick = { onSelectTower("") }, label = { Text("Mọi tháp") })
        towers.forEach { tw ->
            FilterChip(selected = selectedTowerId == tw.id, onClick = { onSelectTower(tw.id) }, label = { Text("Tháp ${tw.code}") })
        }
    }
    Spacer(Modifier.height(8.dp))
    if (filtered.isEmpty()) {
        EmptyStateCard("Chưa có định nghĩa Trục (Stack)", "Các căn hộ cùng số trục trong 1 tháp sẽ tự động thừa kế loại căn hộ và diện tích.")
    } else {
        filtered.forEach { st ->
            val twCode = towers.firstOrNull { it.id == st.towerId }?.code ?: "?"
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tháp $twCode · Trục ${st.stackNumber.toString().padStart(2, '0')}", style = MaterialTheme.typography.titleMedium)
                        Text("${st.apartmentType.ifBlank { "Chưa rõ loại" }} · ${st.areaSqm?.let { "$it m²" } ?: "Chưa có diện tích"}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        if (st.notes.isNotBlank()) Text(st.notes, style = MaterialTheme.typography.bodySmall)
                    }
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = st }) { Text("Sửa") }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var towerId by remember { mutableStateOf(editing?.towerId ?: selectedTowerId.ifBlank { towers.firstOrNull()?.id.orEmpty() }) }
        var stackNum by remember { mutableStateOf(editing?.stackNumber?.toString() ?: "") }
        var aptType by remember { mutableStateOf(editing?.apartmentType ?: "") }
        var area by remember { mutableStateOf(editing?.areaSqm?.toString() ?: "") }
        var notes by remember { mutableStateOf(editing?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Thêm trục căn hộ" else "Sửa trục ${editing!!.stackNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing == null) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            towers.forEach { tw ->
                                FilterChip(selected = towerId == tw.id, onClick = { towerId = tw.id }, label = { Text("Tháp ${tw.code}") })
                            }
                        }
                        OutlinedTextField(stackNum, { stackNum = it.filter(Char::isDigit) }, label = { Text("Số trục (1–99)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(aptType, { aptType = it }, label = { Text("Loại căn hộ (Studio/1BR/2BR/3BR...)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(area, { area = it }, label = { Text("Diện tích (m²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = editing != null || (towerId.isNotBlank() && stackNum.toIntOrNull()?.let { it in 1..99 } == true),
                    onClick = {
                        val p = JSONObject()
                        if (editing == null) p.put("tower_id", towerId).put("stack_number", stackNum.toInt())
                        p.put("apartment_type", aptType.trim().ifBlank { JSONObject.NULL })
                        p.put("area_sqm", area.toDoubleOrNull() ?: JSONObject.NULL)
                        p.put("notes", notes.trim().ifBlank { JSONObject.NULL })
                        onSaveStack(editing, p)
                        showCreate = false; editing = null
                    },
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun TowersSection(
    towers: List<Tower>,
    floors: List<FloorItem>,
    apartments: List<Apartment>,
    selectedTowerId: String,
    onSelectTower: (String) -> Unit,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    saving: Boolean,
    onSaveTower: (Tower?, JSONObject) -> Unit,
    onDeleteTower: (Tower) -> Unit,
) {
    var editing by remember { mutableStateOf<Tower?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    val totalRes = towers.sumOf { it.residentialAreaSqm ?: 0.0 }
    val totalSrv = towers.sumOf { it.serviceAreaSqm ?: 0.0 }
    val totalCom = towers.sumOf { it.communityAreaSqm ?: 0.0 }

    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Tổng diện tích toàn tòa nhà", style = MaterialTheme.typography.titleMedium)
            Text("Ở: $totalRes m² · Dịch vụ: $totalSrv m² · Cộng đồng: $totalCom m²", style = MaterialTheme.typography.bodyMedium, color = BrandPrimary)
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Các tháp (${towers.size})", style = MaterialTheme.typography.titleLarge)
        if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Thêm tháp") }
    }
    Spacer(Modifier.height(8.dp))

    towers.forEach { tw ->
        val aptCount = apartments.count { it.towerId == tw.id }
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tháp ${tw.code} · ${tw.totalFloors} tầng · $aptCount căn hộ", style = MaterialTheme.typography.titleMedium)
                Text("Diện tích ở: ${tw.residentialAreaSqm ?: 0.0} m² · Dịch vụ: ${tw.serviceAreaSqm ?: 0.0} m² · Cộng đồng: ${tw.communityAreaSqm ?: 0.0} m²", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onSelectTower(tw.id) }) {
                        Text(if (selectedTowerId == tw.id) "Đang xem tầng" else "Xem tầng")
                    }
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = tw }) { Text("Sửa") }
                    if (canDelete) TextButton(enabled = !saving, onClick = { onDeleteTower(tw) }) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }

    if (floors.isNotEmpty()) {
        val twCode = towers.firstOrNull { it.id == selectedTowerId }?.code.orEmpty()
        SectionHeader("Tầng của Tháp $twCode (${floors.size})")
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            floors.forEach { fl ->
                StatusPill("Tầng ${fl.floorNumber}", BrandSurfaceVariant, BrandMutedText)
            }
        }
    }

    if (showCreate || editing != null) {
        var code by remember { mutableStateOf(editing?.code ?: "") }
        var totalFloors by remember { mutableStateOf(editing?.totalFloors?.toString() ?: "") }
        var basementFloors by remember { mutableStateOf(editing?.basementFloors?.toString() ?: "0") }
        var resArea by remember { mutableStateOf(editing?.residentialAreaSqm?.toString() ?: "") }
        var srvArea by remember { mutableStateOf(editing?.serviceAreaSqm?.toString() ?: "") }
        var comArea by remember { mutableStateOf(editing?.communityAreaSqm?.toString() ?: "") }
        var notes by remember { mutableStateOf(editing?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Thêm tháp" else "Sửa Tháp ${editing!!.code}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.uppercase() }, label = { Text("Mã tháp (vd: A, B) *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(totalFloors, { totalFloors = it.filter(Char::isDigit) }, label = { Text("Tổng số tầng *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(basementFloors, { basementFloors = it.filter(Char::isDigit) }, label = { Text("Số tầng hầm") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(resArea, { resArea = it }, label = { Text("Diện tích ở (m²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(srvArea, { srvArea = it }, label = { Text("Diện tích dịch vụ (m²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(comArea, { comArea = it }, label = { Text("Diện tích sinh hoạt cộng đồng (m²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = code.isNotBlank() && totalFloors.toIntOrNull() != null,
                    onClick = {
                        val p = JSONObject()
                            .put("code", code.trim())
                            .put("total_floors", totalFloors.toInt())
                            .put("basement_floors", basementFloors.toIntOrNull() ?: 0)
                        resArea.toDoubleOrNull()?.let { p.put("residential_area_sqm", it) }
                        srvArea.toDoubleOrNull()?.let { p.put("service_area_sqm", it) }
                        comArea.toDoubleOrNull()?.let { p.put("community_area_sqm", it) }
                        if (notes.isNotBlank()) p.put("notes", notes.trim())
                        onSaveTower(editing, p)
                        showCreate = false; editing = null
                    },
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun ProfileSection(
    profile: BuildingProfile?,
    towers: List<Tower>,
    apartmentsCount: Int,
    canUpdate: Boolean,
    saving: Boolean,
    onSave: (JSONObject) -> Unit,
) {
    var name by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.name ?: "") }
    var address by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.address ?: "") }
    var totalFloors by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.totalFloors?.toString() ?: "") }
    var basementFloors by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.basementFloors?.toString() ?: "") }
    var operator by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.operatorCompany ?: "") }
    var hotline by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.hotline ?: "") }
    var website by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.website ?: "") }
    var notes by remember(profile?.id, profile?.updatedAt) { mutableStateOf(profile?.notes ?: "") }

    Text("Hồ sơ chung cư", style = MaterialTheme.typography.titleLarge)
    Text("${towers.size} tháp · $apartmentsCount căn hộ (tự động tính từ danh sách)", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
    Spacer(Modifier.height(10.dp))

    OutlinedTextField(name, { name = it }, enabled = canUpdate, label = { Text("Tên chung cư / tòa nhà *") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(address, { address = it }, enabled = canUpdate, label = { Text("Địa chỉ") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(totalFloors, { totalFloors = it.filter(Char::isDigit) }, enabled = canUpdate, label = { Text("Số tầng") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        OutlinedTextField(basementFloors, { basementFloors = it.filter(Char::isDigit) }, enabled = canUpdate, label = { Text("Số hầm") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(operator, { operator = it }, enabled = canUpdate, label = { Text("Đơn vị quản lý vận hành") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(hotline, { hotline = it }, enabled = canUpdate, label = { Text("Hotline BQL") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(website, { website = it }, enabled = canUpdate, label = { Text("Website") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(notes, { notes = it }, enabled = canUpdate, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))

    if (canUpdate) {
        Button(
            enabled = !saving && name.isNotBlank(),
            onClick = {
                val p = JSONObject()
                    .put("name", name.trim())
                    .put("address", address.trim().ifBlank { JSONObject.NULL })
                    .put("total_floors", totalFloors.toIntOrNull() ?: JSONObject.NULL)
                    .put("basement_floors", basementFloors.toIntOrNull() ?: JSONObject.NULL)
                    .put("operator_company", operator.trim().ifBlank { JSONObject.NULL })
                    .put("hotline", hotline.trim().ifBlank { JSONObject.NULL })
                    .put("website", website.trim().ifBlank { JSONObject.NULL })
                    .put("notes", notes.trim().ifBlank { JSONObject.NULL })
                onSave(p)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (saving) "Đang lưu…" else "Lưu hồ sơ tòa nhà") }
    }
}

@Composable
private fun BoardMembersSection(
    members: List<BoardMember>,
    apartments: List<Apartment>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onSave: (BoardMember?, JSONObject) -> Unit,
    onDelete: (BoardMember) -> Unit,
) {
    var editing by remember { mutableStateOf<BoardMember?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Thành viên Ban Quản trị (${members.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ BQT") }
        }
    }
    Text("Hồ sơ nghiệp vụ BQT; không cấp quyền đăng nhập ứng dụng.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
    Spacer(Modifier.height(8.dp))

    members.forEach { bm ->
        val aptCode = apartments.firstOrNull { it.id == bm.apartmentId }?.apartmentCode
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${bm.fullName} · ${bm.position}", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        if (bm.active) "Đang hoạt động" else "Ngưng",
                        if (bm.active) BrandSuccessContainer else BrandSurfaceVariant,
                        if (bm.active) BrandSuccess else BrandMutedText,
                    )
                }
                val infoLine = listOfNotNull(bm.phone.takeIf { it.isNotBlank() }, bm.email.takeIf { it.isNotBlank() }, aptCode?.let { "Căn $it" }).joinToString(" · ")
                if (infoLine.isNotBlank()) Text(infoLine, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = bm }) { Text("Sửa") }
                    if (canDelete) TextButton(enabled = !saving, onClick = { onDelete(bm) }) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var fullName by remember { mutableStateOf(editing?.fullName ?: "") }
        var position by remember { mutableStateOf(editing?.position ?: "Thành viên") }
        var phone by remember { mutableStateOf(editing?.phone ?: "") }
        var email by remember { mutableStateOf(editing?.email ?: "") }
        var aptId by remember { mutableStateOf(editing?.apartmentId ?: "") }
        var active by remember { mutableStateOf(editing?.active ?: true) }
        var notes by remember { mutableStateOf(editing?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Thêm thành viên BQT" else "Sửa thành viên BQT") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(fullName, { fullName = it }, label = { Text("Họ tên *") }, modifier = Modifier.fillMaxWidth())
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Trưởng ban", "Phó ban", "Thành viên").forEach { pos ->
                            FilterChip(selected = position == pos, onClick = { position = pos }, label = { Text(pos) })
                        }
                    }
                    OutlinedTextField(position, { position = it }, label = { Text("Chức vụ *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("Số điện thoại") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    if (apartments.isNotEmpty()) {
                        Text("Căn hộ liên kết:", style = MaterialTheme.typography.labelMedium)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = aptId.isBlank(), onClick = { aptId = "" }, label = { Text("Không chọn") })
                            apartments.take(10).forEach { apt ->
                                FilterChip(selected = aptId == apt.id, onClick = { aptId = apt.id }, label = { Text(apt.apartmentCode) })
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Đang hoạt động")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = fullName.isNotBlank() && position.isNotBlank(), onClick = {
                    val p = JSONObject().put("full_name", fullName.trim()).put("position", position.trim()).put("active", active)
                    p.put("phone", phone.trim().ifBlank { JSONObject.NULL })
                    p.put("email", email.trim().ifBlank { JSONObject.NULL })
                    p.put("apartment_id", aptId.ifBlank { JSONObject.NULL })
                    p.put("notes", notes.trim().ifBlank { JSONObject.NULL })
                    onSave(editing, p)
                    showCreate = false; editing = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}
