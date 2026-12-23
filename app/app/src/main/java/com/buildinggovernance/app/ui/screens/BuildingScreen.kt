package com.buildinggovernance.app.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtDivider
import com.buildinggovernance.app.ui.designsystem.components.BqtFilterChip
import com.buildinggovernance.app.ui.designsystem.components.BqtKeyValueRow
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSegmentedControl
import com.buildinggovernance.app.ui.designsystem.components.BqtStatusPill
import com.buildinggovernance.app.ui.designsystem.components.BqtSubtleBox
import com.buildinggovernance.app.ui.designsystem.components.BqtTextField
import com.buildinggovernance.app.ui.designsystem.components.BqtTone
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val apartmentNaturalOrder: Comparator<Apartment> = compareBy(
    { it.apartmentCode.substringBefore("-").dropLast(2).toIntOrNull() ?: 999 },
    { it.apartmentNumber },
    { it.apartmentCode },
)

private data class ApartmentFilterCriteria(
    val status: String? = null,
    val apartmentType: String? = null,
) {
    val activeCount: Int
        get() = listOfNotNull(status, apartmentType).size
}

private const val SEARCH_HISTORY_PREFS = "building_search_history"

private fun readSearchHistory(context: Context, wsId: String): List<String> =
    readScopedSearchHistory(context, SEARCH_HISTORY_PREFS, if (wsId.isBlank()) "" else "history_$wsId")

private fun saveSearchHistoryTerm(context: Context, wsId: String, term: String): List<String> =
    saveScopedSearchHistoryTerm(context, SEARCH_HISTORY_PREFS, if (wsId.isBlank()) "" else "history_$wsId", term)

private fun removeSearchHistoryTerm(context: Context, wsId: String, term: String): List<String> =
    removeScopedSearchHistoryTerm(context, SEARCH_HISTORY_PREFS, if (wsId.isBlank()) "" else "history_$wsId", term)

private fun clearSearchHistory(context: Context, wsId: String): List<String> =
    clearScopedSearchHistory(context, SEARCH_HISTORY_PREFS, if (wsId.isBlank()) "" else "history_$wsId")

@Composable
fun BuildingScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("building", "create")
    val canUpdate = viewModel.can("building", "update")
    val canExport = viewModel.can("building", "export")

    var towers by remember(wsId) { mutableStateOf<List<Tower>>(emptyList()) }
    var floors by remember(wsId) { mutableStateOf<List<FloorItem>>(emptyList()) }
    var stacks by remember(wsId) { mutableStateOf<List<ApartmentStack>>(emptyList()) }
    var apartments by remember(wsId) { mutableStateOf<List<Apartment>>(emptyList()) }

    var searchQuery by remember(wsId) { mutableStateOf("") }
    var isSearchMode by remember(wsId) { mutableStateOf(false) }
    var searchHistory by remember(wsId) { mutableStateOf(readSearchHistory(context, wsId)) }
    var filterCriteria by remember(wsId) { mutableStateOf(ApartmentFilterCriteria()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var detailApartment by remember { mutableStateOf<Apartment?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var loadingFloors by remember(wsId) { mutableStateOf(false) }
    var loadedFloorsTowerId by remember(wsId) { mutableStateOf("") }
    var error by remember(wsId) { mutableStateOf<String?>(null) }
    var info by remember(wsId) { mutableStateOf<String?>(null) }

    BackHandler(enabled = isSearchMode) {
        searchQuery = ""
        isSearchMode = false
        focusManager.clearFocus()
    }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    val activeTower = remember(towers, uiState.selectedBuildingTowerId) {
        towers.firstOrNull { it.id == uiState.selectedBuildingTowerId } ?: towers.firstOrNull()
    }
    val selectedTowerId = activeTower?.id.orEmpty()

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { token, api -> api.exportCsv(token, wsId, "apartments") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất danh sách căn hộ CSV thành công."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất tệp CSV."
                }
            }
        }
    }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val presetTowerId = uiState.selectedBuildingTowerId
                val towersDef = async { viewModel.runAuthed { t, a -> a.towers(t, wsId) } }
                val stacksDef = async { viewModel.runAuthed { t, a -> a.stacks(t, wsId) } }
                val aptsDef = async { viewModel.runAuthed { t, a -> a.apartments(t, wsId) } }
                val preFloorsDef = if (presetTowerId.isNotBlank()) {
                    async { viewModel.runAuthed { t, a -> a.floors(t, wsId, presetTowerId) }.sortedBy { it.floorNumber } }
                } else {
                    null
                }

                val loadedTowers = towersDef.await()
                val loadedStacks = stacksDef.await()
                val loadedApts = aptsDef.await()

                val chosenId = presetTowerId.takeIf { id -> loadedTowers.any { it.id == id } }
                    ?: loadedTowers.firstOrNull()?.id.orEmpty()
                if (chosenId != uiState.selectedBuildingTowerId) {
                    viewModel.selectBuildingTower(chosenId)
                }

                val initialFloors = when {
                    chosenId.isBlank() -> emptyList()
                    chosenId == presetTowerId && preFloorsDef != null -> preFloorsDef.await()
                    else -> viewModel.runAuthed { t, a -> a.floors(t, wsId, chosenId) }.sortedBy { it.floorNumber }
                }

                towers = loadedTowers
                stacks = loadedStacks
                apartments = loadedApts
                floors = initialFloors
                loadedFloorsTowerId = chosenId
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu tòa nhà."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(wsId, selectedTowerId) {
        if (wsId.isBlank() || selectedTowerId.isBlank() || selectedTowerId == loadedFloorsTowerId) {
            return@LaunchedEffect
        }
        loadingFloors = true
        try {
            floors = viewModel.runAuthed { t, a -> a.floors(t, wsId, selectedTowerId) }
                .sortedBy { it.floorNumber }
            loadedFloorsTowerId = selectedTowerId
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách tầng."
        } finally {
            loadingFloors = false
        }
    }

    val towerApts = remember(apartments, selectedTowerId) {
        if (selectedTowerId.isBlank()) apartments else apartments.filter { it.towerId == selectedTowerId }
    }
    val availableTypes = remember(apartments, stacks) {
        (apartments.map { it.effectiveApartmentType } + stacks.map { it.apartmentType })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val aptsByFloor = remember(towerApts) {
        towerApts.groupBy { it.floorId }
    }
    val hasActiveFilter = filterCriteria.activeCount > 0

    val matchedTowerApts = remember(towerApts, filterCriteria) {
        towerApts.filter { apt -> matchesApartmentFilter(apt, "", filterCriteria) }
            .sortedWith(apartmentNaturalOrder)
    }
    val matchedByFloor = remember(matchedTowerApts) {
        matchedTowerApts.groupBy { it.floorId }
    }

    val searchMatchedApts = remember(apartments, searchQuery, filterCriteria) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            apartments.filter { apt -> matchesApartmentFilter(apt, searchQuery, filterCriteria) }
                .sortedWith(apartmentNaturalOrder)
        }
    }

    val displayFloors = remember(floors, matchedByFloor, hasActiveFilter) {
        floors.filter { fl ->
            !hasActiveFilter || matchedByFloor.containsKey(fl.id)
        }.sortedBy { it.floorNumber }
    }

    val towerHandedOver = remember(towerApts) { towerApts.count(::isApartmentHandedOver) }

    val colors = BqtTheme.colors
    Column(Modifier.fillMaxSize()) {
        // AppBar trên cùng gồm Title + Export CSV + Thêm căn hộ
        Surface(color = colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Quản lý thông tin tòa nhà",
                        style = BqtTheme.typography.headingSection,
                        color = colors.text.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (canExport) {
                        IconButton(
                            onClick = {
                                val suffix = activeTower?.code ?: "toa-nha"
                                exportPicker.launch("can-ho-$suffix.csv")
                            },
                            modifier = Modifier.bqtMinTouchTarget(),
                        ) {
                            Icon(AppIcons.Export, contentDescription = "Xuất CSV", tint = colors.brand.primary)
                        }
                    }
                    if (canCreate && towers.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                viewModel.openOverlay(
                                    OverlayDestination.ApartmentForm(
                                        apartmentId = null,
                                        towerId = selectedTowerId.ifBlank { towers.first().id },
                                    ),
                                )
                            },
                            modifier = Modifier.bqtMinTouchTarget(),
                        ) {
                            Icon(BqtIcons.PlusCircle.line, contentDescription = "Thêm căn hộ", tint = colors.brand.primary)
                        }
                    }
                }

                // Ô tìm kiếm & nút lọc đặt phía trên segmented tab (Tòa B1 / Tòa B2)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BqtTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "",
                        placeholder = "Tìm mã căn hộ, tên liên hệ...",
                        leadingIcon = {
                            Icon(BqtIcons.Search.line, contentDescription = null, tint = colors.text.tertiary)
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val q = searchQuery.trim()
                                if (q.isNotBlank()) {
                                    searchHistory = saveSearchHistoryTerm(context, wsId, q)
                                }
                                keyboardController?.hide()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    isSearchMode = true
                                }
                            },
                    )
                    Surface(
                        shape = BqtTheme.radius.mdShape,
                        color = if (filterCriteria.activeCount > 0) colors.brand.primarySubtle else colors.surface.surfaceSubtle,
                        border = BorderStroke(
                            BqtTheme.strokes.card,
                            if (filterCriteria.activeCount > 0) colors.brand.primary else colors.border.strong,
                        ),
                    ) {
                        FilterIconButtonWithBadge(
                            activeCount = filterCriteria.activeCount,
                            contentDescription = "Lọc căn hộ",
                            modifier = Modifier.size(BqtTheme.sizes.inputHeight),
                            onClick = { showFilterSheet = true },
                        )
                    }
                    if (isSearchMode) {
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                isSearchMode = false
                                focusManager.clearFocus()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Đóng", style = BqtTheme.typography.labelBtn, color = colors.brand.primary)
                        }
                    }
                }
            }
        }

        if (isSearchMode) {
            HorizontalDivider(color = BrandSurfaceVariant)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (searchQuery.isBlank()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử tìm kiếm",
                                style = MaterialTheme.typography.titleMedium,
                                color = BrandPrimary,
                            )
                            if (searchHistory.isNotEmpty()) {
                                TextButton(
                                    onClick = { searchHistory = clearSearchHistory(context, wsId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xóa tất cả")
                                }
                            }
                        }
                    }

                    if (searchHistory.isEmpty()) {
                        item {
                            Text(
                                "Chưa có lịch sử tìm kiếm. Nhập mã căn hộ hoặc tên liên hệ để tra cứu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                            )
                        }
                    } else {
                        items(searchHistory, key = { "hist_$it" }) { term ->
                            Surface(
                                color = colors.surface.surface,
                                shape = BqtTheme.radius.mdShape,
                                border = BorderStroke(BqtTheme.strokes.card, colors.border.default),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(BqtTheme.radius.mdShape)
                                    .clickable {
                                        searchQuery = term
                                        searchHistory = saveSearchHistoryTerm(context, wsId, term)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        AppIcons.History,
                                        contentDescription = null,
                                        tint = colors.text.tertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        term,
                                        style = BqtTheme.typography.bodyMd,
                                        color = colors.text.primary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(
                                        onClick = { searchHistory = removeSearchHistoryTerm(context, wsId, term) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            BqtIcons.Close.line,
                                            contentDescription = "Xóa lịch sử $term",
                                            tint = colors.text.tertiary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            "Kết quả tìm kiếm (${searchMatchedApts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrandPrimary,
                        )
                    }
                    if (searchMatchedApts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                "Không tìm thấy căn hộ phù hợp",
                                "Thử nhập mã căn hộ (vd: 301-B1) hoặc tên liên hệ cư dân.",
                            )
                        }
                    } else {
                        items(searchMatchedApts, key = { "search_${it.id}" }) { apt ->
                            ApartmentItemCard(
                                apt = apt,
                                canUpdate = canUpdate,
                                onClick = {
                                    searchHistory = saveSearchHistoryTerm(context, wsId, searchQuery)
                                    detailApartment = apt
                                },
                                onUpdate = {
                                    searchHistory = saveSearchHistoryTerm(context, wsId, searchQuery)
                                    viewModel.openOverlay(
                                        OverlayDestination.ApartmentForm(
                                            apartmentId = apt.id,
                                            towerId = apt.towerId,
                                            floorId = apt.floorId,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        } else {
            // Segmented control / Tab theo từng tòa (Tòa B1, Tòa B2...)
            if (towers.isNotEmpty()) {
                val selectedIndex = towers.indexOfFirst { it.id == selectedTowerId }.coerceAtLeast(0)
                if (towers.size <= 4) {
                    Surface(color = colors.surface.surface) {
                        Column {
                            BqtSegmentedControl(
                                options = towers.map { it.displayTitle },
                                selectedIndex = selectedIndex,
                                onSelect = { idx -> viewModel.selectBuildingTower(towers[idx].id) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                            BqtDivider()
                        }
                    }
                } else {
                    SecondaryTabRow(
                        selectedTabIndex = selectedIndex,
                        containerColor = colors.surface.surface,
                    ) {
                        towers.forEachIndexed { idx, tower ->
                            Tab(
                                selected = idx == selectedIndex,
                                onClick = { viewModel.selectBuildingTower(tower.id) },
                                text = {
                                    Text(
                                        text = tower.displayTitle,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (loading || loadingFloors) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.brand.primary,
                    trackColor = colors.chart.track,
                )
            }
            InfoBanner(info) { info = null }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    ErrorBanner(error) { error = null }
                }

                if (hasActiveFilter) {
                    item {
                        Surface(
                            color = colors.brand.primarySubtle,
                            shape = BqtTheme.radius.mdShape,
                            border = BorderStroke(BqtTheme.strokes.card, colors.brand.primary.copy(alpha = 0.2f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Đang áp dụng ${filterCriteria.activeCount} tiêu chí lọc",
                                    style = BqtTheme.typography.bodySm,
                                    color = colors.brand.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                                TextButton(
                                    onClick = { filterCriteria = ApartmentFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc", style = BqtTheme.typography.labelBtn, color = colors.brand.primary)
                                }
                            }
                        }
                    }
                }

                if (activeTower != null) {
                    val towerStacksCount = stacks.count { it.towerId == activeTower.id }
                    val towerAptFloors = activeTower.apartmentFloors ?: floors.size
                    val towerPerFloor = activeTower.apartmentsPerFloor ?: towerStacksCount
                    val computedTotalApts = if (towerAptFloors > 0 && towerPerFloor > 0) {
                        towerAptFloors * towerPerFloor
                    } else {
                        towerApts.size
                    }
                    item {
                        TowerSummaryCard(
                            tower = activeTower,
                            handedOverCount = towerHandedOver,
                            totalApartmentsCount = computedTotalApts,
                            residentialFloorsCount = towerAptFloors,
                            apartmentsPerFloorCount = towerPerFloor,
                            onViewDetail = {
                                viewModel.openOverlay(OverlayDestination.TowerDetail(activeTower.id))
                            },
                        )
                    }
                }

                if (hasActiveFilter) {
                    item {
                        Text(
                            "Kết quả lọc (${matchedTowerApts.size} căn hộ · ${displayFloors.size} tầng ở)",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrandMutedText,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                } else if (floors.isNotEmpty()) {
                    item {
                        Text(
                            "Danh sách tầng ở (${displayFloors.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrandMutedText,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }

                if (displayFloors.isEmpty() && !loading && !loadingFloors) {
                    item {
                        EmptyStateCard(
                            "Không tìm thấy tầng hoặc căn hộ phù hợp",
                            "Thử điều chỉnh lại tiêu chí lọc căn hộ.",
                        )
                    }
                } else {
                    items(displayFloors, key = { it.id }) { floor ->
                        val floorApts = aptsByFloor[floor.id].orEmpty()
                        val matchedInFloor = matchedByFloor[floor.id].orEmpty()
                        val totalInFloor = floorApts.size
                        val handedOverInFloor = floorApts.count(::isApartmentHandedOver)

                        val (pillBg, pillFg) = when {
                            totalInFloor == 0 -> colors.surface.segmented to colors.text.secondary
                            handedOverInFloor == totalInFloor -> colors.status.success.subtle to colors.status.success.onSubtle
                            handedOverInFloor > 0 -> colors.brand.primarySubtle to colors.brand.primary
                            else -> colors.status.warning.subtle to colors.status.warning.onSubtle
                        }

                        BqtCard(
                            onClick = {
                                if (activeTower != null) {
                                    viewModel.openOverlay(
                                        OverlayDestination.FloorApartments(
                                            towerId = activeTower.id,
                                            towerCode = activeTower.code,
                                            floorId = floor.id,
                                            floorNumber = floor.floorNumber,
                                        ),
                                    )
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(BqtTheme.radius.mdShape)
                                        .background(colors.brand.primarySubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "T${floor.floorNumber}",
                                        style = BqtTheme.typography.titleGroup.tabular(),
                                        color = colors.brand.primary,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = floor.floorLabel.ifBlank { "Tầng ${floor.floorNumber}" },
                                        style = BqtTheme.typography.titleGroup,
                                        color = colors.text.primary,
                                    )
                                    StatusPill(
                                        text = "$handedOverInFloor/$totalInFloor đã bàn giao",
                                        bg = pillBg,
                                        fg = pillFg,
                                    )
                                    if (hasActiveFilter) {
                                        Text(
                                            "Khớp ${matchedInFloor.size}/$totalInFloor căn hộ",
                                            style = BqtTheme.typography.bodySm.tabular(),
                                            color = colors.brand.primary,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    BqtIcons.ChevronRight.line,
                                    contentDescription = "Mở tầng ${floor.floorNumber}",
                                    tint = colors.text.tertiary,
                                )
                            }
                        }
                    }
                }

                if (hasActiveFilter && matchedTowerApts.isNotEmpty()) {
                    item {
                        Text(
                            "Căn hộ phù hợp (${matchedTowerApts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrandPrimary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(matchedTowerApts, key = { "match_${it.id}" }) { apt ->
                        ApartmentItemCard(
                            apt = apt,
                            canUpdate = canUpdate,
                            onClick = { detailApartment = apt },
                            onUpdate = {
                                viewModel.openOverlay(
                                    OverlayDestination.ApartmentForm(
                                        apartmentId = apt.id,
                                        towerId = apt.towerId,
                                        floorId = apt.floorId,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    detailApartment?.let { selectedApt ->
        val aptTowerCode = towers.firstOrNull { it.id == selectedApt.towerId }?.code.orEmpty()
        val aptFloorNum = floors.firstOrNull { it.id == selectedApt.floorId }?.floorNumber
            ?: selectedApt.apartmentCode.substringBefore("-").dropLast(2).toIntOrNull()
        ApartmentDetailBottomSheet(
            apt = selectedApt,
            towerCode = aptTowerCode,
            floorNumber = aptFloorNum,
            canUpdate = canUpdate,
            onUpdate = {
                detailApartment = null
                viewModel.openOverlay(
                    OverlayDestination.ApartmentForm(
                        apartmentId = selectedApt.id,
                        towerId = selectedApt.towerId,
                        floorId = selectedApt.floorId,
                    ),
                )
            },
            onDismiss = { detailApartment = null },
        )
    }

    if (showFilterSheet) {
        ApartmentFilterBottomSheet(
            current = filterCriteria,
            availableTypes = availableTypes,
            onApply = {
                filterCriteria = it
                showFilterSheet = false
            },
            onReset = {
                filterCriteria = ApartmentFilterCriteria()
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

@Composable
private fun TowerSummaryCard(
    tower: Tower,
    handedOverCount: Int,
    totalApartmentsCount: Int,
    residentialFloorsCount: Int,
    apartmentsPerFloorCount: Int,
    onViewDetail: () -> Unit,
) {
    val colors = BqtTheme.colors
    val totalService = tower.serviceAreaSqm ?: 0.0
    val rentedService = tower.rentedServiceAreaSqm ?: 0.0
    val commTone = when (tower.communityRoomStatus) {
        "rented" -> BqtTone.Warning
        "scheduled" -> BqtTone.Brand
        else -> BqtTone.Success
    }

    BqtCard(onClick = onViewDetail) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tower.displayTitle, style = BqtTheme.typography.titleCard, color = colors.text.primary)
                Text(
                    "Đã bàn giao: $handedOverCount/$totalApartmentsCount căn hộ",
                    style = BqtTheme.typography.bodyMd.tabular(),
                    fontWeight = FontWeight.Medium,
                    color = colors.brand.primary,
                )
                Text(
                    "$residentialFloorsCount tầng ở × $apartmentsPerFloorCount trục/tầng · ${tower.basementFloors} hầm",
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = colors.text.secondary,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.brand.primarySubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    BqtIcons.ChevronRight.line,
                    contentDescription = "Xem chi tiết ${tower.displayTitle}",
                    tint = colors.brand.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        BqtDivider()

        BqtKeyValueRow(
            label = "Diện tích dịch vụ cho thuê",
            value = "${formatSqm(rentedService)} / ${formatSqm(totalService)} m²",
        )

        BqtDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Phòng cộng đồng",
                    style = BqtTheme.typography.bodyMd,
                    fontWeight = FontWeight.Medium,
                    color = colors.text.primary,
                )
                BqtStatusPill(communityRoomStatusLabel(tower.communityRoomStatus), commTone)
            }
            val commAreaText = tower.communityAreaSqm?.let { "${formatSqm(it)} m²" } ?: "Chưa nhập"
            Text(
                commAreaText,
                style = BqtTheme.typography.bodyMd.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = colors.text.primary,
            )
        }
    }
}

@Composable
private fun DetailKeyValueRow(label: String, value: String) {
    BqtKeyValueRow(label = label, value = value)
}

@Composable
fun TowerDetailScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    towerId: String,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val canUpdate = viewModel.can("building", "update")

    var loading by remember(wsId, towerId) { mutableStateOf(true) }
    var error by remember(wsId, towerId) { mutableStateOf<String?>(null) }
    var info by remember(wsId, towerId) { mutableStateOf<String?>(null) }

    var tower by remember(wsId, towerId) { mutableStateOf<Tower?>(null) }
    var buildingApartments by remember(wsId, towerId) { mutableStateOf<List<Apartment>>(emptyList()) }

    var showGeneralEditSheet by remember { mutableStateOf(false) }
    var showCommunityEditSheet by remember { mutableStateOf(false) }

    LaunchedEffect(wsId, towerId) {
        if (wsId.isBlank() || towerId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val towersDef = async { viewModel.runAuthed { t, a -> a.towers(t, wsId) } }
                val aptsDef = async { viewModel.runAuthed { t, a -> a.apartments(t, wsId) } }
                val foundTower = towersDef.await().firstOrNull { it.id == towerId }
                val loadedApts = aptsDef.await().sortedWith(
                    compareByDescending<Apartment> { it.towerId == towerId }
                        .thenByDescending { it.contactName.isNotBlank() }
                        .thenBy { it.apartmentCode },
                )
                tower = foundTower
                buildingApartments = loadedApts
                if (foundTower == null) {
                    error = "Không tìm thấy thông tin tòa nhà."
                }
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải thông tin tòa nhà."
        } finally {
            loading = false
        }
    }

    val towerApts = remember(buildingApartments, towerId) {
        buildingApartments.filter { it.towerId == towerId }
    }
    val handedOverCount = remember(towerApts) { towerApts.count(::isApartmentHandedOver) }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Chi tiết ${tower?.displayTitle ?: ""}".trim(), onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            val curTower = tower
            if (curTower != null) {
                val totalService = curTower.serviceAreaSqm ?: 0.0
                val rentedService = curTower.rentedServiceAreaSqm ?: 0.0
                val availableService = (totalService - rentedService).coerceAtLeast(0.0)
                val colors = BqtTheme.colors
                val commTone = when (curTower.communityRoomStatus) {
                    "rented" -> BqtTone.Warning
                    "scheduled" -> BqtTone.Brand
                    else -> BqtTone.Success
                }

                // Căn hộ đã bàn giao
                Surface(
                    color = colors.brand.primarySubtle,
                    shape = BqtTheme.radius.lgShape,
                    border = BorderStroke(BqtTheme.strokes.card, colors.brand.primary.copy(alpha = 0.2f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Căn hộ đã bàn giao",
                            style = BqtTheme.typography.titleGroup,
                            color = colors.brand.primary,
                        )
                        Text(
                            "$handedOverCount/${towerApts.size} căn",
                            style = BqtTheme.typography.headingSection.tabular(),
                            color = colors.brand.primary,
                        )
                    }
                }

                // Section 1: Thông tin chung
                BqtCard {
                    Text(
                        "Thông tin chung",
                        style = BqtTheme.typography.titleCard,
                        color = colors.brand.primary,
                    )
                    curTower.serviceFloors?.let { DetailKeyValueRow("Số tầng dịch vụ", "$it tầng") }
                    DetailKeyValueRow(
                        "Số tầng ở",
                        "${curTower.apartmentFloors ?: curTower.totalFloors} tầng",
                    )
                    curTower.apartmentsPerFloor?.let {
                        DetailKeyValueRow("Số căn hộ mỗi tầng (số trục)", "$it căn/tầng")
                    }
                    DetailKeyValueRow("Tổng số căn hộ", "${curTower.computedApartmentCount ?: towerApts.size} căn hộ")
                    DetailKeyValueRow("Số tầng hầm", "${curTower.basementFloors} tầng")
                    DetailKeyValueRow(
                        "Diện tích sàn ở",
                        curTower.residentialAreaSqm?.let { "${formatSqm(it)} m²" } ?: "Chưa cập nhật",
                    )
                    DetailKeyValueRow("Diện tích dịch vụ", "${formatSqm(totalService)} m²")
                    DetailKeyValueRow("Diện tích đã cho thuê", "${formatSqm(rentedService)} m²")
                    DetailKeyValueRow("Diện tích còn trống", "${formatSqm(availableService)} m²")

                    if (canUpdate) {
                        Spacer(Modifier.height(2.dp))
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            leadingIcon = BqtIcons.Edit.line,
                            onClick = { showGeneralEditSheet = true },
                        )
                    }
                }

                // Section 2: Phòng cộng đồng
                BqtCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Phòng cộng đồng",
                            style = BqtTheme.typography.titleCard,
                            color = colors.brand.primary,
                        )
                        BqtStatusPill(communityRoomStatusLabel(curTower.communityRoomStatus), commTone)
                    }

                    val areaDisplay = curTower.communityAreaSqm?.let { "${formatSqm(it)} m²" } ?: "Chưa cập nhật"
                    DetailKeyValueRow("Diện tích phòng cộng đồng", areaDisplay)

                    when (curTower.communityRoomStatus) {
                        "rented" -> {
                            BqtDivider()
                            DetailKeyValueRow("Người thuê", curTower.communityTenantName.ifBlank { "-" })
                            DetailKeyValueRow("Số điện thoại", curTower.communityTenantPhone.ifBlank { "-" })
                            DetailKeyValueRow(
                                "Thời gian thuê",
                                "Từ ${formatMonthYear(curTower.communityRentFromMonth).ifBlank { "?" }} đến ${formatMonthYear(curTower.communityRentToMonth).ifBlank { "?" }}",
                            )
                            DetailKeyValueRow(
                                "Giá thuê",
                                curTower.communityRentPrice?.let { "${formatVnd(it)} / tháng" } ?: "-",
                            )
                        }
                        "scheduled" -> {
                            BqtDivider()
                            DetailKeyValueRow("Tên sự kiện", curTower.communityEventName.ifBlank { "-" })
                            DetailKeyValueRow("Người đặt", curTower.communityBookerName.ifBlank { "-" })
                            DetailKeyValueRow("Căn hộ", curTower.communityBookerApartmentCode.ifBlank { "-" })
                            DetailKeyValueRow("Ngày diễn ra sự kiện", formatDate(curTower.communityEventDate, fallback = "-"))
                            DetailKeyValueRow("Ngày đặt", formatDate(curTower.communityBookedDate, fallback = "-"))
                        }
                        else -> {
                            Text(
                                "Phòng cộng đồng hiện đang trống, sẵn sàng phục vụ cư dân hoặc cho thuê/đặt lịch.",
                                style = BqtTheme.typography.bodySm,
                                color = colors.text.secondary,
                            )
                        }
                    }

                    if (canUpdate) {
                        Spacer(Modifier.height(2.dp))
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            leadingIcon = BqtIcons.Edit.line,
                            onClick = { showCommunityEditSheet = true },
                        )
                    }
                }
            }
        }
    }

    val activeTower = tower
    if (showGeneralEditSheet && activeTower != null) {
        TowerGeneralEditBottomSheet(
            tower = activeTower,
            wsId = wsId,
            viewModel = viewModel,
            onSaved = { updated ->
                tower = updated
                showGeneralEditSheet = false
                info = "Đã cập nhật thông tin chung Tòa ${updated.code}."
            },
            onDismiss = { showGeneralEditSheet = false },
        )
    }

    if (showCommunityEditSheet && activeTower != null) {
        TowerCommunityEditBottomSheet(
            tower = activeTower,
            buildingApartments = buildingApartments,
            wsId = wsId,
            viewModel = viewModel,
            onSaved = { updated ->
                tower = updated
                showCommunityEditSheet = false
                info = "Đã cập nhật phòng cộng đồng Tòa ${updated.code}."
            },
            onDismiss = { showCommunityEditSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TowerGeneralEditBottomSheet(
    tower: Tower,
    wsId: String,
    viewModel: AppViewModel,
    onSaved: (Tower) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var code by remember(tower.id) { mutableStateOf(tower.code) }
    var serviceFloors by remember(tower.id) { mutableStateOf(tower.serviceFloors?.toString() ?: "") }
    var apartmentFloors by remember(tower.id) { mutableStateOf(tower.apartmentFloors?.toString() ?: "") }
    var basementFloors by remember(tower.id) { mutableStateOf(tower.basementFloors.toString()) }
    var apartmentsPerFloor by remember(tower.id) { mutableStateOf(tower.apartmentsPerFloor?.toString() ?: "") }
    var residentialArea by remember(tower.id) { mutableStateOf(tower.residentialAreaSqm?.toString() ?: "") }
    var serviceArea by remember(tower.id) { mutableStateOf(tower.serviceAreaSqm?.toString() ?: "") }
    var rentedServiceArea by remember(tower.id) { mutableStateOf((tower.rentedServiceAreaSqm ?: 0.0).toString()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val codeValid = code.trim().isNotBlank()
    val aptFloorsNum = apartmentFloors.toIntOrNull()
    val srvNum = serviceArea.toDoubleOrNull()
    val rentedSrvNum = rentedServiceArea.toDoubleOrNull()
    val serviceValid = rentedSrvNum != null && rentedSrvNum >= 0 && (srvNum == null || rentedSrvNum <= srvNum)
    val canSave = !saving && codeValid && (aptFloorsNum != null && aptFloorsNum > 0) && serviceValid

    val colors = BqtTheme.colors
    BqtModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật thông tin chung",
                    style = BqtTheme.typography.headingSection,
                    color = colors.text.primary,
                )
                IconButton(onClick = { if (!saving) onDismiss() }, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(BqtIcons.Close.line, contentDescription = "Đóng", tint = colors.text.primary)
                }
            }

            ErrorBanner(error) { error = null }

            BqtTextField(
                value = code,
                onValueChange = { code = it },
                label = "Tên tòa *",
                placeholder = "Ví dụ: B1",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BqtTextField(
                    value = serviceFloors,
                    onValueChange = { serviceFloors = it.filter(Char::isDigit) },
                    label = "Số tầng dịch vụ",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
                BqtTextField(
                    value = apartmentFloors,
                    onValueChange = { apartmentFloors = it.filter(Char::isDigit) },
                    label = "Số tầng căn hộ *",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BqtTextField(
                    value = basementFloors,
                    onValueChange = { basementFloors = it.filter(Char::isDigit) },
                    label = "Số tầng hầm",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
                BqtTextField(
                    value = apartmentsPerFloor,
                    onValueChange = { apartmentsPerFloor = it.filter(Char::isDigit) },
                    label = "Số căn mỗi tầng",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
            }
            BqtTextField(
                value = residentialArea,
                onValueChange = { residentialArea = it },
                label = "Diện tích sàn ở (m²)",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                tabularText = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BqtTextField(
                    value = serviceArea,
                    onValueChange = { serviceArea = it },
                    label = "Tổng DT dịch vụ (m²)",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
                BqtTextField(
                    value = rentedServiceArea,
                    onValueChange = { rentedServiceArea = it },
                    label = "DT đã cho thuê (m²)",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    tabularText = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!serviceValid) {
                Text(
                    "Diện tích dịch vụ đã cho thuê không hợp lệ hoặc vượt quá tổng diện tích.",
                    style = BqtTheme.typography.bodySm,
                    color = colors.status.danger.onSubtle,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    onClick = onDismiss,
                    enabled = !saving,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (saving) "Đang lưu..." else "Lưu thay đổi",
                    enabled = canSave,
                    loading = saving,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val srvFloors = (serviceFloors.toIntOrNull() ?: 0).coerceIn(0, 99)
                        val aptFloors = (apartmentFloors.toIntOrNull() ?: 0).coerceIn(0, 99)
                        val payload = JSONObject()
                            .put("code", code.trim())
                            .put("service_floors", srvFloors)
                            .put("apartment_floors", aptFloors)
                            .put("basement_floors", (basementFloors.toIntOrNull() ?: 0).coerceIn(0, 20))
                            .put("apartments_per_floor", apartmentsPerFloor.toIntOrNull()?.coerceIn(0, 99) ?: JSONObject.NULL)
                            .put("total_floors", (srvFloors + aptFloors).coerceIn(1, 99))
                            .put("residential_area_sqm", residentialArea.toDoubleOrNull() ?: JSONObject.NULL)
                            .put("service_area_sqm", serviceArea.toDoubleOrNull() ?: JSONObject.NULL)
                            .put("rented_service_area_sqm", rentedServiceArea.toDoubleOrNull() ?: 0.0)
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val updated = viewModel.runAuthed { t, a ->
                                    a.updateTower(t, wsId, tower.id, tower.updatedAt, payload)
                                }
                                onSaved(updated)
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể cập nhật thông tin chung."
                            } finally {
                                saving = false
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TowerCommunityEditBottomSheet(
    tower: Tower,
    buildingApartments: List<Apartment>,
    wsId: String,
    viewModel: AppViewModel,
    onSaved: (Tower) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { LocalDate.now().toString() }
    val currentMonth = remember { today.take(7) }

    var communityArea by remember(tower.id) { mutableStateOf(tower.communityAreaSqm?.toString() ?: "") }
    var roomStatus by remember(tower.id) { mutableStateOf(tower.communityRoomStatus.ifBlank { "free" }) }
    var tenantName by remember(tower.id) { mutableStateOf(tower.communityTenantName) }
    var tenantPhone by remember(tower.id) { mutableStateOf(tower.communityTenantPhone) }
    var rentFromMonth by remember(tower.id) { mutableStateOf(formatMonthYear(tower.communityRentFromMonth.ifBlank { currentMonth })) }
    var rentToMonth by remember(tower.id) { mutableStateOf(formatMonthYear(tower.communityRentToMonth)) }
    var rentPrice by remember(tower.id) { mutableStateOf(tower.communityRentPrice?.toString() ?: "") }

    var eventName by remember(tower.id) { mutableStateOf(tower.communityEventName) }
    var aptSearch by remember { mutableStateOf("") }
    var bookerAptId by remember(tower.id) { mutableStateOf(tower.communityBookerApartmentId) }
    var bookerAptCode by remember(tower.id) { mutableStateOf(tower.communityBookerApartmentCode) }
    var bookerName by remember(tower.id) { mutableStateOf(tower.communityBookerName) }
    var eventDate by remember(tower.id) { mutableStateOf(formatDate(tower.communityEventDate.ifBlank { today })) }
    var bookedDate by remember(tower.id) { mutableStateOf(formatDate(tower.communityBookedDate.ifBlank { today })) }

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val matchingApartments = remember(buildingApartments, aptSearch) {
        val q = aptSearch.trim()
        buildingApartments.filter { apt ->
            q.isBlank() ||
                apt.apartmentCode.contains(q, ignoreCase = true) ||
                apt.contactName.contains(q, ignoreCase = true) ||
                apt.tenantName.contains(q, ignoreCase = true)
        }.take(8)
    }

    val canSave = !saving && when (roomStatus) {
        "rented" -> tenantName.isNotBlank() && tenantPhone.isNotBlank() &&
            rentFromMonth.isNotBlank() && rentToMonth.isNotBlank() &&
            (rentPrice.toLongOrNull() ?: 0L) > 0L
        "scheduled" -> eventName.isNotBlank() && bookerAptCode.isNotBlank() &&
            bookerName.isNotBlank() && eventDate.isNotBlank() && bookedDate.isNotBlank()
        else -> true
    }

    val colors = BqtTheme.colors
    BqtModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật phòng cộng đồng",
                    style = BqtTheme.typography.headingSection,
                    color = colors.text.primary,
                )
                IconButton(onClick = { if (!saving) onDismiss() }, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(BqtIcons.Close.line, contentDescription = "Đóng", tint = colors.text.primary)
                }
            }

            ErrorBanner(error) { error = null }

            BqtTextField(
                value = communityArea,
                onValueChange = { communityArea = it },
                label = "Diện tích phòng cộng đồng (m²)",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                tabularText = true,
            )

            Text("Trạng thái phòng cộng đồng:", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("free", "rented", "scheduled").forEach { st ->
                    BqtFilterChip(
                        label = communityRoomStatusLabel(st),
                        selected = roomStatus == st,
                        onClick = { roomStatus = st },
                    )
                }
            }

            if (roomStatus == "rented") {
                BqtTextField(
                    value = tenantName,
                    onValueChange = { tenantName = it },
                    label = "Tên người thuê *",
                    placeholder = "Nhập họ tên",
                )
                BqtTextField(
                    value = tenantPhone,
                    onValueChange = { tenantPhone = it },
                    label = "Số điện thoại người thuê *",
                    placeholder = "09...",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    tabularText = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BqtTextField(
                        value = rentFromMonth,
                        onValueChange = { rentFromMonth = it; error = null },
                        label = "Từ tháng *",
                        placeholder = "mm/yyyy",
                        tabularText = true,
                        modifier = Modifier.weight(1f),
                    )
                    BqtTextField(
                        value = rentToMonth,
                        onValueChange = { rentToMonth = it; error = null },
                        label = "Đến tháng *",
                        placeholder = "mm/yyyy",
                        tabularText = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                BqtTextField(
                    value = rentPrice,
                    onValueChange = { rentPrice = it.filter(Char::isDigit) },
                    label = "Giá thuê / tháng (${systemCurrencyUnit()}) *",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
                )
            }

            if (roomStatus == "scheduled") {
                BqtTextField(
                    value = eventName,
                    onValueChange = { eventName = it },
                    label = "Tên sự kiện *",
                    placeholder = "Nhập tên sự kiện",
                )
                Text("Chọn căn hộ người đặt (từ dữ liệu tòa nhà):", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
                BqtTextField(
                    value = aptSearch,
                    onValueChange = { aptSearch = it },
                    label = "",
                    placeholder = "Tìm mã căn / tên cư dân (vd: 1205, An)",
                    leadingIcon = { Icon(BqtIcons.Search.line, contentDescription = null, tint = colors.text.tertiary) },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    matchingApartments.forEach { apt ->
                        val chipLabel = listOf(apt.apartmentCode, apt.contactName)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        BqtFilterChip(
                            label = chipLabel,
                            selected = bookerAptId == apt.id,
                            onClick = {
                                bookerAptId = apt.id
                                bookerAptCode = apt.apartmentCode
                                bookerName = apt.contactName
                            },
                        )
                    }
                }
                if (bookerAptCode.isNotBlank()) {
                    Text(
                        "Căn hộ đã chọn: $bookerAptCode",
                        style = BqtTheme.typography.bodySm.tabular(),
                        color = colors.brand.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                BqtTextField(
                    value = bookerName,
                    onValueChange = { bookerName = it },
                    label = "Tên người đặt *",
                    placeholder = "Nhập họ tên",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateInputField(
                        value = eventDate,
                        onValueChange = { eventDate = it; error = null },
                        label = "Ngày diễn ra *",
                        sheetTitle = "Ngày diễn ra",
                        modifier = Modifier.weight(1f),
                    )
                    DateInputField(
                        value = bookedDate,
                        onValueChange = { bookedDate = it; error = null },
                        label = "Ngày đặt *",
                        sheetTitle = "Ngày đặt",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    onClick = onDismiss,
                    enabled = !saving,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (saving) "Đang lưu..." else "Lưu thay đổi",
                    enabled = canSave,
                    loading = saving,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val payload = JSONObject()
                            .put("community_area_sqm", communityArea.toDoubleOrNull() ?: JSONObject.NULL)
                            .put("community_room_status", roomStatus)
                        when (roomStatus) {
                            "rented" -> {
                                val isoFromMonth = parseMonthYearInputToIso(rentFromMonth)
                                val isoToMonth = parseMonthYearInputToIso(rentToMonth)
                                if (isoFromMonth.isNullOrBlank() || isoToMonth.isNullOrBlank()) {
                                    error = "Thời gian thuê không hợp lệ. Vui lòng nhập theo định dạng mm/yyyy."
                                    return@BqtPrimaryButton
                                }
                                payload.put("community_tenant_name", tenantName.trim())
                                    .put("community_tenant_phone", tenantPhone.trim())
                                    .put("community_rent_from_month", isoFromMonth)
                                    .put("community_rent_to_month", isoToMonth)
                                    .put("community_rent_price", rentPrice.toLong())
                            }
                            "scheduled" -> {
                                val isoEventDate = parseDateInputToIso(eventDate)
                                val isoBookedDate = parseDateInputToIso(bookedDate)
                                if (isoEventDate.isNullOrBlank() || isoBookedDate.isNullOrBlank()) {
                                    error = "Ngày sự kiện / ngày đặt không hợp lệ. Định dạng: ${systemDateLabel()}."
                                    return@BqtPrimaryButton
                                }
                                payload.put("community_event_name", eventName.trim())
                                    .put("community_booker_apartment_id", bookerAptId.ifBlank { JSONObject.NULL })
                                    .put("community_booker_apartment_code", bookerAptCode.trim())
                                    .put("community_booker_name", bookerName.trim())
                                    .put("community_event_date", isoEventDate)
                                    .put("community_booked_date", isoBookedDate)
                            }
                        }
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val updated = viewModel.runAuthed { t, a ->
                                    a.updateTower(t, wsId, tower.id, tower.updatedAt, payload)
                                }
                                onSaved(updated)
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể cập nhật phòng cộng đồng."
                            } finally {
                                saving = false
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun FloorApartmentsScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    towerId: String,
    towerCode: String,
    floorId: String,
    floorNumber: Int,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val canUpdate = viewModel.can("building", "update")

    var floorApts by remember(wsId, floorId) { mutableStateOf<List<Apartment>>(emptyList()) }
    var selectedStatusFilter by remember(wsId, floorId) { mutableStateOf<String?>(null) }
    var detailApartment by remember { mutableStateOf<Apartment?>(null) }

    var loading by remember(wsId, floorId) { mutableStateOf(true) }
    var error by remember(wsId, floorId) { mutableStateOf<String?>(null) }
    var info by remember(wsId, floorId) { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(wsId, floorId) {
        if (wsId.isBlank() || floorId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            floorApts = viewModel.runAuthed { t, a ->
                a.apartments(t, wsId, towerId = towerId, floorId = floorId)
            }.sortedBy { it.apartmentNumber }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách căn hộ tầng $floorNumber."
        } finally {
            loading = false
        }
    }

    val handedOverCount = remember(floorApts) { floorApts.count(::isApartmentHandedOver) }
    val filteredApts = remember(floorApts, selectedStatusFilter) {
        val target = selectedStatusFilter
        if (target == null) floorApts else floorApts.filter { it.status == target }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Tòa $towerCode · Tầng $floorNumber", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                val colors = BqtTheme.colors
                BqtCard {
                    Text(
                        "Đã bàn giao: $handedOverCount/${floorApts.size} căn hộ",
                        style = BqtTheme.typography.titleGroup.tabular(),
                        color = colors.brand.primary,
                    )
                    val unknownCount = floorApts.count { it.status == "unknown" }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SelectableStatusFilterTag(
                            label = "Tất cả",
                            selected = selectedStatusFilter == null,
                            bg = colors.surface.segmented,
                            fg = colors.brand.primary,
                            onClick = { selectedStatusFilter = null },
                        )
                        SelectableStatusFilterTag(
                            label = "Chủ ở: ${floorApts.count { it.status == "owner_occupied" }}",
                            selected = selectedStatusFilter == "owner_occupied",
                            bg = colors.status.success.subtle,
                            fg = colors.status.success.solid,
                            onClick = {
                                selectedStatusFilter = if (selectedStatusFilter == "owner_occupied") null else "owner_occupied"
                            },
                        )
                        SelectableStatusFilterTag(
                            label = "Cho thuê: ${floorApts.count { it.status == "rented" }}",
                            selected = selectedStatusFilter == "rented",
                            bg = colors.brand.primarySubtle,
                            fg = colors.brand.primary,
                            onClick = {
                                selectedStatusFilter = if (selectedStatusFilter == "rented") null else "rented"
                            },
                        )
                        SelectableStatusFilterTag(
                            label = "Trống: ${floorApts.count { it.status == "vacant" }}",
                            selected = selectedStatusFilter == "vacant",
                            bg = colors.surface.segmented,
                            fg = colors.text.secondary,
                            onClick = {
                                selectedStatusFilter = if (selectedStatusFilter == "vacant") null else "vacant"
                            },
                        )
                        SelectableStatusFilterTag(
                            label = "Chưa bàn giao: ${floorApts.count { it.status == "not_handed_over" }}",
                            selected = selectedStatusFilter == "not_handed_over",
                            bg = colors.status.warning.subtle,
                            fg = colors.status.warning.onSubtle,
                            onClick = {
                                selectedStatusFilter = if (selectedStatusFilter == "not_handed_over") null else "not_handed_over"
                            },
                        )
                        if (unknownCount > 0) {
                            SelectableStatusFilterTag(
                                label = "Chưa xác định: $unknownCount",
                                selected = selectedStatusFilter == "unknown",
                                bg = colors.surface.segmented,
                                fg = colors.text.secondary,
                                onClick = {
                                    selectedStatusFilter = if (selectedStatusFilter == "unknown") null else "unknown"
                                },
                            )
                        }
                    }
                }
            }

            if (filteredApts.isEmpty() && !loading) {
                item {
                    if (selectedStatusFilter != null) {
                        EmptyStateCard(
                            "Không có căn hộ thuộc trạng thái đã chọn",
                            "Nhấn vào tag đang chọn hoặc chọn Tất cả để xem đầy đủ tầng.",
                        )
                    } else {
                        EmptyStateCard(
                            "Chưa có căn hộ ở tầng này",
                            "Quay lại màn hình tòa nhà để thêm căn hộ mới.",
                        )
                    }
                }
            } else {
                items(filteredApts, key = { it.id }) { apt ->
                    ApartmentItemCard(
                        apt = apt,
                        canUpdate = canUpdate,
                        onClick = { detailApartment = apt },
                        onUpdate = {
                            viewModel.openOverlay(
                                OverlayDestination.ApartmentForm(
                                    apartmentId = apt.id,
                                    towerId = apt.towerId,
                                    floorId = apt.floorId,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }

    detailApartment?.let { selectedApt ->
        ApartmentDetailBottomSheet(
            apt = selectedApt,
            towerCode = towerCode,
            floorNumber = floorNumber,
            canUpdate = canUpdate,
            onUpdate = {
                detailApartment = null
                viewModel.openOverlay(
                    OverlayDestination.ApartmentForm(
                        apartmentId = selectedApt.id,
                        towerId = selectedApt.towerId,
                        floorId = selectedApt.floorId,
                    ),
                )
            },
            onDismiss = { detailApartment = null },
        )
    }
}

@Composable
private fun SelectableStatusFilterTag(
    label: String,
    selected: Boolean,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
) {
    val container = if (selected) fg else bg
    val content = if (selected) Color.White else fg
    Surface(
        color = container,
        shape = BqtTheme.radius.fullShape,
        border = BorderStroke(BqtTheme.strokes.card, if (selected) fg else fg.copy(alpha = 0.25f)),
        modifier = Modifier
            .defaultMinSize(minHeight = BqtTheme.sizes.minTouchTarget)
            .clip(BqtTheme.radius.fullShape)
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                color = content,
                style = BqtTheme.typography.labelBadge,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ApartmentFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    apartmentId: String?,
    defaultTowerId: String,
    defaultFloorId: String?,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val isEdit = !apartmentId.isNullOrBlank()

    var loading by remember(wsId, apartmentId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var existing by remember(wsId, apartmentId) { mutableStateOf<Apartment?>(null) }
    var towers by remember(wsId) { mutableStateOf<List<Tower>>(emptyList()) }
    var towerFloors by remember(wsId) { mutableStateOf<List<FloorItem>>(emptyList()) }
    var towerApts by remember(wsId) { mutableStateOf<List<Apartment>>(emptyList()) }
    var stacks by remember(wsId) { mutableStateOf<List<ApartmentStack>>(emptyList()) }

    var towerId by remember { mutableStateOf(defaultTowerId) }
    var selectedFloorNumber by remember { mutableIntStateOf(2) }
    var floorDropdownExpanded by remember { mutableStateOf(false) }
    var aptNum by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(if (isEdit) "unknown" else "owner_occupied") }
    var useOverride by remember { mutableStateOf(false) }
    var typeOverride by remember { mutableStateOf("") }
    var bathroomOverride by remember { mutableStateOf("") }
    var areaOverride by remember { mutableStateOf("") }
    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var contactEmail by remember { mutableStateOf("") }
    var tenantName by remember { mutableStateOf("") }
    var tenantPhone by remember { mutableStateOf("") }
    var tenantEmail by remember { mutableStateOf("") }
    var handoverDate by remember { mutableStateOf("") }
    var confirmReplaceContact by remember { mutableStateOf(false) }

    LaunchedEffect(wsId, apartmentId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val towersDef = async { viewModel.runAuthed { t, a -> a.towers(t, wsId) } }
                val stacksDef = async { viewModel.runAuthed { t, a -> a.stacks(t, wsId) } }
                val aptDef = async {
                    if (isEdit) {
                        viewModel.runAuthed { t, a ->
                            a.apartments(
                                t,
                                wsId,
                                towerId = defaultTowerId.ifBlank { null },
                                floorId = defaultFloorId,
                            )
                        }.firstOrNull { it.id == apartmentId }
                    } else {
                        null
                    }
                }
                val loadedTowers = towersDef.await()
                val loadedStacks = stacksDef.await()
                val loadedApt = aptDef.await()
                towers = loadedTowers
                stacks = loadedStacks
                existing = loadedApt

                val resolvedTowerId = loadedApt?.towerId
                    ?: defaultTowerId.takeIf { id -> loadedTowers.any { it.id == id } }
                    ?: loadedTowers.firstOrNull()?.id.orEmpty()
                towerId = resolvedTowerId

                val loadedFloors = if (resolvedTowerId.isNotBlank()) {
                    viewModel.runAuthed { t, a -> a.floors(t, wsId, resolvedTowerId) }.sortedBy { it.floorNumber }
                } else {
                    emptyList()
                }
                val loadedTowerApts = if (!isEdit && resolvedTowerId.isNotBlank()) {
                    runCatching {
                        viewModel.runAuthed { t, a -> a.apartments(t, wsId, towerId = resolvedTowerId) }
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                towerFloors = loadedFloors
                towerApts = loadedTowerApts

                if (loadedApt != null) {
                    val aptFloorNum = loadedFloors.firstOrNull { it.id == loadedApt.floorId }?.floorNumber ?: 2
                    selectedFloorNumber = aptFloorNum
                    aptNum = loadedApt.apartmentNumber.toString()
                    status = loadedApt.status
                    useOverride = loadedApt.apartmentTypeOverride.isNotBlank() ||
                        loadedApt.bathroomCountOverride != null ||
                        loadedApt.areaSqmOverride != null
                    typeOverride = loadedApt.apartmentTypeOverride.ifBlank { loadedApt.effectiveApartmentType }
                    bathroomOverride = (loadedApt.bathroomCountOverride ?: loadedApt.effectiveBathroomCount)?.toString() ?: ""
                    areaOverride = (loadedApt.areaSqmOverride ?: loadedApt.effectiveAreaSqm)
                        ?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
                        ?: ""
                    contactName = loadedApt.contactName
                    contactPhone = loadedApt.contactPhone
                    contactEmail = loadedApt.contactEmail
                    tenantName = loadedApt.tenantName
                    tenantPhone = loadedApt.tenantPhone
                    tenantEmail = loadedApt.tenantEmail
                    handoverDate = formatDate(loadedApt.handoverDate)
                } else {
                    val activeTw = loadedTowers.firstOrNull { it.id == resolvedTowerId }
                    val floorNums = if (loadedFloors.isNotEmpty()) {
                        loadedFloors.map { it.floorNumber }.sorted()
                    } else {
                        val startFloor = ((activeTw?.serviceFloors ?: 0) + 1).coerceAtLeast(1)
                        val count = (activeTw?.apartmentFloors ?: activeTw?.totalFloors ?: 20).coerceAtLeast(1)
                        (startFloor until (startFloor + count)).toList()
                    }
                    val presetFloorNum = defaultFloorId?.let { id ->
                        loadedFloors.firstOrNull { it.id == id }?.floorNumber
                    }
                    selectedFloorNumber = when {
                        presetFloorNum != null && presetFloorNum in floorNums -> presetFloorNum
                        else -> floorNums.firstOrNull() ?: 2
                    }
                }
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải thông tin căn hộ."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(towerId) {
        if (!isEdit && !loading && towerId.isNotBlank()) {
            val loaded = runCatching {
                viewModel.runAuthed { t, a -> a.floors(t, wsId, towerId) }.sortedBy { it.floorNumber }
            }.getOrElse { emptyList() }
            val loadedApts = runCatching {
                viewModel.runAuthed { t, a -> a.apartments(t, wsId, towerId = towerId) }
            }.getOrElse { emptyList() }
            towerFloors = loaded
            towerApts = loadedApts
            val activeTw = towers.firstOrNull { it.id == towerId }
            val validFloors = if (loaded.isNotEmpty()) {
                loaded.map { it.floorNumber }.sorted()
            } else {
                val startFloor = ((activeTw?.serviceFloors ?: 0) + 1).coerceAtLeast(1)
                val count = (activeTw?.apartmentFloors ?: activeTw?.totalFloors ?: 20).coerceAtLeast(1)
                (startFloor until (startFloor + count)).toList()
            }
            if (selectedFloorNumber !in validFloors) {
                selectedFloorNumber = validFloors.firstOrNull() ?: 1
            }
        }
    }

    val selectedTower = remember(towers, towerId) {
        towers.firstOrNull { it.id == towerId }
    }
    val availableFloorNumbers = remember(towerFloors, selectedTower) {
        if (towerFloors.isNotEmpty()) {
            towerFloors.map { it.floorNumber }.sorted()
        } else {
            val startFloor = ((selectedTower?.serviceFloors ?: 0) + 1).coerceAtLeast(1)
            val count = (selectedTower?.apartmentFloors ?: selectedTower?.totalFloors ?: 20).coerceAtLeast(1)
            (startFloor until (startFloor + count)).toList()
        }
    }
    val maxUnitsPerFloor = remember(selectedTower, stacks, towerId) {
        selectedTower?.apartmentsPerFloor?.takeIf { it > 0 }
            ?: stacks.filter { it.towerId == towerId }.maxOfOrNull { it.stackNumber }
            ?: 11
    }

    val matchingStack = remember(existing?.stackId, towerId, aptNum, stacks) {
        val existingStackId = existing?.stackId.orEmpty()
        if (existingStackId.isNotBlank()) {
            stacks.firstOrNull { it.id == existingStackId }
        } else {
            null
        } ?: run {
            val num = aptNum.toIntOrNull()
            if (num != null) stacks.firstOrNull { it.towerId == towerId && it.stackNumber == num } else null
        }
    }

    LaunchedEffect(isEdit, loading, matchingStack?.id) {
        if (!isEdit && !loading && !useOverride && matchingStack != null) {
            typeOverride = matchingStack.apartmentType
            bathroomOverride = matchingStack.bathroomCount?.toString() ?: ""
            areaOverride = matchingStack.areaSqm
                ?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
                ?: ""
        }
    }
    val matchingSlotApartment = remember(isEdit, towerId, towerFloors, towerApts, selectedFloorNumber, aptNum) {
        if (isEdit) null else {
            val num = aptNum.toIntOrNull() ?: return@remember null
            val floorIdForNum = towerFloors.firstOrNull { it.floorNumber == selectedFloorNumber }?.id
                ?: return@remember null
            towerApts.firstOrNull {
                it.towerId == towerId && it.floorId == floorIdForNum && it.apartmentNumber == num
            }
        }
    }
    val slotAlreadyHandedOver = matchingSlotApartment != null &&
        matchingSlotApartment.status !in listOf("not_handed_over", "unknown")

    val showOwnerSection = status in listOf("owner_occupied", "rented", "vacant")
    val needsOwnerRequired = status == "owner_occupied" || status == "rented"
    val showTenantSection = status == "rented"
    val parsedAptNumber = aptNum.toIntOrNull()
    val canSave = !loading && !saving &&
        (existing != null || (
            towerId.isNotBlank() &&
                selectedFloorNumber in availableFloorNumbers &&
                parsedAptNumber != null &&
                parsedAptNumber in 1..maxUnitsPerFloor &&
                !slotAlreadyHandedOver
            )) &&
        (!needsOwnerRequired || (contactName.isNotBlank() && contactPhone.isNotBlank())) &&
        (!showTenantSection || (tenantName.isNotBlank() && tenantPhone.isNotBlank()))

    fun buildAndSubmit() {
        val rawHandover = handoverDate.trim()
        val isoHandover = parseDateInputToIso(rawHandover)
        if (rawHandover.isNotBlank() && isoHandover == null) {
            error = "Ngày bàn giao không hợp lệ. Vui lòng nhập theo định dạng dd/mm/yyyy."
            return
        }

        val normalizedAreaText = areaOverride.trim().replace(',', '.')
        val parsedBathrooms = if (bathroomOverride.isBlank()) null else bathroomOverride.toIntOrNull()
        if (bathroomOverride.isNotBlank() && (parsedBathrooms == null || parsedBathrooms !in 0..20)) {
            error = "Số nhà vệ sinh phải là số nguyên từ 0 đến 20."
            return
        }
        val parsedArea = if (normalizedAreaText.isBlank()) null else normalizedAreaText.toDoubleOrNull()
        if (normalizedAreaText.isNotBlank() && (parsedArea == null || parsedArea < 0.0)) {
            error = "Diện tích căn hộ phải là số không âm hợp lệ."
            return
        }

        val p = JSONObject().put("status", status)
        if (useOverride) {
            p.put("apartment_type_override", typeOverride.trim().ifBlank { JSONObject.NULL })
            p.put("bathroom_count_override", parsedBathrooms ?: JSONObject.NULL)
            p.put("area_sqm_override", parsedArea ?: JSONObject.NULL)
        } else {
            p.put("apartment_type_override", JSONObject.NULL)
            p.put("bathroom_count_override", JSONObject.NULL)
            p.put("area_sqm_override", JSONObject.NULL)
        }
        if (showOwnerSection) {
            if (contactName.isNotBlank()) p.put("contact_name", contactName.trim()) else if (existing != null) p.put("contact_name", JSONObject.NULL)
            if (contactPhone.isNotBlank()) p.put("contact_phone", contactPhone.trim()) else if (existing != null) p.put("contact_phone", JSONObject.NULL)
            if (contactEmail.isNotBlank()) p.put("contact_email", contactEmail.trim()) else if (existing != null) p.put("contact_email", JSONObject.NULL)
        }
        if (showTenantSection) {
            p.put("tenant_name", tenantName.trim())
            p.put("tenant_phone", tenantPhone.trim())
            if (tenantEmail.isNotBlank()) p.put("tenant_email", tenantEmail.trim()) else if (existing != null) p.put("tenant_email", JSONObject.NULL)
        }
        if (!isoHandover.isNullOrBlank()) {
            p.put("handover_date", isoHandover)
        } else if (existing != null) {
            p.put("handover_date", JSONObject.NULL)
        }

        scope.launch {
            saving = true
            error = null
            try {
                val target = existing
                val stackPayload = JSONObject()
                    .put("apartment_type", typeOverride.trim().ifBlank { JSONObject.NULL })
                    .put("bathroom_count", parsedBathrooms ?: JSONObject.NULL)
                    .put("area_sqm", parsedArea ?: JSONObject.NULL)

                suspend fun syncSharedStackIfNeeded(stackTowerId: String, stackNum: Int): ApartmentStack? {
                    if (useOverride || stackTowerId.isBlank() || stackNum <= 0) return null
                    val currentStack = matchingStack ?: stacks.firstOrNull {
                        it.towerId == stackTowerId && it.stackNumber == stackNum
                    }
                    return if (currentStack != null) {
                        viewModel.runAuthed { t, a ->
                            a.updateStack(t, wsId, currentStack.id, currentStack.updatedAt, stackPayload)
                        }
                    } else {
                        viewModel.runAuthed { t, a ->
                            a.createStack(
                                t,
                                wsId,
                                JSONObject(stackPayload.toString())
                                    .put("tower_id", stackTowerId)
                                    .put("stack_number", stackNum),
                            )
                        }
                    }
                }

                if (target == null) {
                    val slot = matchingSlotApartment
                    val numInt = aptNum.toInt()
                    val syncedStack = syncSharedStackIfNeeded(towerId, numInt)
                    if (syncedStack != null && p.optString("stack_id").isBlank()) {
                        p.put("stack_id", syncedStack.id)
                    }
                    if (slot != null && slot.status in listOf("not_handed_over", "unknown")) {
                        viewModel.runAuthed { t, a -> a.updateApartment(t, wsId, slot.id, slot.updatedAt, p) }
                        viewModel.postNotice("Đã bàn giao căn hộ ${slot.apartmentCode}.")
                    } else {
                        val resolvedFloorId = towerFloors.firstOrNull { it.floorNumber == selectedFloorNumber }?.id
                            ?: viewModel.runAuthed { t, a ->
                                a.createFloor(t, wsId, towerId, selectedFloorNumber)
                            }.id
                        p.put("tower_id", towerId)
                            .put("floor_id", resolvedFloorId)
                            .put("apartment_number", numInt)
                        val created = viewModel.runAuthed { t, a -> a.createApartment(t, wsId, p) }
                        viewModel.postNotice("Đã bàn giao căn hộ ${created.apartmentCode}.")
                    }
                } else {
                    val syncedStack = syncSharedStackIfNeeded(target.towerId, target.apartmentNumber)
                    if (syncedStack != null && target.stackId.isBlank()) {
                        p.put("stack_id", syncedStack.id)
                    }
                    viewModel.runAuthed { t, a -> a.updateApartment(t, wsId, target.id, target.updatedAt, p) }
                    viewModel.postNotice(
                        if (useOverride) "Đã cập nhật thông số riêng cho căn hộ ${target.apartmentCode}."
                        else "Đã cập nhật căn hộ ${target.apartmentCode} và các căn cùng trục.",
                    )
                }
                onBack()
            } catch (e: Exception) {
                error = e.message ?: "Không thể lưu thông tin căn hộ."
            } finally {
                saving = false
            }
        }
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

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(
            title = if (isEdit) "Cập nhật ${existing?.apartmentCode ?: "căn hộ"}" else "Căn hộ mới bàn giao",
            onBack = onBack,
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }

            val colors = BqtTheme.colors
            BqtCard {
                if (isEdit) {
                    Text("Thông tin căn hộ & Thông số", style = BqtTheme.typography.titleCard, color = colors.brand.primary)
                }

                val curApt = existing
                if (curApt != null) {
                    val aptTower = towers.firstOrNull { it.id == curApt.towerId }
                    val floorNum = towerFloors.firstOrNull { it.id == curApt.floorId }?.floorNumber
                    BqtSubtleBox {
                        DetailKeyValueRow("Mã căn hộ", curApt.apartmentCode)
                        if (aptTower != null || floorNum != null) {
                            DetailKeyValueRow(
                                "Vị trí",
                                listOfNotNull(
                                    aptTower?.displayTitle,
                                    floorNum?.let { "Tầng $it" },
                                    "Trục ${curApt.apartmentNumber}/$maxUnitsPerFloor",
                                ).joinToString(" · "),
                            )
                        }
                    }
                } else {
                    Text("Căn hộ thuộc tòa", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        towers.forEach { tw ->
                            BqtFilterChip(
                                label = tw.displayTitle,
                                selected = towerId == tw.id,
                                onClick = { towerId = tw.id },
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        BqtTextField(
                            value = "Tầng $selectedFloorNumber",
                            onValueChange = {},
                            readOnly = true,
                            showClearIcon = false,
                            label = "Thuộc tầng ở (${availableFloorNumbers.size} tầng)",
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = floorDropdownExpanded)
                            },
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(BqtTheme.radius.mdShape)
                                .clickable { floorDropdownExpanded = true },
                        )
                        DropdownMenu(
                            expanded = floorDropdownExpanded,
                            onDismissRequest = { floorDropdownExpanded = false },
                            shadowElevation = BqtTheme.elevation.raised,
                            modifier = Modifier
                                .background(colors.surface.surface)
                                .heightIn(max = 280.dp),
                        ) {
                            availableFloorNumbers.forEach { floorNum ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Tầng $floorNum",
                                            style = BqtTheme.typography.bodyMd.tabular(),
                                            fontWeight = if (selectedFloorNumber == floorNum) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selectedFloorNumber == floorNum) colors.brand.primary else colors.text.primary,
                                        )
                                    },
                                    onClick = {
                                        selectedFloorNumber = floorNum
                                        floorDropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    val aptNumError = when {
                        aptNum.isNotEmpty() && (parsedAptNumber == null || parsedAptNumber !in 1..maxUnitsPerFloor) -> {
                            "Vui lòng nhập số căn từ 1 đến $maxUnitsPerFloor (không dùng số 0 ở đầu)."
                        }
                        slotAlreadyHandedOver && matchingSlotApartment != null -> {
                            "Căn hộ ${matchingSlotApartment.apartmentCode} đã ở trạng thái ${apartmentStatusLabel(matchingSlotApartment.status)}. Hãy mở căn hộ để cập nhật."
                        }
                        else -> null
                    }
                    BqtTextField(
                        value = aptNum,
                        onValueChange = { raw ->
                            aptNum = raw.filter(Char::isDigit).trimStart('0').take(2)
                        },
                        label = "Số căn hộ / Trục (1–$maxUnitsPerFloor) *",
                        placeholder = "Nhập số trục căn hộ",
                        supportingError = aptNumError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        tabularText = true,
                    )
                    if (aptNumError == null && parsedAptNumber != null && selectedTower != null) {
                        val previewCode = "${selectedFloorNumber}${parsedAptNumber.toString().padStart(2, '0')}-${selectedTower.code.trim()}"
                        val noteSuffix = if (matchingSlotApartment != null) {
                            " (đang ${apartmentStatusLabel(matchingSlotApartment.status)} · sẽ cập nhật bàn giao)"
                        } else {
                            " (căn mới)"
                        }
                        Text("Mã căn hộ: $previewCode$noteSuffix", style = BqtTheme.typography.bodySm.tabular(), color = colors.brand.primary)
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Căn hộ có thông số riêng", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
                    Switch(
                        checked = useOverride,
                        onCheckedChange = { checked ->
                            useOverride = checked
                            if (checked) {
                                typeOverride = ""
                                bathroomOverride = ""
                                areaOverride = ""
                            } else if (matchingStack != null) {
                                typeOverride = matchingStack.apartmentType
                                bathroomOverride = matchingStack.bathroomCount?.toString() ?: ""
                                areaOverride = matchingStack.areaSqm
                                    ?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
                                    ?: ""
                            }
                        },
                    )
                }
                BqtTextField(
                    value = typeOverride,
                    onValueChange = { typeOverride = it },
                    label = "Loại căn hộ (vd: 2 ngủ, penthouse)",
                    placeholder = "Nhập loại căn hộ",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BqtTextField(
                        value = bathroomOverride,
                        onValueChange = { bathroomOverride = it.filter(Char::isDigit) },
                        label = "Số nhà vệ sinh",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        tabularText = true,
                        modifier = Modifier.weight(1f),
                    )
                    BqtTextField(
                        value = areaOverride,
                        onValueChange = { areaOverride = it },
                        label = "Diện tích (m²)",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        tabularText = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                DateInputField(
                    value = handoverDate,
                    onValueChange = { handoverDate = it; error = null },
                    label = "Ngày bàn giao (${systemDateLabel()})",
                    sheetTitle = "Ngày bàn giao",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BqtCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("owner_occupied", "rented", "vacant", "not_handed_over", "unknown").forEach { st ->
                        BqtFilterChip(
                            label = apartmentStatusLabel(st),
                            selected = status == st,
                            onClick = { status = st },
                        )
                    }
                }
                if (!showOwnerSection && existing != null && existing?.contactName?.isNotBlank() == true) {
                    Text(
                        "Liên hệ cũ (${existing?.contactName}) được giữ lại an toàn khi ẩn.",
                        style = BqtTheme.typography.bodySm,
                        color = colors.text.secondary,
                    )
                }
            }

            if (showOwnerSection) {
                BqtCard {
                    Text("Chủ sở hữu", style = BqtTheme.typography.titleGroup, color = colors.brand.primary)
                    BqtTextField(
                        value = contactName,
                        onValueChange = { contactName = it },
                        label = if (needsOwnerRequired) "Họ tên *" else "Họ tên",
                        placeholder = "Nhập họ tên",
                    )
                    BqtTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it },
                        label = if (needsOwnerRequired) "Số điện thoại *" else "Số điện thoại",
                        placeholder = "09...",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        tabularText = true,
                    )
                    BqtTextField(
                        value = contactEmail,
                        onValueChange = { contactEmail = it },
                        label = "Email",
                        placeholder = "example@email.com",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                }
            }

            if (showTenantSection) {
                BqtCard {
                    Text("Người thuê", style = BqtTheme.typography.titleGroup, color = colors.brand.primary)
                    BqtTextField(
                        value = tenantName,
                        onValueChange = { tenantName = it },
                        label = "Họ tên *",
                        placeholder = "Nhập họ tên",
                    )
                    BqtTextField(
                        value = tenantPhone,
                        onValueChange = { tenantPhone = it },
                        label = "Số điện thoại *",
                        placeholder = "09...",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        tabularText = true,
                    )
                    BqtTextField(
                        value = tenantEmail,
                        onValueChange = { tenantEmail = it },
                        label = "Email",
                        placeholder = "example@email.com",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                }
            }
        }

        Surface(color = BqtTheme.colors.surface.surface, shadowElevation = BqtTheme.elevation.raised) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    onClick = onBack,
                    enabled = !saving,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (saving) "Đang lưu..." else "Lưu",
                    enabled = canSave,
                    loading = saving,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val cur = existing
                        val replaced = cur != null && cur.contactName.isNotBlank() && needsOwnerRequired &&
                            (cur.contactName != contactName.trim() || cur.contactPhone != contactPhone.trim())
                        if (replaced) confirmReplaceContact = true else buildAndSubmit()
                    },
                )
            }
        }
    }
}

private fun matchesApartmentFilter(
    apt: Apartment,
    searchQuery: String,
    filter: ApartmentFilterCriteria,
): Boolean {
    val needle = searchQuery.trim()
    val matchQuery = needle.isBlank() ||
        apt.apartmentCode.contains(needle, ignoreCase = true) ||
        apt.contactName.contains(needle, ignoreCase = true) ||
        apt.tenantName.contains(needle, ignoreCase = true)
    if (!matchQuery) return false
    if (filter.status != null && apt.status != filter.status) return false
    if (filter.apartmentType != null && !apt.effectiveApartmentType.equals(filter.apartmentType, ignoreCase = true)) {
        return false
    }
    return true
}

@Composable
private fun ApartmentItemCard(
    apt: Apartment,
    canUpdate: Boolean,
    onClick: () -> Unit,
    onUpdate: () -> Unit,
) {
    val context = LocalContext.current
    val (statusBg, statusFg) = apartmentStatusColors(apt.status)
    val showOwnerContact = apt.status in listOf("owner_occupied", "rented", "vacant") &&
        (apt.contactName.isNotBlank() || apt.contactPhone.isNotBlank())
    val showTenantContact = apt.status == "rented" &&
        (apt.tenantName.isNotBlank() || apt.tenantPhone.isNotBlank())

    val colors = BqtTheme.colors
    BqtCard(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        apt.apartmentCode,
                        style = BqtTheme.typography.titleGroup.tabular(),
                        color = colors.text.primary,
                    )
                    Surface(
                        color = colors.brand.primarySubtle,
                        shape = BqtTheme.radius.smShape,
                    ) {
                        Text(
                            text = "Trục ${apt.apartmentNumber}",
                            style = BqtTheme.typography.labelBadge.tabular(),
                            color = colors.brand.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                StatusPill(
                    apartmentStatusLabel(apt.status),
                    statusBg,
                    statusFg,
                )
            }
            if (canUpdate) {
                IconButton(
                    onClick = onUpdate,
                    modifier = Modifier.bqtMinTouchTarget(),
                ) {
                    Icon(
                        BqtIcons.Edit.line,
                        contentDescription = "Cập nhật ${apt.apartmentCode}",
                        tint = colors.brand.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

            val meta = buildList {
                val typeLabel = formatApartmentTypeLabel(apt.effectiveApartmentType)
                if (typeLabel.isNotBlank()) add(typeLabel)
                apt.effectiveBathroomCount?.let { wc -> add("$wc nhà vệ sinh") }
                apt.effectiveAreaSqm?.let { add("${formatSqm(it)} m²") }
                if (apt.apartmentTypeOverride.isNotBlank() || apt.bathroomCountOverride != null || apt.areaSqmOverride != null) {
                    add("Ghi đè riêng")
                }
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            }

            Text(
                if (apt.handoverDate.isNotBlank()) {
                    "Bàn giao: ${formatDate(apt.handoverDate)}"
                } else if (isApartmentHandedOver(apt)) {
                    "Đã bàn giao"
                } else {
                    "Chưa bàn giao"
                },
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
            )

            if (showOwnerContact || showTenantContact) {
                HorizontalDivider(
                    color = BrandSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (showOwnerContact) {
                        ApartmentContactLine(
                            roleLabel = "Chủ sở hữu",
                            name = apt.contactName,
                            phone = apt.contactPhone,
                            onCall = { dialPhoneNumber(context, apt.contactPhone) },
                        )
                    }
                    if (showTenantContact) {
                        ApartmentContactLine(
                            roleLabel = "Người thuê",
                            name = apt.tenantName,
                            phone = apt.tenantPhone,
                            onCall = { dialPhoneNumber(context, apt.tenantPhone) },
                        )
                    }
                }
            }
        }
}

@Composable
private fun ApartmentContactLine(
    roleLabel: String,
    name: String,
    phone: String,
    onCall: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val text = listOfNotNull(
            name.takeIf { it.isNotBlank() },
            phone.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        Text(
            text = "$roleLabel: $text",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (phone.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            InlineCallButton(phone = phone, onCall = onCall)
        }
    }
}

private fun apartmentStatusColors(status: String): Pair<Color, Color> = when (status) {
    "owner_occupied" -> BrandSuccessContainer to BrandSuccess
    "rented" -> BrandPrimaryContainer to BrandPrimary
    "not_handed_over" -> BrandWarningContainer to BrandWarning
    else -> BrandSurfaceVariant to BrandMutedText
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApartmentDetailBottomSheet(
    apt: Apartment,
    towerCode: String,
    floorNumber: Int?,
    canUpdate: Boolean,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (statusBg, statusFg) = apartmentStatusColors(apt.status)
    val showOwnerSection = apt.status in listOf("owner_occupied", "rented", "vacant") ||
        apt.contactName.isNotBlank() || apt.contactPhone.isNotBlank() || apt.contactEmail.isNotBlank()
    val showTenantSection = apt.status == "rented"

    val colors = BqtTheme.colors
    BqtModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Thông tin căn hộ",
                        style = BqtTheme.typography.headingSection,
                        color = colors.text.primary,
                    )
                    StatusPill(apartmentStatusLabel(apt.status), statusBg, statusFg)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(BqtIcons.Close.line, contentDescription = "Đóng", tint = colors.text.primary)
                }
            }

            BqtSubtleBox {
                Text(
                    "Thông tin căn hộ & Thông số",
                    style = BqtTheme.typography.titleGroup,
                    color = colors.brand.primary,
                )
                DetailKeyValueRow("Mã căn hộ", apt.apartmentCode)
                val location = listOfNotNull(
                    towerCode.takeIf { it.isNotBlank() }?.let { "Tòa $it" },
                    floorNumber?.let { "Tầng $it" },
                ).joinToString(" · ")
                if (location.isNotBlank()) {
                    DetailKeyValueRow("Vị trí", location)
                }
                DetailKeyValueRow("Trục", "Trục ${apt.apartmentNumber}")
                DetailKeyValueRow(
                    "Loại căn hộ",
                    formatApartmentTypeLabel(apt.effectiveApartmentType).ifBlank { "Chưa cập nhật" },
                )
                DetailKeyValueRow(
                    "Số nhà vệ sinh",
                    apt.effectiveBathroomCount?.let { "$it nhà vệ sinh" } ?: "Chưa cập nhật",
                )
                DetailKeyValueRow(
                    "Diện tích",
                    apt.effectiveAreaSqm?.let { "${formatSqm(it)} m²" } ?: "Chưa cập nhật",
                )
                DetailKeyValueRow(
                    "Ngày bàn giao",
                    when {
                        apt.handoverDate.isNotBlank() -> formatDate(apt.handoverDate)
                        isApartmentHandedOver(apt) -> "Đã bàn giao"
                        else -> "Chưa bàn giao"
                    },
                )
            }

            if (showOwnerSection) {
                BqtSubtleBox {
                    Text(
                        "Chủ sở hữu",
                        style = BqtTheme.typography.titleGroup,
                        color = colors.brand.primary,
                    )
                    DetailKeyValueRow("Họ tên", apt.contactName.ifBlank { "—" })
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Số điện thoại", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                apt.contactPhone.ifBlank { "—" },
                                style = BqtTheme.typography.bodyMd.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = colors.text.primary,
                            )
                            InlineCallButton(
                                phone = apt.contactPhone,
                                onCall = { dialPhoneNumber(context, apt.contactPhone) },
                            )
                        }
                    }
                    DetailKeyValueRow("Email", apt.contactEmail.ifBlank { "—" })
                }
            }

            if (showTenantSection) {
                BqtSubtleBox {
                    Text(
                        "Người thuê",
                        style = BqtTheme.typography.titleGroup,
                        color = colors.brand.primary,
                    )
                    DetailKeyValueRow("Họ tên", apt.tenantName.ifBlank { "—" })
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Số điện thoại", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                apt.tenantPhone.ifBlank { "—" },
                                style = BqtTheme.typography.bodyMd.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = colors.text.primary,
                            )
                            InlineCallButton(
                                phone = apt.tenantPhone,
                                onCall = { dialPhoneNumber(context, apt.tenantPhone) },
                            )
                        }
                    }
                    DetailKeyValueRow("Email", apt.tenantEmail.ifBlank { "—" })
                }
            }

            if (canUpdate) {
                BqtPrimaryButton(
                    text = "Cập nhật căn hộ",
                    leadingIcon = BqtIcons.Edit.line,
                    onClick = onUpdate,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ApartmentFilterBottomSheet(
    current: ApartmentFilterCriteria,
    availableTypes: List<String>,
    onApply: (ApartmentFilterCriteria) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(current) { mutableStateOf(current) }
    val colors = BqtTheme.colors

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tiêu chí lọc căn hộ", style = BqtTheme.typography.headingSection, color = colors.text.primary)
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(BqtIcons.Close.line, contentDescription = "Đóng", tint = colors.text.primary)
                }
            }

            Text("Trạng thái căn hộ", style = BqtTheme.typography.bodyMd, color = colors.text.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BqtFilterChip(
                    label = "Tất cả",
                    selected = draft.status == null,
                    onClick = { draft = draft.copy(status = null) },
                )
                listOf("owner_occupied", "rented", "vacant", "not_handed_over", "unknown").forEach { st ->
                    BqtFilterChip(
                        label = apartmentStatusLabel(st),
                        selected = draft.status == st,
                        onClick = { draft = draft.copy(status = if (draft.status == st) null else st) },
                    )
                }
            }

            if (availableTypes.isNotEmpty()) {
                Text("Loại căn hộ", style = BqtTheme.typography.bodyMd, color = colors.text.secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BqtFilterChip(
                        label = "Tất cả",
                        selected = draft.apartmentType == null,
                        onClick = { draft = draft.copy(apartmentType = null) },
                    )
                    availableTypes.forEach { tp ->
                        BqtFilterChip(
                            label = formatApartmentTypeLabel(tp),
                            selected = draft.apartmentType == tp,
                            onClick = { draft = draft.copy(apartmentType = if (draft.apartmentType == tp) null else tp) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BqtSecondaryButton(
                    text = "Đặt lại",
                    onClick = onReset,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Áp dụng",
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
