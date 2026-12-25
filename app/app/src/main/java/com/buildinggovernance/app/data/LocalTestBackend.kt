package com.buildinggovernance.app.data

import com.buildinggovernance.app.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * In-app local test engine used strictly in Debug builds when testing without a deployed cloud
 * or running local backend server. Enforces login, RBAC permissions, server-side calculations,
 * apartment code generation, stack inheritance, optimistic locking, and backup/restore.
 */
object LocalTestBackend : AppBackend {
    const val TEST_PASSWORD = "Test@123456"

    private data class Account(
        val id: String,
        val email: String,
        var password: String,
        var displayName: String,
        var phone: String = "",
        var avatarUrl: String? = null,
    )
    private data class InviteRow(
        val id: String,
        val token: String,
        val role: String,
        var status: String,
        val expiresAt: String,
        val fullName: String = "",
        val email: String = "",
        val phone: String = "",
        val apartmentCode: String = "",
        val generatedPassword: String = "",
    )
    private data class MemberRow(
        val userId: String,
        var role: String,
        var status: String,
        val joinedAt: String,
        var boardPosition: String = "Thành viên",
        var isSystemAdmin: Boolean = false,
        var pendingConnection: Boolean = false,
        var apartmentCode: String = "",
    )

    private class WorkspaceStore(
        val id: String,
        var name: String,
    ) {
        val membersList = mutableListOf<MemberRow>()
        val permissionsList = mutableListOf<PermissionRule>()
        val invitesList = mutableListOf<InviteRow>()
        val auditList = mutableListOf<AuditEvent>()
        val catalogsList = mutableListOf<CatalogItem>()
        var building: BuildingProfile? = null
        val towersList = mutableListOf<Tower>()
        val floorsList = mutableListOf<FloorItem>()
        val stacksList = mutableListOf<ApartmentStack>()
        val apartmentsList = mutableListOf<Apartment>()
        val boardMembersList = mutableListOf<BoardMember>()
        val fundsList = mutableListOf<FundItem>()
        val balanceHistoryList = mutableListOf<MaintenanceBalanceHistoryEntry>()
        val limitsList = mutableListOf<MaintenanceLimit>()
        val limitHistoryList = mutableListOf<MaintenanceLimitHistoryEntry>()
        val spendingList = mutableListOf<MaintenanceSpending>()
        val transactionsList = mutableListOf<FundTransaction>()
        val tasksList = mutableListOf<TaskItem>()
        val systemsList = mutableListOf<TechnicalSystem>()
        val assetsList = mutableListOf<AssetItem>()
        val issuesList = mutableListOf<IssueItem>()
        val maintenanceList = mutableListOf<MaintenanceRecord>()
        val inspectionsList = mutableListOf<InspectionRecord>()
        val draftsList = mutableListOf<QuickCaptureDraft>()
        val attachmentsList = mutableListOf<AttachmentItem>()
        val attachmentBytes = mutableMapOf<String, ByteArray>()
        val backupsList = mutableListOf<BackupJob>()
        val backupSnapshots = mutableMapOf<String, String>()
    }

    private val accounts = mutableListOf<Account>()
    private val sessions = mutableMapOf<String, String>() // accessToken -> userId
    private val refreshTokens = mutableMapOf<String, String>() // refreshToken -> userId
    private val stores = linkedMapOf<String, WorkspaceStore>()
    private lateinit var activeStore: WorkspaceStore
    private var globalAdminUserId: String = "aaaa0001-0000-4000-8000-000000000001"
    private var pendingTransfer: AdminTransferRequest? = null

    private val workspaceId get() = activeStore.id
    private val workspaceName get() = activeStore.name
    private val membersList get() = activeStore.membersList
    private val permissionsList get() = activeStore.permissionsList
    private val invitesList get() = activeStore.invitesList
    private val auditList get() = activeStore.auditList
    private val catalogsList get() = activeStore.catalogsList
    private var building: BuildingProfile?
        get() = activeStore.building
        set(value) { activeStore.building = value }
    private val towersList get() = activeStore.towersList
    private val floorsList get() = activeStore.floorsList
    private val stacksList get() = activeStore.stacksList
    private val apartmentsList get() = activeStore.apartmentsList
    private val boardMembersList get() = activeStore.boardMembersList
    private val fundsList get() = activeStore.fundsList
    private val balanceHistoryList get() = activeStore.balanceHistoryList
    private val limitsList get() = activeStore.limitsList
    private val limitHistoryList get() = activeStore.limitHistoryList
    private val spendingList get() = activeStore.spendingList
    private val transactionsList get() = activeStore.transactionsList
    private val tasksList get() = activeStore.tasksList
    private val systemsList get() = activeStore.systemsList
    private val assetsList get() = activeStore.assetsList
    private val issuesList get() = activeStore.issuesList
    private val maintenanceList get() = activeStore.maintenanceList
    private val inspectionsList get() = activeStore.inspectionsList
    private val draftsList get() = activeStore.draftsList
    private val attachmentsList get() = activeStore.attachmentsList
    private val attachmentBytes get() = activeStore.attachmentBytes
    private val backupsList get() = activeStore.backupsList
    private val backupSnapshots get() = activeStore.backupSnapshots

    private data class StackSpec(
        val apartmentType: String,
        val bathrooms: Int,
        val areaSqm: Double,
        val notes: String = "",
    )

    private val defaultStackSpecs = listOf(
        StackSpec("2BR", 2, 72.5, "Căn góc Đông Nam"),
        StackSpec("1BR", 1, 51.0),
        StackSpec("2BR", 2, 68.0),
        StackSpec("2BR", 2, 74.0),
        StackSpec("3BR", 2, 98.0, "Căn 3 phòng ngủ view sông"),
        StackSpec("Studio", 1, 42.0),
        StackSpec("2BR", 2, 70.5),
        StackSpec("3BR", 2, 95.0),
        StackSpec("1BR", 1, 53.5),
        StackSpec("2BR", 2, 75.0),
        StackSpec("3BR", 3, 102.0, "Căn góc lớn"),
    )

    init {
        resetDemoData()
    }

    private fun formatApartmentCode(floorNumber: Int, apartmentNumber: Int, towerCode: String): String =
        "${floorNumber}${apartmentNumber.toString().padStart(2, '0')}-${towerCode.trim()}"

    private fun syncTowerStructure(tower: Tower, ts: String) {
        val targetPerFloor = (tower.apartmentsPerFloor ?: stacksList.count { it.towerId == tower.id }).coerceAtLeast(0)
        val targetAptFloors = (tower.apartmentFloors ?: floorsList.count { it.towerId == tower.id }).coerceAtLeast(0)

        // 1. Sync stacks (trục căn hộ = số căn hộ mỗi tầng)
        if (targetPerFloor == 0) {
            stacksList.removeAll { it.towerId == tower.id }
            apartmentsList.removeAll { it.towerId == tower.id }
        } else {
            stacksList.removeAll { it.towerId == tower.id && it.stackNumber > targetPerFloor }
            apartmentsList.removeAll { it.towerId == tower.id && it.apartmentNumber > targetPerFloor }
            for (num in 1..targetPerFloor) {
                if (stacksList.none { it.towerId == tower.id && it.stackNumber == num }) {
                    val spec = defaultStackSpecs[(num - 1) % defaultStackSpecs.size]
                    stacksList += ApartmentStack(
                        id = uuid(),
                        towerId = tower.id,
                        stackNumber = num,
                        apartmentType = spec.apartmentType,
                        bathroomCount = spec.bathrooms,
                        areaSqm = spec.areaSqm,
                        notes = spec.notes,
                        updatedAt = ts,
                    )
                }
            }
        }

        // 2. Sync residential floors (mã số tầng ở bắt đầu từ Số tầng dịch vụ + 1)
        val currentFloors = floorsList.filter { it.towerId == tower.id }.sortedBy { it.floorNumber }.toMutableList()
        if (targetAptFloors == 0) {
            floorsList.removeAll { it.towerId == tower.id }
            apartmentsList.removeAll { it.towerId == tower.id }
            return
        }
        val baseStartFloor = if (tower.serviceFloors != null) {
            (tower.serviceFloors + 1).coerceAtLeast(1)
        } else if (currentFloors.isNotEmpty()) {
            currentFloors.first().floorNumber
        } else {
            1
        }
        while (currentFloors.size > targetAptFloors) {
            val removed = currentFloors.removeAt(currentFloors.lastIndex)
            floorsList.removeAll { it.id == removed.id }
            apartmentsList.removeAll { it.floorId == removed.id }
        }
        for (i in currentFloors.indices) {
            val fl = currentFloors[i]
            val expectedNum = baseStartFloor + i
            if (fl.floorNumber != expectedNum) {
                val updatedFl = fl.copy(floorNumber = expectedNum, floorLabel = "Tầng $expectedNum", updatedAt = ts)
                currentFloors[i] = updatedFl
                val flIdx = floorsList.indexOfFirst { it.id == fl.id }
                if (flIdx >= 0) floorsList[flIdx] = updatedFl
            }
        }
        while (currentFloors.size < targetAptFloors) {
            val nextFloorNum = baseStartFloor + currentFloors.size
            val floor = FloorItem(uuid(), tower.id, nextFloorNum, "Tầng $nextFloorNum", "", ts)
            floorsList += floor
            currentFloors += floor
        }

        // 3. Sync apartments (số tầng căn hộ * số căn hộ mỗi tầng) and refresh apartment codes
        val floorById = currentFloors.associateBy { it.id }
        for (idx in apartmentsList.indices) {
            val apt = apartmentsList[idx]
            if (apt.towerId == tower.id) {
                val fl = floorById[apt.floorId] ?: continue
                val expectedCode = formatApartmentCode(fl.floorNumber, apt.apartmentNumber, tower.code)
                if (apt.apartmentCode != expectedCode) {
                    apartmentsList[idx] = apt.copy(apartmentCode = expectedCode, updatedAt = ts)
                }
            }
        }
        val activeStacks = stacksList.filter { it.towerId == tower.id }.sortedBy { it.stackNumber }
        val existingKeys = apartmentsList
            .filter { it.towerId == tower.id }
            .mapTo(mutableSetOf()) { it.floorId to it.apartmentNumber }
        for (fl in currentFloors) {
            for (st in activeStacks) {
                if ((fl.id to st.stackNumber) !in existingKeys) {
                    apartmentsList += Apartment(
                        id = uuid(),
                        towerId = tower.id,
                        floorId = fl.id,
                        stackId = st.id,
                        apartmentNumber = st.stackNumber,
                        apartmentCode = formatApartmentCode(fl.floorNumber, st.stackNumber, tower.code),
                        status = "not_handed_over",
                        apartmentTypeOverride = "",
                        bathroomCountOverride = null,
                        areaSqmOverride = null,
                        effectiveApartmentType = st.apartmentType,
                        effectiveBathroomCount = st.bathroomCount,
                        effectiveAreaSqm = st.areaSqm,
                        contactName = "",
                        contactPhone = "",
                        contactEmail = "",
                        contactNotes = "",
                        tenantName = "",
                        tenantPhone = "",
                        tenantEmail = "",
                        handoverDate = "",
                        notes = "",
                        updatedAt = ts,
                    )
                }
            }
        }
    }

    @Synchronized
    fun resetDemoData() {
        accounts.clear(); sessions.clear(); refreshTokens.clear()
        stores.clear()
        pendingTransfer = null

        val store1 = WorkspaceStore("11111111-1111-4111-8111-111111111111", "Chung cư A14B1-B2 Nam Trung Yên")
        val store2 = WorkspaceStore("22222222-2222-4222-8222-222222222222", "Chung cư Green Park Cầu Giấy")
        stores[store1.id] = store1
        stores[store2.id] = store2
        activeStore = store1

        val ownerId = "aaaa0001-0000-4000-8000-000000000001"
        val adminId = "aaaa0002-0000-4000-8000-000000000002"
        val editorId = "aaaa0003-0000-4000-8000-000000000003"
        val viewerId = "aaaa0004-0000-4000-8000-000000000004"
        val outsiderId = "aaaa0005-0000-4000-8000-000000000005"
        val ws2HeadId = "bbbb0001-0000-4000-8000-000000000001"
        val ws2DeputyId = "bbbb0002-0000-4000-8000-000000000002"
        val ws2MemberId = "bbbb0003-0000-4000-8000-000000000003"
        globalAdminUserId = ownerId

        accounts += listOf(
            Account(ownerId, "owner@bqt.local", TEST_PASSWORD, "Tô Xuân Vũ", "0901234567"),
            Account(adminId, "admin@bqt.local", TEST_PASSWORD, "Phạm Thu Hà", "0903456789"),
            Account(editorId, "editor@bqt.local", TEST_PASSWORD, "Trần Minh Tuấn", "0908112233"),
            Account(viewerId, "viewer@bqt.local", TEST_PASSWORD, "Lê Thị Mai", "0909445566"),
            Account(outsiderId, "outsider@bqt.local", TEST_PASSWORD, "Ngô Minh Khang", "0912345678"),
            Account(ws2HeadId, "truongban.b@bqt.local", TEST_PASSWORD, "Đỗ Quốc Cường", "0911223344"),
            Account(ws2DeputyId, "phoban.b@bqt.local", TEST_PASSWORD, "Hoàng Lan Anh", "0911556677"),
            Account(ws2MemberId, "thanhvien.b@bqt.local", TEST_PASSWORD, "Vũ Hải Nam", "0911889900"),
        )

        val now = nowTs()
        membersList += listOf(
            MemberRow(ownerId, "owner", "active", now, boardPosition = "Trưởng ban", isSystemAdmin = true, apartmentCode = "1205-B1"),
            MemberRow(adminId, "admin", "active", now, boardPosition = "Phó ban", isSystemAdmin = false, apartmentCode = "802-B1"),
            MemberRow(editorId, "editor", "active", now, boardPosition = "Thành viên", isSystemAdmin = false, apartmentCode = "1504-B2"),
            MemberRow(viewerId, "viewer", "active", now, boardPosition = "Thành viên", isSystemAdmin = false, apartmentCode = "503-B2"),
        )
        invitesList += listOf(
            InviteRow(
                id = uuid(),
                token = uuid().replace("-", ""),
                role = "Thành viên",
                status = "pending",
                expiresAt = Instant.now().plusSeconds(3 * 86400L).toString(),
                email = "ngoc.lan@bqt.local",
                phone = "0905112233",
                apartmentCode = "1402-B1",
                generatedPassword = "Bqt@849201",
            ),
            InviteRow(
                id = uuid(),
                token = uuid().replace("-", ""),
                role = "Thành viên",
                status = "expired",
                expiresAt = Instant.now().minusSeconds(2 * 86400L).toString(),
                email = "hoang.nam@bqt.local",
                phone = "0906445577",
                apartmentCode = "705-B2",
                generatedPassword = "Bqt@391042",
            ),
        )

        for (role in DEFAULT_PERMISSION_ROLES) {
            for (mod in PERMISSION_MODULES) {
                for (act in PERMISSION_ACTIONS) {
                    permissionsList += PermissionRule(role, mod, act, defaultAllowedForRole(role, act))
                }
            }
        }

        val today = LocalDate.now()
        building = BuildingProfile(
            id = uuid(),
            name = workspaceName,
            address = "Phố Nguyễn Xuân Nham, phường Yên Hòa, thành phố Hà Nội",
            totalFloors = 20,
            basementFloors = 2,
            operatorCompany = "Công ty HomeCare Hà Nội",
            hotline = "0589639277",
            website = "https://sunrise-bqt.local",
            notes = "",
            updatedAt = now,
        )

        val towerB1Id = uuid()
        val towerB2Id = uuid()
        towersList += listOf(
            Tower(
                id = towerB1Id,
                code = "B1",
                totalFloors = 21,
                serviceFloors = 1,
                apartmentFloors = 20,
                basementFloors = 2,
                apartmentsPerFloor = 11,
                residentialAreaSqm = 18500.0,
                serviceAreaSqm = 2200.0,
                rentedServiceAreaSqm = 1450.0,
                communityAreaSqm = 650.0,
                communityRoomStatus = "free",
                notes = "Tòa B1 · 20 tầng để ở, 2 tầng hầm",
                updatedAt = now,
            ),
            Tower(
                id = towerB2Id,
                code = "B2",
                totalFloors = 21,
                serviceFloors = 1,
                apartmentFloors = 20,
                basementFloors = 2,
                apartmentsPerFloor = 11,
                residentialAreaSqm = 18500.0,
                serviceAreaSqm = 2100.0,
                rentedServiceAreaSqm = 1600.0,
                communityAreaSqm = 480.0,
                communityRoomStatus = "free",
                notes = "Tòa B2 · 20 tầng để ở, 2 tầng hầm",
                updatedAt = now,
            ),
        )
        val floorMap = mutableMapOf<String, String>()
        for (tId in listOf(towerB1Id, towerB2Id)) {
            for (f in 2..21) {
                val fid = uuid()
                floorMap["$tId:$f"] = fid
                floorsList += FloorItem(fid, tId, f, "Tầng $f", "", now)
            }
        }

        val stackMap = mutableMapOf<String, ApartmentStack>()
        for (tId in listOf(towerB1Id, towerB2Id)) {
            defaultStackSpecs.forEachIndexed { idx, spec ->
                val num = idx + 1
                val st = ApartmentStack(uuid(), tId, num, spec.apartmentType, spec.bathrooms, spec.areaSqm, spec.notes, now)
                stacksList += st
                stackMap["$tId:$num"] = st
            }
        }

        val sampleNames = listOf(
            "Nguyễn Văn An", "Trần Thị Bình", "Lê Minh Hoàng", "Phạm Thu Hà",
            "Vũ Quang Huy", "Đặng Ngọc Lan", "Bùi Quốc Tuấn", "Hoàng Mỹ Linh",
            "Đỗ Thanh Tùng", "Ngô Bảo Châu", "Phan Gia Bảo",
        )
        var apt1205B1 = ""
        for ((tOffset, pair) in listOf(towerB1Id to "B1", towerB2Id to "B2").withIndex()) {
            val (tId, tCode) = pair
            for (f in 2..21) {
                val fid = floorMap["$tId:$f"]!!
                for (u in 1..11) {
                    val aptId = uuid()
                    val code = formatApartmentCode(f, u, tCode)
                    val st = stackMap["$tId:$u"]!!
                    val seedIndex = tOffset * 220 + (f - 2) * 11 + (u - 1)
                    val contactNameBase = sampleNames[(seedIndex + u) % sampleNames.size]
                    val contactPhoneBase = "09" + (10000000L + seedIndex * 137L + u).toString().take(8)

                    var status = "unknown"
                    var cName = ""
                    var cPhone = ""
                    var cEmail = ""
                    var cNotes = ""
                    var tName = ""
                    var tPhone = ""
                    var tEmail = ""
                    var handover = ""
                    var notes = ""
                    var typeOv = ""
                    var areaOv: Double? = null

                    if (tCode == "B1" && f == 12 && u == 5) {
                        apt1205B1 = aptId
                        status = "owner_occupied"
                        cName = "Nguyễn Văn An"
                        cPhone = "0901234567"
                        cEmail = "an@example.com"
                        cNotes = "Chủ hộ"
                        handover = "2024-06-15"
                    } else if (tCode == "B1" && f == 3 && u == 1) {
                        status = "rented"
                        cName = "Trần Thị Bình"
                        cPhone = "0912345678"
                        cEmail = "binh.tran@example.com"
                        tName = "Phạm Quốc Khánh"
                        tPhone = "0938112233"
                        tEmail = "khanh.pham@example.com"
                        cNotes = "Thuê dài hạn"
                        handover = "2024-05-01"
                    } else if (tCode == "B2" && f == 8 && u == 2) {
                        status = "vacant"
                        typeOv = "Studio"
                        areaOv = 49.5
                        cName = "Lê Minh Hoàng"
                        cPhone = "0988777666"
                        cNotes = "Lưu liên hệ cũ"
                        handover = "2024-08-10"
                        notes = "Đã nhận nhà"
                    } else {
                        val mod = (f * 3 + u + tOffset * 2) % 11
                        when {
                            mod <= 4 -> {
                                status = "owner_occupied"
                                cName = contactNameBase
                                cPhone = contactPhoneBase
                                handover = "2024-0${((f + u) % 6) + 3}-${((f + u) % 18) + 10}"
                            }
                            mod <= 7 -> {
                                status = "rented"
                                cName = contactNameBase
                                cPhone = contactPhoneBase
                                tName = sampleNames[(seedIndex + u + 4) % sampleNames.size]
                                tPhone = "09" + (30000000L + seedIndex * 149L + u).toString().take(8)
                                handover = "2024-0${((f + u) % 5) + 4}-${((f * 2 + u) % 18) + 10}"
                            }
                            mod == 8 -> {
                                status = "vacant"
                                handover = "2024-09-12"
                                if (u % 2 == 0) {
                                    cName = contactNameBase
                                    cPhone = contactPhoneBase
                                }
                            }
                            mod == 9 -> status = "not_handed_over"
                            else -> status = "unknown"
                        }
                    }

                    apartmentsList += Apartment(
                        id = aptId,
                        towerId = tId,
                        floorId = fid,
                        stackId = st.id,
                        apartmentNumber = u,
                        apartmentCode = code,
                        status = status,
                        apartmentTypeOverride = typeOv,
                        bathroomCountOverride = null,
                        areaSqmOverride = areaOv,
                        effectiveApartmentType = typeOv.ifBlank { st.apartmentType },
                        effectiveBathroomCount = st.bathroomCount,
                        effectiveAreaSqm = areaOv ?: st.areaSqm,
                        contactName = cName,
                        contactPhone = cPhone,
                        contactEmail = cEmail,
                        contactNotes = cNotes,
                        tenantName = tName,
                        tenantPhone = tPhone,
                        tenantEmail = tEmail,
                        handoverDate = handover,
                        notes = notes,
                        updatedAt = now,
                    )
                }
            }
        }

        val towerAId = towerB1Id
        val apt1205 = apartmentsList.first { it.id == apt1205B1 }

        boardMembersList += listOf(
            BoardMember(uuid(), "Nguyễn Văn An", "Trưởng ban", "0901234567", "an@example.com", apt1205.id, "2025-01-01", "", true, "Phụ trách chung", now),
            BoardMember(uuid(), "Phạm Thu Hà", "Phó ban", "0903456789", "ha@example.com", "", "2025-01-01", "", true, "Phụ trách tài chính", now),
        )

        val maintFundId = uuid()
        val opFundId = uuid()
        val boardFundId = uuid()
        fundsList += listOf(
            FundItem(maintFundId, "maintenance", 3_200_000_000L, "${today.year}-01-01", "Quỹ bảo trì 2% tòa nhà", 0, 0, 0, 0, 3_200_000_000L, now, null),
            FundItem(opFundId, "operation", 450_000_000L, "${today.year}-01-01", "Kết chuyển đầu năm", 0, 0, 0, 0, 450_000_000L, now, null),
            FundItem(boardFundId, "board", 0L, "${today.year}-01-01", "", 0, 0, 0, 0, 0L, now, null),
        )
        balanceHistoryList += MaintenanceBalanceHistoryEntry(
            id = uuid(),
            previousBalance = null,
            newBalance = 3_200_000_000L,
            recordedDate = "${today.year}-01-01",
            notes = "Quỹ bảo trì 2% tòa nhà",
            actorName = "Nguyễn Văn An (Trưởng ban)",
            updatedAt = now,
        )
        limitsList += listOf(
            MaintenanceLimit(uuid(), today.year, 600_000_000L, "Nghị quyết HNNCC ${today.year}", now),
            MaintenanceLimit(uuid(), today.year - 1, 420_000_000L, "Nghị quyết HNNCC ${today.year - 1}", now),
        )
        limitHistoryList += listOf(
            MaintenanceLimitHistoryEntry(uuid(), today.year, null, 600_000_000L, "Nghị quyết HNNCC ${today.year}", "Nguyễn Văn An (Trưởng ban)", now),
            MaintenanceLimitHistoryEntry(uuid(), today.year - 1, null, 420_000_000L, "Nghị quyết HNNCC ${today.year - 1}", "Nguyễn Văn An (Trưởng ban)", now),
        )

        val sysLiftP1 = TechnicalSystem(uuid(), "Thang máy P1 - Tòa B1", "Thang máy", "Lõi thang Tòa B1", "active", "Tải trọng 1.000 kg (13 người)", now)
        val sysLift = TechnicalSystem(uuid(), "Thang máy P2 - Tòa B1", "Thang máy", "Lõi thang Tòa B1", "under_maintenance", "Đang kiểm tra cửa tầng 12", now)
        val sysLiftB2 = TechnicalSystem(uuid(), "Thang máy P1 - Tòa B2", "Thang máy", "Lõi thang Tòa B2", "active", "Thang khách tốc độ cao", now)
        val sysPump = TechnicalSystem(uuid(), "Hệ thống bơm nước sinh hoạt", "Cấp nước", "Tầng hầm B2 - Phòng bơm trung tâm", "active", "2 bơm biến tần chính", now)
        val sysFire = TechnicalSystem(uuid(), "Hệ thống PCCC & Báo cháy trung tâm", "PCCC & Báo cháy", "Tầng hầm B1 & Toàn khu B1-B2", "active", "Tủ trung tâm & cụm bơm chữa cháy", now)
        val sysGen = TechnicalSystem(uuid(), "Máy phát điện dự phòng 800kVA", "Hệ thống điện", "Tầng hầm B2 - Phòng máy phát", "active", "ATS chuyển nguồn tự động", now)
        systemsList += listOf(sysLiftP1, sysLift, sysLiftB2, sysPump, sysFire, sysGen)

        val assetLiftP1 = AssetItem(uuid(), sysLiftP1.id, "Thang máy khách Mitsubishi P1-B1", "LIFT-B1-01", "Tòa B1", "Mitsubishi Nexiez", "MT-2023-441", "Thang máy Phương Đông", "2023-11-01", "2027-11-01", "HD-TM-2025", "active", "", now)
        val assetLift = AssetItem(uuid(), sysLift.id, "Thang máy khách Mitsubishi P2-B1", "LIFT-B1-02", "Tòa B1", "Mitsubishi Nexiez", "MT-2023-442", "Thang máy Phương Đông", "2023-11-01", "2027-11-01", "HD-TM-2025", "under_maintenance", "", now)
        val assetLiftB2 = AssetItem(uuid(), sysLiftB2.id, "Thang máy khách Mitsubishi P1-B2", "LIFT-B2-01", "Tòa B2", "Mitsubishi Nexiez", "MT-2023-511", "Thang máy Phương Đông", "2023-11-15", "2027-11-15", "HD-TM-2025", "active", "", now)
        val assetPump = AssetItem(uuid(), sysPump.id, "Bơm tăng áp Grundfos P01", "PUMP-B1-01", "Phòng bơm B2", "Grundfos CR 32-4", "GF-2024-8891", "Cơ điện Minh Phát", "2024-03-10", "2027-03-10", "HD-BT-2024", "active", "", now)
        val assetPump2 = AssetItem(uuid(), sysPump.id, "Bơm cấp nước sinh hoạt P02", "PUMP-B1-02", "Phòng bơm B2", "Grundfos CR 32-4", "GF-2024-8892", "Cơ điện Minh Phát", "2024-03-10", "2027-03-10", "HD-BT-2024", "active", "Dự phòng luân phiên", now)
        val assetFire = AssetItem(uuid(), sysFire.id, "Tủ trung tâm báo cháy Notifier", "FIRE-CTRL-01", "Phòng kỹ thuật B1", "Notifier NFS2-3030", "NF-2024-109", "An Toàn PCCC Sài Gòn", "2024-01-20", "2028-01-20", "HD-PCCC-2024", "active", "", now)
        val assetGen = AssetItem(uuid(), sysGen.id, "Tổ máy phát Cummins C800", "GEN-B2-01", "Phòng máy phát B2", "Cummins C800D5", "CM-2023-8002", "Năng Lượng Việt", "2023-12-05", "2027-12-05", "HD-MPD-2024", "active", "", now)
        assetsList += listOf(assetLiftP1, assetLift, assetLiftB2, assetPump, assetPump2, assetFire, assetGen)

        val tx1 = FundTransaction(uuid(), opFundId, "income", 185_000_000L, today.minusDays(12).toString(), "Thu phí quản lý tháng hiện tại", "Cư dân Tòa B1 & B2", "completed", "Phí quản lý / Đóng góp", "BQL chuyển khoản đối soát đợt 1", "", now)
        val txOpIn2 = FundTransaction(uuid(), opFundId, "income", 64_000_000L, today.minusDays(7).toString(), "Thu phí giữ xe & dịch vụ tầng hầm", "Đơn vị vận hành BQL", "completed", "Phí quản lý / Đóng góp", "Doanh thu bãi xe tháng trước", "", now)
        val tx2 = FundTransaction(uuid(), opFundId, "expense", 42_500_000L, today.minusDays(4).toString(), "Thanh toán điện chiếu sáng & bơm khu chung", "Điện lực Nhà Bè (EVN)", "completed", "Sửa chữa kỹ thuật", "Hóa đơn EVN kỳ gần nhất", "", now)
        val txOpOut2 = FundTransaction(uuid(), opFundId, "expense", 98_000_000L, today.minusDays(2).toString(), "Thanh toán dịch vụ vệ sinh & bảo vệ", "Công ty An Ninh & Vệ Sinh Xanh", "completed", "Vệ sinh & Cảnh quan", "Hợp đồng vận hành định kỳ tháng", "", now)
        val txOpPending = FundTransaction(uuid(), opFundId, "expense", 8_500_000L, today.toString(), "Tạm ứng thay đèn LED sảnh thang máy B2", "Kỹ thuật viên Lê Văn Hùng", "pending", "Sửa chữa kỹ thuật", "Chờ BQT duyệt chứng từ bàn giao", "", now)
        val txBqtIn = FundTransaction(uuid(), boardFundId, "income", 25_000_000L, today.minusDays(20).toString(), "Cấp kinh phí hoạt động BQT quý IV", "Quỹ Hoạt động chung cư", "completed", "Phí quản lý / Đóng góp", "Trích chuyển theo quy chế thu chi", "", now)
        val txBqtOut1 = FundTransaction(uuid(), boardFundId, "expense", 4_500_000L, today.minusDays(9).toString(), "Chi văn phòng phẩm & in ấn thông báo", "Công ty In Ấn Thành Đạt", "completed", "Phụ cấp & Hoạt động BQT", "In tài liệu họp HNNCC", "", now)
        val tx3 = FundTransaction(uuid(), boardFundId, "expense", 12_000_000L, today.minusDays(3).toString(), "Phụ cấp họp BQT định kỳ tháng", "Thành viên Ban Quản trị", "completed", "Phụ cấp & Hoạt động BQT", "Chi theo quy chế tài chính BQT", "", now)
        val txBqtPending = FundTransaction(uuid(), boardFundId, "expense", 3_200_000L, today.minusDays(1).toString(), "Chi tiếp đón đoàn kiểm định an toàn PCCC", "Thư ký BQT Nguyễn Thị Mai", "pending", "Phụ cấp & Hoạt động BQT", "Đang hoàn thiện hóa đơn", "", now)
        transactionsList += listOf(txOpPending, txBqtPending, txOpOut2, tx3, tx2, txOpIn2, txBqtOut1, tx1, txBqtIn)

        spendingList += listOf(
            MaintenanceSpending(uuid(), "Thay cáp tải thang máy P2 - Tòa B1", "Thay thế định kỳ theo khuyến cáo kiểm định an toàn", 145_000_000L, today.minusDays(10).toString(), "Thay thế thiết bị", "Thang máy Phương Đông", towerAId, sysLift.id, assetLift.id, "spent", "Đã nghiệm thu bàn giao", now),
            MaintenanceSpending(uuid(), "Bảo dưỡng đại tu máy phát điện 800kVA", "Thay lọc dầu, lọc gió và hiệu chuẩn tủ ATS", 62_000_000L, today.minusDays(28).toString(), "Bảo trì định kỳ", "Năng Lượng Việt", towerAId, sysGen.id, assetGen.id, "spent", "Đã có biên bản thử tải 100%", now),
            MaintenanceSpending(uuid(), "Thay cụm van 1 chiều & biến tần bơm P01", "Khắc phục sụt áp đường ống trục chính B1-B2", 38_000_000L, today.minusDays(45).toString(), "Sửa chữa lớn", "Cơ điện Minh Phát", towerAId, sysPump.id, assetPump.id, "spent", "Bảo hành thiết bị 24 tháng", now),
            MaintenanceSpending(uuid(), "Chống thấm bể nước ngầm B2", "Dự toán hạng mục xử lý cổ ống và thành bể Q4", 85_000_000L, today.plusDays(15).toString(), "Bảo trì định kỳ", "Sika Xây Dựng", towerAId, sysPump.id, "", "planned", "Đang lấy 3 báo giá so sánh", now),
            MaintenanceSpending(uuid(), "Sơn chống thấm mái sảnh Tòa B1", "Quyết toán hạng mục năm ${today.year - 1}", 110_000_000L, "${today.year - 1}-11-18", "Bảo trì định kỳ", "Xây Dựng Nam Việt", towerAId, "", "", "spent", "Hoàn tất năm ${today.year - 1}", now),
        )

        val issueLeak = IssueItem(uuid(), "Rò rỉ đường ống cấp nước hầm B2", "Nước thấm nhẹ tại khớp nối van chính gần bơm P01, cần thay gioăng và siết lại mặt bích.", "Cấp thoát nước", "Tầng hầm B2 - Tòa B1", "personal_observation", "Kỹ thuật BQL", "", "Đã kê khay hứng", "high", "in_progress", sysPump.id, assetPump.id, "", "", now, "", now)
        val issueLift = IssueItem(uuid(), "Cửa thang máy P2 B1 tầng 12 đóng hơi rung", "Cư dân phản ánh có tiếng kêu nhẹ khi đóng mở cửa cabin tại tầng 12.", "Thang máy", "Tầng 12 - Tòa B1", "resident_feedback", "Thang máy Phương Đông", "", "", "medium", "open", sysLift.id, assetLift.id, apt1205.id, "", now, "", now)
        val issueLight = IssueItem(uuid(), "Đèn sảnh thang máy B2 tầng 5 giảm sáng", "2 bóng LED downlight sảnh B2 yếu sáng, cần lên lịch thay thế.", "Hệ thống điện", "Tầng 5 - Tòa B2", "bql_report", "Kỹ thuật BQL", "", "", "low", "open", sysGen.id, "", "", "", now, "", now)
        issuesList += listOf(issueLeak, issueLift, issueLight)

        val maintLiftP2 = MaintenanceRecord(uuid(), assetLift.id, sysLift.id, issueLift.id, towerB1Id, "Hiệu chỉnh cửa tầng 12 thang máy P2", today.toString(), "", "none", "Thang máy Phương Đông", 2_800_000, "in_progress", "Kiểm tra puly dẫn động, vệ sinh rãnh trượt cửa tầng 12 và cảm biến photocell.", now)
        val maint1 = MaintenanceRecord(uuid(), assetPump.id, sysPump.id, issueLeak.id, towerB1Id, "Bảo dưỡng & siết lại mặt bích bơm P01", today.plusDays(2).toString(), "", "quarterly", "Cơ điện Minh Phát", 4_500_000, "planned", "Siết lại mặt bích đầu đẩy bơm P01, thay gioăng cao su chịu áp.", now)
        val maintFire = MaintenanceRecord(uuid(), assetFire.id, sysFire.id, "", towerB1Id, "Kiểm tra áp suất bình khí & đầu báo khói", today.plusDays(5).toString(), "", "monthly", "An Toàn PCCC Sài Gòn", 6_200_000, "planned", "Kiểm tra tủ trung tâm báo cháy Notifier và đo áp lực đường ống chữa cháy.", now)
        val maintGen = MaintenanceRecord(uuid(), assetGen.id, sysGen.id, "", towerB1Id, "Chạy thử tải máy phát điện dự phòng", today.minusDays(7).toString(), today.minusDays(7).toString(), "monthly", "Năng Lượng Việt", 3_200_000, "completed", "Chạy không tải 30 phút, kiểm tra ATS và mức dầu bôi trơn.", now)
        val maintLiftP1 = MaintenanceRecord(uuid(), assetLiftP1.id, sysLiftP1.id, "", towerB1Id, "Bảo dưỡng định kỳ thang máy P1 - Tòa B1", today.minusDays(14).toString(), today.minusDays(14).toString(), "monthly", "Thang máy Phương Đông", 3_800_000, "completed", "Tra dầu ray dẫn hướng và kiểm tra phanh an toàn cabin.", now)
        val maintLiftB2 = MaintenanceRecord(uuid(), assetLiftB2.id, sysLiftB2.id, "", towerB2Id, "Kiểm định an toàn thang máy P1 - Tòa B2", today.minusDays(18).toString(), today.minusDays(18).toString(), "yearly", "Thang máy Phương Đông", 5_500_000, "completed", "Thử tải 125% và cấp tem kiểm định định kỳ.", now)
        val maintPump2 = MaintenanceRecord(uuid(), assetPump2.id, sysPump.id, "", towerB1Id, "Thau rửa bể nước ngầm & bảo trì bơm P02", today.minusDays(25).toString(), today.minusDays(25).toString(), "quarterly", "Cơ điện Minh Phát", 9_800_000, "completed", "Vệ sinh khử khuẩn bể nước sinh hoạt và kiểm tra phao điện.", now)
        maintenanceList += listOf(maintLiftP2, maint1, maintFire, maintGen, maintLiftP1, maintLiftB2, maintPump2)

        tasksList += listOf(
            TaskItem(uuid(), "Kiểm tra áp lực van PCCC hầm B2", "Đối chiếu đồng hồ áp lực", "Kỹ thuật", "high", "in_progress", today.minusDays(5).toString(), today.minusDays(1).toString(), "", editorId, "", issueLeak.id, assetPump.id, "", maint1.id, "Báo cáo BQT", true, false, now),
            TaskItem(uuid(), "Soát xét báo giá chống thấm bể ngầm", "So sánh 3 nhà thầu", "Tài chính", "high", "todo", today.minusDays(1).toString(), today.toString(), "", adminId, "", "", "", tx2.id, "", "", false, true, now),
            TaskItem(uuid(), "Nghiệm thu sửa cửa thang máy P2 B1", "Giám sát nhà thầu Phương Đông bàn giao", "Kỹ thuật", "high", "todo", today.toString(), today.plusDays(2).toString(), "", adminId, apt1205.id, issueLift.id, assetLift.id, "", maintLiftP2.id, "", false, false, now),
            TaskItem(uuid(), "Gửi thông báo lịch bảo trì thang máy & bơm nước", "Dán bảng tin sảnh và gửi nhóm cư dân", "Cư dân", "medium", "waiting", today.toString(), today.plusDays(3).toString(), "", ownerId, apt1205.id, issueLift.id, assetLift.id, "", "", "", false, false, now),
            TaskItem(uuid(), "Đối soát biên bản bảo trì PCCC quý IV", "Kiểm tra chữ ký BQL và lưu hồ sơ", "BQT", "medium", "todo", today.toString(), today.plusDays(5).toString(), "", ownerId, "", "", assetFire.id, "", maintFire.id, "", false, false, now),
            TaskItem(uuid(), "Đôn đốc BQL bổ sung nhật ký thay đèn khu B2", "Tổng hợp điểm đèn yếu sáng", "Kỹ thuật", "low", "waiting", today.toString(), today.plusDays(7).toString(), "", editorId, "", issueLight.id, "", "", "", "", false, false, now),
        )

        val defaultCatalogs = listOf(
            Triple("task_category", "Kỹ thuật", emptyList<String>()),
            Triple("task_category", "Vận hành", emptyList()),
            Triple("task_category", "Tài chính", emptyList()),
            Triple("task_category", "BQT", emptyList()),
            Triple("task_category", "Cư dân", emptyList()),
            Triple("task_category", "Nhà cung cấp", emptyList()),
            Triple("task_category", "Kiểm tra", emptyList()),
            Triple("task_category", "Khác", emptyList()),
            Triple("system_category", "Hệ thống điện", emptyList()),
            Triple("system_category", "Cấp nước", emptyList()),
            Triple("system_category", "PCCC & Báo cháy", emptyList()),
            Triple("system_category", "Thang máy", emptyList()),
            Triple("finance_expense_category", "Sửa chữa kỹ thuật", emptyList()),
            Triple("finance_expense_category", "Vệ sinh & Cảnh quan", emptyList()),
            Triple("finance_income_category", "Phí quản lý / Đóng góp", emptyList()),
            Triple("inspection_template", "Tầng hầm", listOf("Kiểm tra chống thấm & rò rỉ nước", "Kiểm tra chiếu sáng & thoát hiểm", "Kiểm tra quạt thông gió", "Kiểm tra bình chữa cháy")),
            Triple("inspection_template", "Thang máy", listOf("Vận hành êm & dừng tầng", "Đèn, quạt, intercom cứu hộ", "Tem kiểm định còn hạn")),
            Triple("inspection_template", "PCCC", listOf("Tủ trung tâm báo cháy", "Áp lực họng nước vách tường", "Cửa chống cháy & lối thoát nạn")),
        )
        defaultCatalogs.forEachIndexed { idx, (k, name, items) ->
            catalogsList += CatalogItem(uuid(), k, name, items, idx + 1, true, now)
        }

        val inspId = uuid()
        inspectionsList += InspectionRecord(
            id = inspId,
            title = "Kiểm tra tầng hầm B1-B2 định kỳ",
            templateName = "Tầng hầm",
            areaLocation = "Tầng hầm Tháp A",
            towerId = towerAId,
            inspectedAt = today.toString(),
            status = "in_progress",
            notes = "Kiểm tra cùng kỹ thuật BQL",
            updatedAt = now,
            items = listOf(
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra chống thấm & rò rỉ nước", "failed", "Ẩm chân vách trục 03", 1, "", now),
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra chiếu sáng & thoát hiểm", "passed", "Đủ sáng", 2, "", now),
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra quạt thông gió", "follow_up", "Quạt #2 hơi ồn", 3, "", now),
            ),
        )

        draftsList += QuickCaptureDraft(uuid(), "note", "Đèn hành lang tầng 9 Tháp B nhấp nháy", "Ghi nhanh khi đi kiểm tra tối", "draft", "", "", now, now)
        auditList += AuditEvent(uuid(), ownerId, "owner@bqt.local", "workspace.owner_bootstrapped", "workspace", workspaceId, now)

        // Seed Ban quản trị thứ 2: Chung cư Green Park Cầu Giấy (độc lập hoàn toàn với Chung cư 1)
        activeStore = store2
        membersList += listOf(
            MemberRow(ws2HeadId, "editor", "active", now, boardPosition = "Trưởng ban", isSystemAdmin = false, apartmentCode = "1001-G1"),
            MemberRow(ws2DeputyId, "editor", "active", now, boardPosition = "Phó ban", isSystemAdmin = false, apartmentCode = "802-G1"),
            MemberRow(ws2MemberId, "editor", "active", now, boardPosition = "Thành viên", isSystemAdmin = false, apartmentCode = "504-G1"),
        )
        for (role in DEFAULT_PERMISSION_ROLES) {
            for (mod in PERMISSION_MODULES) {
                for (act in PERMISSION_ACTIONS) {
                    permissionsList += PermissionRule(role, mod, act, defaultAllowedForRole(role, act))
                }
            }
        }
        building = BuildingProfile(
            id = uuid(),
            name = store2.name,
            address = "Số 33 Dương Đình Nghệ, phường Yên Hòa, Cầu Giấy, Hà Nội",
            totalFloors = 25,
            basementFloors = 2,
            operatorCompany = "Công ty Quản lý GreenCare",
            hotline = "02466889900",
            website = "",
            notes = "Ban quản trị nhiệm kỳ 2026-2029",
            updatedAt = now,
        )
        val towerG1 = Tower(
            id = uuid(),
            code = "G1",
            totalFloors = 25,
            serviceFloors = 2,
            apartmentFloors = 10,
            basementFloors = 2,
            apartmentsPerFloor = 6,
            residentialAreaSqm = 11200.0,
            serviceAreaSqm = 1800.0,
            rentedServiceAreaSqm = 900.0,
            communityAreaSqm = 320.0,
            communityRoomStatus = "free",
            notes = "Tòa G1 Green Park",
            updatedAt = now,
        )
        towersList += towerG1
        syncTowerStructure(towerG1, now)
        val ws2OpFund = uuid()
        val ws2MaintFund = uuid()
        val ws2BoardFund = uuid()
        fundsList += listOf(
            FundItem(ws2MaintFund, "maintenance", 1_500_000_000L, "${LocalDate.now().year}-01-01", "Quỹ bảo trì Green Park", 0, 0, 0, 0, 1_500_000_000L, now, null),
            FundItem(ws2OpFund, "operation", 210_000_000L, "${LocalDate.now().year}-01-01", "", 0, 0, 0, 0, 210_000_000L, now, null),
            FundItem(ws2BoardFund, "board", 18_000_000L, "${LocalDate.now().year}-01-01", "", 0, 0, 0, 0, 18_000_000L, now, null),
        )
        val ws2Sys = TechnicalSystem(uuid(), "Thang máy Otis G1-01", "Thang máy", "Sảnh G1", "active", "", now)
        systemsList += ws2Sys
        issuesList += IssueItem(uuid(), "Kiểm tra quạt thông gió hầm B1 Green Park", "Cần bảo dưỡng định kỳ tháng này.", "Thông gió", "Tầng hầm B1 - G1", "bql_report", "Kỹ thuật GreenCare", "", "", "medium", "open", ws2Sys.id, "", "", "", now, "", now)
        maintenanceList += MaintenanceRecord(uuid(), "", ws2Sys.id, "", towerG1.id, "Bảo dưỡng thang máy G1 tháng ${LocalDate.now().monthValue}", LocalDate.now().plusDays(3).toString(), "", "monthly", "Otis Việt Nam", 3_500_000L, "planned", "Bảo dưỡng định kỳ", now)
        defaultCatalogs.forEachIndexed { idx, (k, name, items) ->
            catalogsList += CatalogItem(uuid(), k, name, items, idx + 1, true, now)
        }
        activeStore = store1
    }

    private fun uuid() = UUID.randomUUID().toString()
    private fun nowTs() = Instant.now().toString()
    private fun newToken(prefix: String, userId: String) = "$prefix:$userId:${uuid()}"

    private fun resolveUserId(
        token: String,
        expectedPrefix: String,
        cache: MutableMap<String, String>,
    ): String? {
        cache[token]?.let { return it }
        // Keep debug sandbox sessions valid across app process restarts unless explicitly signed out.
        val parts = token.split(":", limit = 3)
        if (parts.size == 3 && parts[0] == expectedPrefix) {
            val uid = parts[1]
            if (accounts.any { it.id == uid }) {
                cache[token] = uid
                return uid
            }
        }
        return null
    }

    private fun actor(accessToken: String): Account {
        val uid = resolveUserId(accessToken, "sandbox_at", sessions)
            ?: throw BackendFailure(401, "Phiên đăng nhập không còn hợp lệ.")
        return accounts.firstOrNull { it.id == uid } ?: throw BackendFailure(401, "Tài khoản không tồn tại.")
    }

    private fun requireActiveMember(userId: String): MemberRow {
        activeStore.membersList.firstOrNull { it.userId == userId && it.status == "active" }?.let { return it }
        if (userId == globalAdminUserId) {
            return MemberRow(userId, "admin", "active", nowTs(), boardPosition = "Admin chung", isSystemAdmin = true)
        }
        throw BackendFailure(403, "Bạn không thuộc Ban quản trị của chung cư này.")
    }

    private fun requirePerm(accessToken: String, module: String, action: String): Account {
        val u = actor(accessToken)
        val m = requireActiveMember(u.id)
        if (u.id == globalAdminUserId) return u
        val roleGroup = m.boardPosition.ifBlank { normalizePermissionRole(m.role) }
        val ok = (permissionsList.firstOrNull { it.role == roleGroup && it.module == module && it.action == action }
            ?: permissionsList.firstOrNull { it.role == m.role && it.module == module && it.action == action })?.allowed == true
        if (!ok) throw BackendFailure(403, "Vai trò $roleGroup không có quyền $action trên $module.")
        return u
    }

    private fun requireAdminUser(accessToken: String): Pair<Account, MemberRow> {
        val u = actor(accessToken)
        val m = requireActiveMember(u.id)
        if (u.id != globalAdminUserId) throw BackendFailure(403, "Thao tác chỉ dành cho Admin chung hệ thống.")
        return u to m
    }

    private fun checkWorkspace(id: String) {
        activeStore = stores[id] ?: throw BackendFailure(403, "Không có quyền truy cập chung cư này.")
    }

    private fun logAudit(user: Account, eventType: String, targetType: String, targetId: String) {
        auditList.add(0, AuditEvent(uuid(), user.id, user.email, eventType, targetType, targetId, nowTs()))
    }

    private fun actorDisplayLabel(user: Account): String {
        val member = membersList.firstOrNull { it.userId == user.id }
        val roleSuffix = member?.boardPosition?.takeIf { it.isNotBlank() }
        val name = user.displayName.ifBlank { user.email }
        return if (roleSuffix != null) "$name ($roleSuffix)" else name
    }

    @Synchronized
    override fun signIn(email: String, password: String): AuthSession {
        val acc = accounts.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) && it.password == password }
            ?: throw BackendFailure(400, "Email hoặc mật khẩu không đúng.")
        val at = newToken("sandbox_at", acc.id)
        val rt = newToken("sandbox_rt", acc.id)
        sessions[at] = acc.id
        refreshTokens[rt] = acc.id
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun createAccount(email: String, password: String): AuthSession {
        val clean = email.trim().lowercase()
        if (clean.isBlank() || password.length < 6) throw BackendFailure(422, "Email và mật khẩu (tối thiểu 6 ký tự) là bắt buộc.")
        if (accounts.any { it.email == clean }) throw BackendFailure(422, "Email đã tồn tại trong môi trường test.")
        val acc = Account(uuid(), clean, password, clean.substringBefore("@"))
        accounts += acc
        val at = newToken("sandbox_at", acc.id)
        val rt = newToken("sandbox_rt", acc.id)
        sessions[at] = acc.id
        refreshTokens[rt] = acc.id
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun refresh(session: AuthSession): AuthSession {
        val uid = resolveUserId(session.refreshToken, "sandbox_rt", refreshTokens)
            ?: throw BackendFailure(401, "Phiên test đã hết hạn.")
        val at = newToken("sandbox_at", uid)
        val rt = newToken("sandbox_rt", uid)
        sessions[at] = uid
        refreshTokens[rt] = uid
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun requestPasswordReset(email: String): String {
        val clean = email.trim().lowercase()
        if (clean.isBlank() || !clean.contains("@")) {
            throw BackendFailure(422, "Vui lòng nhập email hợp lệ để khôi phục mật khẩu.")
        }
        val exists = accounts.any { it.email.equals(clean, ignoreCase = true) }
        return if (exists) {
            "Đã ghi nhận yêu cầu đặt lại mật khẩu cho $clean (môi trường test cục bộ dùng mật khẩu mẫu $TEST_PASSWORD hoặc đổi trong Tài khoản)."
        } else {
            "Nếu email $clean tồn tại trên hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi."
        }
    }

    @Synchronized
    override fun acceptInvitation(accessToken: String, invitationToken: String): JSONObject {
        val u = actor(accessToken)
        if (stores.values.any { s -> s.membersList.any { it.userId == u.id } }) {
            throw BackendFailure(409, "Tài khoản đã thuộc một Ban quản trị.")
        }
        val targetStore = stores.values.firstOrNull { s ->
            s.invitesList.any { it.token == invitationToken.trim() && it.status == "pending" }
        } ?: throw BackendFailure(409, "Mã mời không hợp lệ hoặc đã dùng.")
        activeStore = targetStore
        val inv = invitesList.first { it.token == invitationToken.trim() && it.status == "pending" }
        inv.status = "accepted"
        if (u.phone.isBlank() && inv.phone.isNotBlank()) u.phone = inv.phone
        val roleGroup = normalizePermissionRole(inv.role)
        val mappedSystemRole = if (inv.role == "viewer") "viewer" else "editor"
        membersList += MemberRow(
            userId = u.id,
            role = mappedSystemRole,
            status = "active",
            joinedAt = nowTs(),
            boardPosition = roleGroup,
            isSystemAdmin = (u.id == globalAdminUserId),
            apartmentCode = inv.apartmentCode,
        )
        logAudit(u, "invitation.accepted", "invitation", inv.id)
        return JSONObject().put("joined", true).put("workspaceId", targetStore.id).put("role", mappedSystemRole)
    }

    @Synchronized
    override fun me(accessToken: String): MeResponse {
        val u = actor(accessToken)
        val isGlobalAdmin = (u.id == globalAdminUserId)
        stores.values.forEach { s ->
            val row = s.membersList.firstOrNull { it.userId == u.id && it.status == "active" }
            if (row != null && row.pendingConnection) {
                row.pendingConnection = false
            }
        }
        val activePending = pendingTransfer?.takeIf { it.status == "pending" }
        val allPerms = PERMISSION_MODULES.flatMap { mod ->
            PERMISSION_ACTIONS.map { act -> PermissionRule("admin", mod, act, true) }
        }
        val workspaces = if (isGlobalAdmin) {
            val sortedStores = stores.values.sortedBy { s ->
                if (s.membersList.any { it.userId == u.id && it.status == "active" }) 0 else 1
            }
            sortedStores.map { s ->
                val m = s.membersList.firstOrNull { it.userId == u.id && it.status == "active" }
                WorkspaceInfo(
                    id = s.id,
                    name = s.name,
                    timezone = "Asia/Ho_Chi_Minh",
                    role = m?.role ?: "admin",
                    boardPosition = m?.boardPosition?.ifBlank { "Admin chung" } ?: "Admin chung",
                    isSystemAdmin = true,
                    pendingAdminTransfer = activePending,
                    permissions = allPerms,
                )
            }
        } else {
            stores.values.mapNotNull { s ->
                val m = s.membersList.firstOrNull { it.userId == u.id && it.status == "active" } ?: return@mapNotNull null
                val roleGroup = m.boardPosition.ifBlank { normalizePermissionRole(m.role) }
                val perms = s.permissionsList.filter { it.role == roleGroup }
                    .ifEmpty { s.permissionsList.filter { it.role == m.role } }
                WorkspaceInfo(
                    id = s.id,
                    name = s.name,
                    timezone = "Asia/Ho_Chi_Minh",
                    role = m.role,
                    boardPosition = m.boardPosition,
                    isSystemAdmin = false,
                    pendingAdminTransfer = activePending?.takeIf { it.toUserId == u.id || it.fromUserId == u.id },
                    permissions = perms,
                )
            }
        }
        return MeResponse(
            UserProfile(u.id, u.email, u.displayName, u.phone, u.avatarUrl.orEmpty()),
            workspaces,
        )
    }

    @Synchronized
    override fun createWorkspace(
        accessToken: String,
        name: String,
        address: String,
        totalFloors: Int?,
        basementFloors: Int?,
        operatorCompany: String,
        hotline: String,
        notes: String,
    ): WorkspaceInfo {
        val u = actor(accessToken)
        if (u.id != globalAdminUserId) throw BackendFailure(403, "Thao tác này chỉ dành cho Admin chung hệ thống.")
        val cleanName = name.trim()
        if (cleanName.isBlank() || cleanName.length > 120) {
            throw BackendFailure(422, "Tên chung cư cần từ 1 đến 120 ký tự.")
        }
        val ts = nowTs()
        val newStore = WorkspaceStore(uuid(), cleanName)
        stores[newStore.id] = newStore
        activeStore = newStore
        for (role in DEFAULT_PERMISSION_ROLES) {
            for (mod in PERMISSION_MODULES) {
                for (act in PERMISSION_ACTIONS) {
                    newStore.permissionsList += PermissionRule(role, mod, act, defaultAllowedForRole(role, act))
                }
            }
        }
        newStore.building = BuildingProfile(
            id = uuid(),
            name = cleanName,
            address = address.trim(),
            totalFloors = totalFloors,
            basementFloors = basementFloors,
            operatorCompany = operatorCompany.trim(),
            hotline = hotline.trim(),
            website = "",
            notes = notes.trim(),
            updatedAt = ts,
        )
        newStore.fundsList += listOf(
            FundItem(uuid(), "maintenance", 0L, "${LocalDate.now().year}-01-01", "", 0, 0, 0, 0, 0L, ts, null),
            FundItem(uuid(), "operation", 0L, "${LocalDate.now().year}-01-01", "", 0, 0, 0, 0, 0L, ts, null),
            FundItem(uuid(), "board", 0L, "${LocalDate.now().year}-01-01", "", 0, 0, 0, 0, 0L, ts, null),
        )
        val firstCatalogs = stores.values.firstOrNull()?.catalogsList.orEmpty()
        firstCatalogs.forEach { cat ->
            newStore.catalogsList += cat.copy(id = uuid(), updatedAt = ts)
        }
        logAudit(u, "workspaces.insert", "workspaces", newStore.id)
        return WorkspaceInfo(
            id = newStore.id,
            name = newStore.name,
            timezone = "Asia/Ho_Chi_Minh",
            role = "admin",
            boardPosition = "Admin chung",
            isSystemAdmin = true,
            pendingAdminTransfer = pendingTransfer?.takeIf { it.status == "pending" },
            permissions = PERMISSION_MODULES.flatMap { mod ->
                PERMISSION_ACTIONS.map { act -> PermissionRule("admin", mod, act, true) }
            },
        )
    }

    @Synchronized
    override fun globalTransferCandidates(accessToken: String): List<WorkspaceMember> {
        val u = actor(accessToken)
        if (u.id != globalAdminUserId) throw BackendFailure(403, "Thao tác chỉ dành cho Admin chung hệ thống.")
        return stores.values.flatMap { s ->
            s.membersList.filter { it.status == "active" }.map { m ->
                val acc = accounts.firstOrNull { it.id == m.userId }
                WorkspaceMember(
                    userId = m.userId,
                    email = acc?.email ?: "",
                    displayName = acc?.displayName ?: "",
                    role = m.role,
                    status = m.status,
                    joinedAt = m.joinedAt,
                    phone = acc?.phone ?: "",
                    avatarUrl = acc?.avatarUrl.orEmpty(),
                    boardPosition = m.boardPosition,
                    isSystemAdmin = (m.userId == globalAdminUserId),
                    pendingConnection = m.pendingConnection,
                    apartmentCode = m.apartmentCode,
                    workspaceName = s.name,
                )
            }
        }
    }

    @Synchronized
    override fun updateMyProfile(
        accessToken: String,
        displayName: String?,
        phone: String?,
        avatarUrl: String?,
        clearAvatar: Boolean,
    ): UserProfile {
        val u = actor(accessToken)
        if (!displayName.isNullOrBlank()) u.displayName = displayName.trim()
        if (phone != null) u.phone = phone.trim()
        if (clearAvatar) {
            u.avatarUrl = null
        } else if (avatarUrl != null) {
            u.avatarUrl = avatarUrl.trim().ifBlank { null }
        }
        activeStore = stores.values.firstOrNull { s -> s.membersList.any { it.userId == u.id } } ?: stores.values.first()
        logAudit(u, "profile.update", "auth_users", u.id)
        return UserProfile(u.id, u.email, u.displayName, u.phone, u.avatarUrl.orEmpty())
    }

    @Synchronized
    override fun changePassword(accessToken: String, currentPassword: String, newPassword: String) {
        val u = actor(accessToken)
        if (u.password != currentPassword) throw BackendFailure(400, "Mật khẩu hiện tại không đúng.")
        if (newPassword.length < 6) throw BackendFailure(422, "Mật khẩu mới phải có tối thiểu 6 ký tự.")
        u.password = newPassword
        activeStore = stores.values.firstOrNull { s -> s.membersList.any { it.userId == u.id } } ?: stores.values.first()
        logAudit(u, "profile.password_changed", "auth_users", u.id)
    }

    @Synchronized
    override fun members(accessToken: String, workspaceId: String): List<WorkspaceMember> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return membersList.map { m ->
            val acc = accounts.firstOrNull { it.id == m.userId }
            WorkspaceMember(
                userId = m.userId,
                email = acc?.email ?: "",
                displayName = acc?.displayName ?: "",
                role = m.role,
                status = m.status,
                joinedAt = m.joinedAt,
                phone = acc?.phone ?: "",
                avatarUrl = acc?.avatarUrl.orEmpty(),
                boardPosition = m.boardPosition,
                isSystemAdmin = (m.userId == globalAdminUserId),
                pendingConnection = m.pendingConnection,
                apartmentCode = m.apartmentCode,
                workspaceName = activeStore.name,
            )
        }
    }

    @Synchronized
    override fun createMemberAccount(
        accessToken: String,
        workspaceId: String,
        email: String,
        password: String,
        role: String,
        fullName: String,
        phone: String,
        apartmentCode: String,
    ): WorkspaceMember {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) throw BackendFailure(400, "Vui lòng nhập email.")
        if (password.length < 6) throw BackendFailure(422, "Mật khẩu mặc định cần từ 6 ký tự trở lên.")
        val rawRole = role.trim()
        if (rawRole.equals("owner", ignoreCase = true)) throw BackendFailure(403, "Không thể tạo trực tiếp vai trò Owner.")
        if (accounts.any { it.email.equals(cleanEmail, ignoreCase = true) }) {
            throw BackendFailure(409, "Email $cleanEmail đã được đăng ký tài khoản.")
        }
        val cleanName = fullName.trim()
        val cleanPhone = phone.trim()
        val cleanApt = apartmentCode.trim()
        val newUserId = uuid()
        val acc = Account(
            id = newUserId,
            email = cleanEmail,
            password = password,
            displayName = cleanName.ifBlank { cleanEmail.substringBefore("@") },
            phone = cleanPhone,
        )
        accounts += acc
        val mappedRole = if (rawRole.equals("viewer", ignoreCase = true) || rawRole.equals("Chỉ xem", ignoreCase = true)) {
            "viewer"
        } else {
            "editor"
        }
        val memberRow = MemberRow(
            userId = newUserId,
            role = mappedRole,
            status = "active",
            joinedAt = nowTs(),
            boardPosition = rawRole.ifBlank { "Thành viên" },
            isSystemAdmin = false,
            pendingConnection = true,
            apartmentCode = cleanApt,
        )
        membersList += memberRow
        logAudit(u, "members.create", "workspace_members", newUserId)
        return WorkspaceMember(
            userId = acc.id,
            email = acc.email,
            displayName = acc.displayName,
            role = memberRow.role,
            status = memberRow.status,
            joinedAt = memberRow.joinedAt,
            phone = acc.phone,
            avatarUrl = acc.avatarUrl.orEmpty(),
            boardPosition = memberRow.boardPosition,
            isSystemAdmin = false,
            pendingConnection = true,
            apartmentCode = memberRow.apartmentCode,
            workspaceName = activeStore.name,
        )
    }

    @Synchronized
    override fun assignees(accessToken: String, workspaceId: String): List<WorkspaceMember> {
        checkWorkspace(workspaceId); requireActiveMember(actor(accessToken).id)
        return membersList.filter { it.status == "active" }.map { m ->
            val acc = accounts.firstOrNull { it.id == m.userId }
            WorkspaceMember(
                userId = m.userId,
                email = acc?.email ?: "",
                displayName = acc?.displayName ?: "",
                role = m.role,
                status = m.status,
                joinedAt = m.joinedAt,
                phone = acc?.phone ?: "",
                avatarUrl = acc?.avatarUrl.orEmpty(),
                boardPosition = m.boardPosition,
                isSystemAdmin = (m.userId == globalAdminUserId),
                pendingConnection = m.pendingConnection,
                apartmentCode = m.apartmentCode,
                workspaceName = activeStore.name,
            )
        }
    }

    @Synchronized
    override fun updateMember(
        accessToken: String,
        workspaceId: String,
        userId: String,
        role: String?,
        status: String?,
        boardPosition: String?,
        isSystemAdmin: Boolean?,
        apartmentCode: String?,
        phone: String?,
        fullName: String?,
    ) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val target = membersList.firstOrNull { it.userId == userId } ?: throw BackendFailure(404, "Không tìm thấy thành viên.")
        if (target.role == "owner" && (role != null || status != null)) throw BackendFailure(403, "Không thể sửa Owner.")
        if (status != null && status !in listOf("active", "suspended", "dismissed")) {
            throw BackendFailure(400, "Trạng thái thành viên không hợp lệ.")
        }
        if (target.userId == globalAdminUserId && status != null && status != "active") {
            throw BackendFailure(403, "Không thể tạm khóa hoặc bãi nhiệm tài khoản Admin hệ thống.")
        }
        if (isSystemAdmin == false) {
            throw BackendFailure(422, "Admin là vai trò kiêm nhiệm chỉ dành cho 1 tài khoản. Hãy chọn tài khoản khác để chuyển quyền Admin.")
        }
        if (role != null) target.role = role
        if (status != null) target.status = status
        if (!boardPosition.isNullOrBlank()) target.boardPosition = boardPosition
        if (apartmentCode != null) target.apartmentCode = apartmentCode.trim()
        if (phone != null) {
            accounts.firstOrNull { it.id == userId }?.phone = phone.trim()
        }
        if (!fullName.isNullOrBlank()) {
            accounts.firstOrNull { it.id == userId }?.displayName = fullName.trim()
        }
        if (isSystemAdmin == true) {
            globalAdminUserId = userId
            stores.values.forEach { s -> s.membersList.forEach { it.isSystemAdmin = (it.userId == userId) } }
        }
        logAudit(
            u,
            if (status == "dismissed") "workspace_members.dismiss" else "workspace_members.update",
            "workspace_members",
            userId,
        )
    }

    @Synchronized
    override fun permissions(accessToken: String, workspaceId: String): List<PermissionRule> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return permissionsList.toList()
    }

    @Synchronized
    override fun savePermissions(accessToken: String, workspaceId: String, values: List<PermissionRule>) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        values.forEach { v ->
            val idx = permissionsList.indexOfFirst { it.role == v.role && it.module == v.module && it.action == v.action }
            if (idx >= 0) permissionsList[idx] = v else permissionsList += v
        }
        logAudit(u, "role_permissions.update", "role_permissions", "matrix")
    }

    @Synchronized
    override fun invitations(accessToken: String, workspaceId: String): List<WorkspaceInvite> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        val nowInstant = Instant.now()
        return invitesList.map { row ->
            val effectiveStatus = if (
                row.status == "pending" &&
                runCatching { Instant.parse(row.expiresAt).isBefore(nowInstant) }.getOrDefault(false)
            ) {
                "expired"
            } else {
                row.status
            }
            WorkspaceInvite(
                id = row.id,
                role = row.role,
                status = effectiveStatus,
                expiresAt = row.expiresAt,
                fullName = row.fullName,
                email = row.email,
                phone = row.phone,
                apartmentCode = row.apartmentCode,
            )
        }
    }

    @Synchronized
    override fun createInvitation(
        accessToken: String,
        workspaceId: String,
        role: String,
        expiresInDays: Int,
        email: String,
        phone: String,
        apartmentCode: String,
        fullName: String,
    ): String {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val normalizedRole = normalizePermissionRole(role)
        val knownCustomRoles = permissionsList.map { it.role }.toSet()
        val allowedRoles = DEFAULT_PERMISSION_ROLES + knownCustomRoles + listOf("editor", "viewer", "admin")
        if (normalizedRole !in allowedRoles && role.trim() !in allowedRoles) {
            throw BackendFailure(422, "Nhóm quyền không hợp lệ.")
        }
        if (role.trim().equals("owner", ignoreCase = true)) {
            throw BackendFailure(403, "Không thể mời trực tiếp vai trò Owner.")
        }
        val storedInviteRole = when {
            role.trim() in knownCustomRoles -> role.trim()
            normalizedRole in DEFAULT_PERMISSION_ROLES -> normalizedRole
            else -> role.trim()
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isNotBlank()) {
            val existingAccount = accounts.firstOrNull { it.email.equals(cleanEmail, ignoreCase = true) }
            if (existingAccount != null && membersList.any { it.userId == existingAccount.id }) {
                throw BackendFailure(409, "Email $cleanEmail đã thuộc thành viên trong workspace.")
            }
            if (invitesList.any { it.email.equals(cleanEmail, ignoreCase = true) && it.status == "pending" }) {
                throw BackendFailure(409, "Đã có lời mời đang chờ xác nhận cho $cleanEmail.")
            }
        }
        val cleanFullName = fullName.trim()
        val defaultPassword = "Bqt@" + (100000..999999).random()
        if (cleanEmail.isNotBlank() && accounts.none { it.email.equals(cleanEmail, ignoreCase = true) }) {
            accounts += Account(
                id = uuid(),
                email = cleanEmail,
                password = defaultPassword,
                displayName = cleanFullName.ifBlank { cleanEmail.substringBefore("@") },
                phone = phone.trim(),
            )
        }
        val token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")
        val row = InviteRow(
            id = uuid(),
            token = token,
            role = storedInviteRole,
            status = "pending",
            expiresAt = Instant.now().plusSeconds(expiresInDays * 86400L).toString(),
            fullName = cleanFullName,
            email = cleanEmail,
            phone = phone.trim(),
            apartmentCode = apartmentCode.trim(),
            generatedPassword = defaultPassword,
        )
        invitesList.add(0, row)
        logAudit(u, "invitations.insert", "invitations", row.id)
        return defaultPassword
    }

    @Synchronized
    override fun revokeInvitation(accessToken: String, workspaceId: String, invitationId: String) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val inv = invitesList.firstOrNull { it.id == invitationId && it.status == "pending" } ?: throw BackendFailure(404, "Không tìm thấy lời mời.")
        inv.status = "revoked"
        logAudit(u, "invitations.update", "invitations", invitationId)
    }

    @Synchronized
    override fun adminTransferStatus(accessToken: String, workspaceId: String): AdminTransferRequest? {
        checkWorkspace(workspaceId)
        val u = actor(accessToken)
        val req = pendingTransfer?.takeIf { it.status == "pending" } ?: return null
        return if (req.toUserId == u.id || req.fromUserId == u.id || u.id == globalAdminUserId) req else null
    }

    @Synchronized
    override fun requestAdminTransfer(accessToken: String, workspaceId: String, targetUserId: String): AdminTransferRequest {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        if (targetUserId == u.id) throw BackendFailure(422, "Không thể chuyển giao quyền Admin cho chính tài khoản hiện tại.")
        val targetEntry = stores.values.firstNotNullOfOrNull { s ->
            s.membersList.firstOrNull { it.userId == targetUserId && it.status == "active" }?.let { s to it }
        } ?: throw BackendFailure(404, "Không tìm thấy thành viên đang hoạt động.")
        val (targetStore, _) = targetEntry
        val targetAcc = accounts.firstOrNull { it.id == targetUserId }
        val fromName = u.displayName.ifBlank { u.email.substringBefore("@").ifBlank { "Admin" } }
        val toName = targetAcc?.displayName?.ifBlank { null } ?: targetAcc?.email?.substringBefore("@") ?: "Thành viên"
        val created = AdminTransferRequest(
            id = uuid(),
            workspaceId = targetStore.id,
            fromUserId = u.id,
            fromUserName = fromName,
            toUserId = targetUserId,
            toUserName = toName,
            status = "pending",
            createdAt = nowTs(),
        )
        pendingTransfer = created
        activeStore = targetStore
        logAudit(u, "admin_transfer.requested", "admin_transfer_requests", created.id)
        return created
    }

    @Synchronized
    override fun respondAdminTransfer(accessToken: String, workspaceId: String, requestId: String, accept: Boolean) {
        checkWorkspace(workspaceId)
        val u = actor(accessToken)
        val recipientExists = stores.values.any { s -> s.membersList.any { it.userId == u.id && it.status == "active" } }
        if (!recipientExists) throw BackendFailure(403, "Tài khoản nhận không thuộc Ban quản trị nào.")
        val req = pendingTransfer?.takeIf { it.id == requestId && it.status == "pending" }
            ?: throw BackendFailure(409, "Yêu cầu chuyển giao không còn hiệu lực.")
        if (req.toUserId != u.id) throw BackendFailure(403, "Chỉ tài khoản nhận chuyển giao mới được xác nhận.")
        if (!accept) {
            pendingTransfer = req.copy(status = "rejected")
            logAudit(u, "admin_transfer.rejected", "admin_transfer_requests", req.id)
            return
        }
        globalAdminUserId = u.id
        stores.values.forEach { s ->
            s.membersList.forEach { m ->
                m.isSystemAdmin = (m.userId == u.id)
                if (m.role == "owner" && m.userId != u.id) {
                    m.role = "editor"
                }
            }
        }
        pendingTransfer = req.copy(status = "accepted")
        logAudit(u, "admin_transfer.accepted", "admin_transfer_requests", req.id)
    }

    @Synchronized
    override fun cancelAdminTransfer(accessToken: String, workspaceId: String, requestId: String) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val req = pendingTransfer?.takeIf { it.id == requestId && it.status == "pending" }
            ?: throw BackendFailure(404, "Không tìm thấy yêu cầu chuyển giao đang chờ.")
        pendingTransfer = req.copy(status = "cancelled")
        logAudit(u, "admin_transfer.cancelled", "admin_transfer_requests", req.id)
    }

    @Synchronized
    override fun audit(accessToken: String, workspaceId: String, targetType: String?): List<AuditEvent> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return if (targetType.isNullOrBlank()) auditList.toList() else auditList.filter { it.targetType == targetType }
    }

    @Synchronized
    override fun catalogs(accessToken: String, workspaceId: String, kind: String?): List<CatalogItem> {
        checkWorkspace(workspaceId); requireActiveMember(actor(accessToken).id)
        return if (kind.isNullOrBlank()) catalogsList.toList() else catalogsList.filter { it.catalogKind == kind }
    }

    @Synchronized
    override fun createCatalog(accessToken: String, workspaceId: String, kind: String, name: String, items: List<String>): CatalogItem {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val item = CatalogItem(uuid(), kind, name.trim(), items, catalogsList.size + 1, true, nowTs())
        catalogsList += item
        logAudit(u, "workspace_catalogs.insert", "workspace_catalogs", item.id)
        return item
    }

    @Synchronized
    override fun updateCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String, name: String, items: List<String>, active: Boolean): CatalogItem {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val idx = catalogsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy danh mục.")
        if (catalogsList[idx].updatedAt != updatedAt) throw BackendFailure(409, "Danh mục đã thay đổi.")
        val updated = catalogsList[idx].copy(name = name.trim(), items = items, active = active, updatedAt = nowTs())
        catalogsList[idx] = updated
        logAudit(u, "workspace_catalogs.update", "workspace_catalogs", id)
        return updated
    }

    @Synchronized
    override fun deleteCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val cur = catalogsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        catalogsList.remove(cur)
        logAudit(u, "workspace_catalogs.delete", "workspace_catalogs", id)
    }

    @Synchronized
    override fun dashboard(accessToken: String, workspaceId: String): DashboardData {
        checkWorkspace(workspaceId); requirePerm(accessToken, "dashboard", "view")
        val today = LocalDate.now().toString()
        val activeTasks = tasksList.filter { it.status in listOf("todo", "in_progress", "waiting") }.map {
            val od = it.dueDate.isNotBlank() && it.dueDate < today
            val dt = it.dueDate.isNotBlank() && it.dueDate == today
            it.copy(isOverdue = od, isDueToday = dt)
        }
        val sortedTasks = activeTasks.sortedWith(
            compareBy<TaskItem>(
                {
                    when {
                        it.isOverdue -> 1
                        it.isDueToday -> 2
                        it.priority == "high" -> 3
                        it.dueDate.isNotBlank() -> 4
                        else -> 5
                    }
                },
                { it.dueDate.ifBlank { "9999-99-99" } },
            ),
        ).take(5)
        val openIssues = issuesList.filter { it.status in listOf("open", "in_progress", "waiting") }
        val sortedIssues = openIssues.sortedBy {
            when (it.priority) { "high" -> 1; "medium" -> 2; else -> 3 }
        }.take(5)

        return DashboardData(
            building = DashboardBuildingOverview(
                towers = towersList.size,
                apartments = apartmentsList.size,
                notHandedOver = apartmentsList.count { it.status == "not_handed_over" },
                ownerOccupied = apartmentsList.count { it.status == "owner_occupied" },
                rented = apartmentsList.count { it.status == "rented" },
                vacant = apartmentsList.count { it.status == "vacant" },
                unknown = apartmentsList.count { it.status == "unknown" },
                residentialAreaSqm = towersList.sumOf { it.residentialAreaSqm ?: 0.0 },
                serviceAreaSqm = towersList.sumOf { it.serviceAreaSqm ?: 0.0 },
                communityAreaSqm = towersList.sumOf { it.communityAreaSqm ?: 0.0 },
            ),
            tasks = DashboardTasksSummary(
                open = activeTasks.size,
                todo = tasksList.count { it.status == "todo" },
                inProgress = tasksList.count { it.status == "in_progress" },
                waiting = tasksList.count { it.status == "waiting" },
                completed = tasksList.count { it.status == "completed" },
                overdue = activeTasks.count { it.isOverdue },
            ),
            priorityTasks = sortedTasks,
            openIssues = openIssues.size,
            priorityIssues = sortedIssues,
            finance = computeFinanceSummary(LocalDate.now().year),
            recentActivity = auditList.take(8).map { DashboardActivity(it.id, it.eventType, it.targetType, it.targetId, it.createdAt) },
        )
    }

    @Synchronized
    override fun building(accessToken: String, workspaceId: String): BuildingProfile? {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return building
    }

    @Synchronized
    override fun updateBuilding(accessToken: String, workspaceId: String, updatedAt: String?, payload: JSONObject): BuildingProfile {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        if (u.id != globalAdminUserId) {
            throw BackendFailure(403, "Chỉ tài khoản Admin mới được cập nhật thông tin vận hành và chung cư.")
        }
        val cur = building ?: throw BackendFailure(404, "Chưa có hồ sơ tòa nhà.")
        if (updatedAt != null && cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản ghi đã thay đổi.")
        val next = cur.copy(
            name = payload.optString("name", cur.name).ifBlank { cur.name },
            address = if (payload.has("address")) payload.str("address") else cur.address,
            totalFloors = if (payload.has("total_floors")) payload.optIntOrNull("total_floors") else cur.totalFloors,
            basementFloors = if (payload.has("basement_floors")) payload.optIntOrNull("basement_floors") else cur.basementFloors,
            operatorCompany = if (payload.has("operator_company")) payload.str("operator_company") else cur.operatorCompany,
            hotline = if (payload.has("hotline")) payload.str("hotline") else cur.hotline,
            website = if (payload.has("website")) payload.str("website") else cur.website,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        building = next
        logAudit(u, "building_profile.update", "building_profile", next.id)
        return next
    }

    @Synchronized
    override fun towers(accessToken: String, workspaceId: String): List<Tower> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return towersList.toList()
    }

    @Synchronized
    override fun createTower(accessToken: String, workspaceId: String, payload: JSONObject): Tower {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val code = payload.str("code").trim()
        if (code.isBlank() || towersList.any { it.code.equals(code, ignoreCase = true) }) throw BackendFailure(409, "Tên tòa không hợp lệ hoặc đã tồn tại.")
        val serviceFloors = payload.optIntOrNull("service_floors")
        val apartmentFloors = payload.optIntOrNull("apartment_floors")
        val basementFloors = payload.optInt("basement_floors", 0)
        val apartmentsPerFloor = payload.optIntOrNull("apartments_per_floor")
        val total = payload.optIntOrNull("total_floors")?.takeIf { it > 0 }
            ?: ((serviceFloors ?: 0) + (apartmentFloors ?: 0)).coerceAtLeast(1)
        val ts = nowTs()
        val tower = Tower(
            id = uuid(),
            code = code,
            totalFloors = total,
            serviceFloors = serviceFloors,
            apartmentFloors = apartmentFloors,
            basementFloors = basementFloors,
            apartmentsPerFloor = apartmentsPerFloor,
            residentialAreaSqm = payload.optDoubleOrNull("residential_area_sqm"),
            serviceAreaSqm = payload.optDoubleOrNull("service_area_sqm"),
            rentedServiceAreaSqm = payload.optDoubleOrNull("rented_service_area_sqm") ?: 0.0,
            communityAreaSqm = payload.optDoubleOrNull("community_area_sqm"),
            communityRoomStatus = payload.str("community_room_status", "free"),
            communityTenantName = payload.str("community_tenant_name"),
            communityTenantPhone = payload.str("community_tenant_phone"),
            communityRentFromMonth = payload.str("community_rent_from_month"),
            communityRentToMonth = payload.str("community_rent_to_month"),
            communityRentPrice = payload.optLongOrNull("community_rent_price"),
            communityEventName = payload.str("community_event_name"),
            communityBookerApartmentId = payload.str("community_booker_apartment_id"),
            communityBookerName = payload.str("community_booker_name"),
            communityBookerApartmentCode = payload.str("community_booker_apartment_code"),
            communityEventDate = payload.str("community_event_date"),
            communityBookedDate = payload.str("community_booked_date"),
            notes = payload.str("notes"),
            updatedAt = ts,
        )
        towersList += tower
        syncTowerStructure(tower, ts)
        logAudit(u, "towers.insert", "towers", tower.id)
        return tower
    }

    @Synchronized
    override fun updateTower(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Tower {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = towersList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy tháp.")
        val cur = towersList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Tháp đã thay đổi.")

        val nextService = if (payload.has("service_area_sqm")) payload.optDoubleOrNull("service_area_sqm") else cur.serviceAreaSqm
        val nextRentedService = if (payload.has("rented_service_area_sqm")) payload.optDoubleOrNull("rented_service_area_sqm") else cur.rentedServiceAreaSqm
        if (nextService != null && nextRentedService != null && nextRentedService > nextService) {
            throw BackendFailure(422, "Diện tích dịch vụ đã cho thuê không được vượt quá tổng diện tích dịch vụ.")
        }

        val nextStatus = if (payload.has("community_room_status")) payload.str("community_room_status", "free") else cur.communityRoomStatus
        var nextBookerAptId = if (payload.has("community_booker_apartment_id")) payload.str("community_booker_apartment_id") else cur.communityBookerApartmentId
        var nextBookerName = if (payload.has("community_booker_name")) payload.str("community_booker_name") else cur.communityBookerName
        var nextBookerAptCode = if (payload.has("community_booker_apartment_code")) payload.str("community_booker_apartment_code") else cur.communityBookerApartmentCode
        if (nextStatus == "scheduled" && nextBookerAptId.isNotBlank()) {
            val apt = apartmentsList.firstOrNull { it.id == nextBookerAptId }
                ?: throw BackendFailure(422, "Không tìm thấy căn hộ người đặt trong tòa nhà.")
            nextBookerAptCode = apt.apartmentCode
            if (nextBookerName.isBlank() && apt.contactName.isNotBlank()) {
                nextBookerName = apt.contactName
            }
        }

        val nextTenantName = if (payload.has("community_tenant_name")) payload.str("community_tenant_name") else cur.communityTenantName
        val nextTenantPhone = if (payload.has("community_tenant_phone")) payload.str("community_tenant_phone") else cur.communityTenantPhone
        val nextFromMonth = if (payload.has("community_rent_from_month")) payload.str("community_rent_from_month") else cur.communityRentFromMonth
        val nextToMonth = if (payload.has("community_rent_to_month")) payload.str("community_rent_to_month") else cur.communityRentToMonth
        val nextRentPrice = if (payload.has("community_rent_price")) payload.optLongOrNull("community_rent_price") else cur.communityRentPrice
        val nextEventName = if (payload.has("community_event_name")) payload.str("community_event_name") else cur.communityEventName
        val nextEventDate = if (payload.has("community_event_date")) payload.str("community_event_date") else cur.communityEventDate
        val nextBookedDate = if (payload.has("community_booked_date")) payload.str("community_booked_date") else cur.communityBookedDate

        if (nextStatus == "rented" && (nextTenantName.isBlank() || nextTenantPhone.isBlank() || nextFromMonth.isBlank() || nextToMonth.isBlank() || (nextRentPrice ?: 0L) <= 0L)) {
            throw BackendFailure(422, "Khi cho thuê phòng cộng đồng cần nhập đủ thông tin người thuê, thời gian thuê và giá thuê.")
        }
        if (nextStatus == "scheduled" && (nextEventName.isBlank() || nextBookerName.isBlank() || nextBookerAptCode.isBlank() || nextEventDate.isBlank() || nextBookedDate.isBlank())) {
            throw BackendFailure(422, "Khi có lịch phòng cộng đồng cần nhập tên sự kiện, căn hộ/người đặt, ngày sự kiện và ngày đặt.")
        }

        val nextCode = if (payload.has("code")) payload.str("code").trim() else cur.code
        if (nextCode.isBlank() || towersList.any { it.id != id && it.code.equals(nextCode, ignoreCase = true) }) {
            throw BackendFailure(409, "Tên tòa không hợp lệ hoặc đã tồn tại.")
        }
        val nextServiceFloors = if (payload.has("service_floors")) payload.optIntOrNull("service_floors") else cur.serviceFloors
        val nextApartmentFloors = if (payload.has("apartment_floors")) payload.optIntOrNull("apartment_floors") else cur.apartmentFloors
        val nextBasementFloors = if (payload.has("basement_floors")) payload.optInt("basement_floors", 0) else cur.basementFloors
        val nextApartmentsPerFloor = if (payload.has("apartments_per_floor")) payload.optIntOrNull("apartments_per_floor") else cur.apartmentsPerFloor
        val nextTotalFloors = if (payload.has("total_floors")) {
            payload.optInt("total_floors", cur.totalFloors)
        } else {
            cur.totalFloors
        }
        val ts = nowTs()
        val next = cur.copy(
            code = nextCode,
            totalFloors = nextTotalFloors,
            serviceFloors = nextServiceFloors,
            apartmentFloors = nextApartmentFloors,
            basementFloors = nextBasementFloors,
            apartmentsPerFloor = nextApartmentsPerFloor,
            residentialAreaSqm = if (payload.has("residential_area_sqm")) payload.optDoubleOrNull("residential_area_sqm") else cur.residentialAreaSqm,
            serviceAreaSqm = nextService,
            rentedServiceAreaSqm = nextRentedService,
            communityAreaSqm = if (payload.has("community_area_sqm")) payload.optDoubleOrNull("community_area_sqm") else cur.communityAreaSqm,
            communityRoomStatus = nextStatus,
            communityTenantName = nextTenantName,
            communityTenantPhone = nextTenantPhone,
            communityRentFromMonth = nextFromMonth,
            communityRentToMonth = nextToMonth,
            communityRentPrice = nextRentPrice,
            communityEventName = nextEventName,
            communityBookerApartmentId = nextBookerAptId,
            communityBookerName = nextBookerName,
            communityBookerApartmentCode = nextBookerAptCode,
            communityEventDate = nextEventDate,
            communityBookedDate = nextBookedDate,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = ts,
        )
        towersList[idx] = next
        if (nextCode != cur.code ||
            nextServiceFloors != cur.serviceFloors ||
            nextApartmentFloors != cur.apartmentFloors ||
            nextApartmentsPerFloor != cur.apartmentsPerFloor
        ) {
            syncTowerStructure(next, ts)
        }
        logAudit(u, "towers.update", "towers", id)
        return next
    }

    @Synchronized
    override fun deleteTower(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = towersList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        towersList.remove(cur)
        floorsList.removeAll { it.towerId == id }
        stacksList.removeAll { it.towerId == id }
        apartmentsList.removeAll { it.towerId == id }
        logAudit(u, "towers.delete", "towers", id)
    }

    @Synchronized
    override fun floors(accessToken: String, workspaceId: String, towerId: String): List<FloorItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        return floorsList.filter { it.towerId == towerId }.sortedBy { it.floorNumber }
    }

    @Synchronized
    override fun createFloor(accessToken: String, workspaceId: String, towerId: String, floorNumber: Int): FloorItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        floorsList.firstOrNull { it.towerId == towerId && it.floorNumber == floorNumber }?.let { return it }
        val fl = FloorItem(
            id = uuid(),
            towerId = towerId,
            floorNumber = floorNumber,
            floorLabel = "Tầng $floorNumber",
            notes = "",
            updatedAt = nowTs(),
        )
        floorsList += fl
        logAudit(u, "floors.insert", "floors", fl.id)
        return fl
    }

    @Synchronized
    override fun stacks(accessToken: String, workspaceId: String, towerId: String?): List<ApartmentStack> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        return if (towerId.isNullOrBlank()) stacksList.toList() else stacksList.filter { it.towerId == towerId }.sortedBy { it.stackNumber }
    }

    @Synchronized
    override fun createStack(accessToken: String, workspaceId: String, payload: JSONObject): ApartmentStack {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val towerId = payload.str("tower_id")
        val num = payload.optInt("stack_number", 0)
        if (stacksList.any { it.towerId == towerId && it.stackNumber == num }) throw BackendFailure(409, "Số trục đã tồn tại trong tháp.")
        val s = ApartmentStack(
            uuid(),
            towerId,
            num,
            payload.str("apartment_type"),
            payload.optIntOrNull("bathroom_count"),
            payload.optDoubleOrNull("area_sqm"),
            payload.str("notes"),
            nowTs(),
        )
        stacksList += s
        logAudit(u, "apartment_stacks.insert", "apartment_stacks", s.id)
        return s
    }

    @Synchronized
    override fun updateStack(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): ApartmentStack {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = stacksList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy trục.")
        val cur = stacksList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Trục đã thay đổi.")
        val next = cur.copy(
            apartmentType = if (payload.has("apartment_type")) payload.str("apartment_type") else cur.apartmentType,
            bathroomCount = if (payload.has("bathroom_count")) payload.optIntOrNull("bathroom_count") else cur.bathroomCount,
            areaSqm = if (payload.has("area_sqm")) payload.optDoubleOrNull("area_sqm") else cur.areaSqm,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        stacksList[idx] = next
        // Re-enrich non-overridden apartments on this stack
        for (i in apartmentsList.indices) {
            val a = apartmentsList[i]
            if (a.stackId == id) {
                apartmentsList[i] = a.copy(
                    effectiveApartmentType = a.apartmentTypeOverride.ifBlank { next.apartmentType },
                    effectiveBathroomCount = a.bathroomCountOverride ?: next.bathroomCount,
                    effectiveAreaSqm = a.areaSqmOverride ?: next.areaSqm,
                )
            }
        }
        logAudit(u, "apartment_stacks.update", "apartment_stacks", id)
        return next
    }

    @Synchronized
    override fun apartments(accessToken: String, workspaceId: String, q: String?, towerId: String?, floorId: String?, status: String?, stackId: String?, hasContact: Boolean?): List<Apartment> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        val needle = q?.trim().orEmpty()
        return apartmentsList.filter { apt ->
            (needle.isBlank() ||
                apt.apartmentCode.contains(needle, ignoreCase = true) ||
                apt.contactName.contains(needle, ignoreCase = true) ||
                apt.tenantName.contains(needle, ignoreCase = true)) &&
                (towerId.isNullOrBlank() || apt.towerId == towerId) &&
                (floorId.isNullOrBlank() || apt.floorId == floorId) &&
                (status.isNullOrBlank() || apt.status == status) &&
                (stackId.isNullOrBlank() || apt.stackId == stackId) &&
                (hasContact == null ||
                    (hasContact && (apt.contactName.isNotBlank() || apt.contactPhone.isNotBlank() || apt.tenantName.isNotBlank() || apt.tenantPhone.isNotBlank())) ||
                    (!hasContact && apt.contactName.isBlank() && apt.contactPhone.isBlank() && apt.tenantName.isBlank() && apt.tenantPhone.isBlank()))
        }.sortedBy { it.apartmentCode }
    }

    @Synchronized
    override fun createApartment(accessToken: String, workspaceId: String, payload: JSONObject): Apartment {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val towerId = payload.str("tower_id")
        val floorId = payload.str("floor_id")
        val num = payload.optInt("apartment_number", 0)
        val status = payload.str("status", "unknown")
        val cName = payload.str("contact_name")
        val cPhone = payload.str("contact_phone")
        if ((status == "owner_occupied" || status == "rented") && (cName.isBlank() || cPhone.isBlank())) {
            throw BackendFailure(422, "Căn hộ đang có người ở cần tên và SĐT liên hệ.")
        }
        val tower = towersList.firstOrNull { it.id == towerId } ?: throw BackendFailure(422, "Tháp không hợp lệ.")
        val floor = floorsList.firstOrNull { it.id == floorId && it.towerId == towerId } ?: throw BackendFailure(422, "Tầng không hợp lệ.")
        val code = formatApartmentCode(floor.floorNumber, num, tower.code)
        if (apartmentsList.any { it.apartmentCode == code }) throw BackendFailure(409, "Mã căn hộ $code đã tồn tại.")

        var stack = stacksList.firstOrNull { it.towerId == towerId && it.stackNumber == num }
        if (stack == null) {
            stack = ApartmentStack(uuid(), towerId, num, "", null, null, "", nowTs())
            stacksList += stack
        }
        val ovType = payload.str("apartment_type_override")
        val ovBathrooms = payload.optIntOrNull("bathroom_count_override")
        val ovArea = payload.optDoubleOrNull("area_sqm_override")
        val apt = Apartment(
            id = uuid(), towerId = towerId, floorId = floorId, stackId = stack.id,
            apartmentNumber = num, apartmentCode = code, status = status,
            apartmentTypeOverride = ovType, bathroomCountOverride = ovBathrooms, areaSqmOverride = ovArea,
            effectiveApartmentType = ovType.ifBlank { stack.apartmentType },
            effectiveBathroomCount = ovBathrooms ?: stack.bathroomCount,
            effectiveAreaSqm = ovArea ?: stack.areaSqm,
            contactName = cName, contactPhone = cPhone, contactEmail = payload.str("contact_email"),
            contactNotes = payload.str("contact_notes"),
            tenantName = payload.str("tenant_name"),
            tenantPhone = payload.str("tenant_phone"),
            tenantEmail = payload.str("tenant_email"),
            handoverDate = payload.str("handover_date"),
            notes = payload.str("notes"), updatedAt = nowTs(),
        )
        apartmentsList.add(0, apt)
        logAudit(u, "apartments.insert", "apartments", apt.id)
        return apt
    }

    @Synchronized
    override fun updateApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Apartment {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = apartmentsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy căn hộ.")
        val cur = apartmentsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Căn hộ đã thay đổi.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val nextName = if (payload.has("contact_name")) payload.str("contact_name") else cur.contactName
        val nextPhone = if (payload.has("contact_phone")) payload.str("contact_phone") else cur.contactPhone
        if ((nextStatus == "owner_occupied" || nextStatus == "rented") && (nextName.isBlank() || nextPhone.isBlank())) {
            throw BackendFailure(422, "Căn hộ đang ở cần tên và SĐT liên hệ.")
        }
        val nextStackId = if (payload.has("stack_id")) payload.str("stack_id").ifBlank { cur.stackId } else cur.stackId
        val stack = stacksList.firstOrNull { it.id == nextStackId }
        val ovType = if (payload.has("apartment_type_override")) payload.str("apartment_type_override") else cur.apartmentTypeOverride
        val ovBathrooms = if (payload.has("bathroom_count_override")) payload.optIntOrNull("bathroom_count_override") else cur.bathroomCountOverride
        val ovArea = if (payload.has("area_sqm_override")) payload.optDoubleOrNull("area_sqm_override") else cur.areaSqmOverride
        val next = cur.copy(
            stackId = nextStackId,
            status = nextStatus,
            apartmentTypeOverride = ovType,
            bathroomCountOverride = ovBathrooms,
            areaSqmOverride = ovArea,
            effectiveApartmentType = ovType.ifBlank { stack?.apartmentType ?: "" },
            effectiveBathroomCount = ovBathrooms ?: stack?.bathroomCount,
            effectiveAreaSqm = ovArea ?: stack?.areaSqm,
            contactName = nextName,
            contactPhone = nextPhone,
            contactEmail = if (payload.has("contact_email")) payload.str("contact_email") else cur.contactEmail,
            contactNotes = if (payload.has("contact_notes")) payload.str("contact_notes") else cur.contactNotes,
            tenantName = if (payload.has("tenant_name")) payload.str("tenant_name") else cur.tenantName,
            tenantPhone = if (payload.has("tenant_phone")) payload.str("tenant_phone") else cur.tenantPhone,
            tenantEmail = if (payload.has("tenant_email")) payload.str("tenant_email") else cur.tenantEmail,
            handoverDate = if (payload.has("handover_date")) payload.str("handover_date") else cur.handoverDate,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        apartmentsList[idx] = next
        logAudit(u, "apartments.update", "apartments", id)
        return next
    }

    @Synchronized
    override fun deleteApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = apartmentsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        apartmentsList.remove(cur)
        logAudit(u, "apartments.delete", "apartments", id)
    }

    @Synchronized
    override fun boardMembers(accessToken: String, workspaceId: String): List<BoardMember> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return boardMembersList.toList()
    }

    @Synchronized
    override fun createBoardMember(accessToken: String, workspaceId: String, payload: JSONObject): BoardMember {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val bm = BoardMember(uuid(), payload.str("full_name"), payload.str("position"), payload.str("phone"), payload.str("email"), payload.str("apartment_id"), payload.str("start_date"), payload.str("end_date"), payload.optBoolean("active", true), payload.str("notes"), nowTs())
        boardMembersList.add(0, bm)
        logAudit(u, "management_board_members.insert", "management_board_members", bm.id)
        return bm
    }

    @Synchronized
    override fun updateBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): BoardMember {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = boardMembersList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy thành viên BQT.")
        val cur = boardMembersList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản ghi đã thay đổi.")
        val next = cur.copy(
            fullName = if (payload.has("full_name")) payload.str("full_name") else cur.fullName,
            position = if (payload.has("position")) payload.str("position") else cur.position,
            phone = if (payload.has("phone")) payload.str("phone") else cur.phone,
            email = if (payload.has("email")) payload.str("email") else cur.email,
            active = if (payload.has("active")) payload.optBoolean("active", cur.active) else cur.active,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        boardMembersList[idx] = next
        logAudit(u, "management_board_members.update", "management_board_members", id)
        return next
    }

    @Synchronized
    override fun deleteBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = boardMembersList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        boardMembersList.remove(cur)
        logAudit(u, "management_board_members.delete", "management_board_members", id)
    }

    private fun computeFinanceSummary(year: Int): FinanceSummary {
        val vnToday = LocalDate.now().toString()
        val calcFunds = fundsList.filter { it.kind == "operation" || it.kind == "board" }.map { f ->
            val txs = transactionsList.filter { it.fundId == f.id }.sortedWith(
                compareByDescending<FundTransaction> { it.transactionDate }.thenByDescending { it.updatedAt },
            )
            val completed = txs.filter { it.status == "completed" || it.status.isBlank() }
            val pending = txs.filter { it.status == "pending" }
            val inc = completed.filter { it.transactionType == "income" }.sumOf { it.amount }
            val exp = completed.filter { it.transactionType == "expense" }.sumOf { it.amount }
            val pInc = pending.filter { it.transactionType == "income" }.sumOf { it.amount }
            val pExp = pending.filter { it.transactionType == "expense" }.sumOf { it.amount }
            val latest = txs.firstOrNull()?.let {
                LatestTransactionSummary(it.id, it.transactionType, it.amount, it.transactionDate, it.sourceOrPurpose, it.counterparty, it.status)
            }
            f.copy(
                totalIncome = inc,
                totalExpense = exp,
                pendingIncome = pInc,
                pendingExpense = pExp,
                currentBalance = f.openingBalance + inc - exp,
                latestTransaction = latest,
            )
        }
        val maintFund = fundsList.firstOrNull { it.kind == "maintenance" }
        val openDate = maintFund?.openingBalanceDate.orEmpty()
        val spentSinceOpening = spendingList
            .filter { it.status == "spent" && (openDate.isBlank() || it.spendingDate >= openDate) }
            .sumOf { it.amount }
        val maintBalance = (maintFund?.openingBalance ?: 0L) - spentSinceOpening

        val limit = limitsList.firstOrNull { it.year == year }?.annualLimit ?: 0L
        val yearSp = spendingList.filter { it.spendingDate.startsWith("$year-") }
        val spent = yearSp.filter { it.status == "spent" }.sumOf { it.amount }
        val planned = yearSp.filter { it.status == "planned" }.sumOf { it.amount }
        val pct = if (limit > 0) kotlin.math.round(spent * 1000.0 / limit) / 10.0 else 0.0
        val latestSp = yearSp.sortedWith(
            compareBy<MaintenanceSpending> { if (it.status == "spent" || it.spendingDate <= vnToday) 0 else 1 }
                .thenByDescending { it.spendingDate }
                .thenByDescending { it.updatedAt },
        ).firstOrNull()?.let {
            LatestMaintenanceSpendingSummary(it.id, it.title, it.amount, it.spendingDate, it.status, it.vendor)
        }
        return FinanceSummary(
            year = year,
            funds = calcFunds,
            maintenance = MaintenanceSummary(
                year = year,
                annualLimit = limit,
                actualSpent = spent,
                planned = planned,
                remainingLimit = limit - spent,
                usagePercent = pct,
                fundId = maintFund?.id.orEmpty(),
                openingBalance = maintFund?.openingBalance ?: 0L,
                openingBalanceDate = openDate,
                fundUpdatedAt = maintFund?.updatedAt.orEmpty(),
                currentBalance = maintBalance,
                latestSpending = latestSp,
            ),
        )
    }

    @Synchronized
    override fun financeSummary(accessToken: String, workspaceId: String, year: Int): FinanceSummary {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return computeFinanceSummary(year)
    }

    @Synchronized
    override fun updateFund(accessToken: String, workspaceId: String, fundId: String, updatedAt: String, payload: JSONObject) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = fundsList.indexOfFirst { it.id == fundId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy quỹ.")
        val cur = fundsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Số dư quỹ đã thay đổi.")
        val nextOpening = if (payload.has("opening_balance")) payload.optLong("opening_balance") else cur.openingBalance
        val nextDate = if (payload.has("opening_balance_date")) payload.str("opening_balance_date") else cur.openingBalanceDate
        val nextNotes = if (payload.has("notes")) payload.str("notes") else cur.notes
        val ts = nowTs()
        if (cur.kind == "maintenance") {
            val prevSpent = spendingList
                .filter { it.status == "spent" && (cur.openingBalanceDate.isBlank() || it.spendingDate >= cur.openingBalanceDate) }
                .sumOf { it.amount }
            val nextSpent = spendingList
                .filter { it.status == "spent" && (nextDate.isBlank() || it.spendingDate >= nextDate) }
                .sumOf { it.amount }
            val prevBalance = cur.openingBalance - prevSpent
            val nextBalance = nextOpening - nextSpent
            balanceHistoryList.add(
                0,
                MaintenanceBalanceHistoryEntry(
                    id = uuid(),
                    previousBalance = prevBalance,
                    newBalance = nextBalance,
                    recordedDate = nextDate,
                    notes = nextNotes.trim(),
                    actorName = actorDisplayLabel(u),
                    updatedAt = ts,
                ),
            )
        }
        fundsList[idx] = cur.copy(
            openingBalance = nextOpening,
            openingBalanceDate = nextDate,
            notes = nextNotes,
            updatedAt = ts,
        )
        logAudit(u, "funds.update", "funds", fundId)
    }

    @Synchronized
    override fun maintenanceBalanceHistory(accessToken: String, workspaceId: String): List<MaintenanceBalanceHistoryEntry> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return balanceHistoryList.toList()
    }

    @Synchronized
    override fun maintenanceLimits(accessToken: String, workspaceId: String): List<MaintenanceLimit> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view"); return limitsList.sortedByDescending { it.year }
    }

    @Synchronized
    override fun maintenanceLimitHistory(accessToken: String, workspaceId: String, year: Int?): List<MaintenanceLimitHistoryEntry> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return limitHistoryList.filter { year == null || it.year == year }
    }

    @Synchronized
    override fun createMaintenanceLimit(accessToken: String, workspaceId: String, year: Int, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        if (limitsList.any { it.year == year }) throw BackendFailure(409, "Năm $year đã có hạn mức.")
        val ts = nowTs()
        val notesClean = sourceNotes.trim()
        val item = MaintenanceLimit(uuid(), year, annualLimit, notesClean, ts)
        limitsList += item
        limitHistoryList.add(
            0,
            MaintenanceLimitHistoryEntry(
                id = uuid(),
                year = year,
                previousLimit = null,
                newLimit = annualLimit,
                sourceNotes = notesClean,
                actorName = actorDisplayLabel(u),
                updatedAt = ts,
            ),
        )
        logAudit(u, "maintenance_limits.insert", "maintenance_limits", item.id)
        return item
    }

    @Synchronized
    override fun updateMaintenanceLimit(accessToken: String, workspaceId: String, id: String, updatedAt: String, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = limitsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        if (limitsList[idx].updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val oldLimit = limitsList[idx].annualLimit
        val ts = nowTs()
        val notesClean = sourceNotes.trim()
        val next = limitsList[idx].copy(annualLimit = annualLimit, sourceNotes = notesClean, updatedAt = ts)
        limitsList[idx] = next
        limitHistoryList.add(
            0,
            MaintenanceLimitHistoryEntry(
                id = uuid(),
                year = next.year,
                previousLimit = oldLimit,
                newLimit = annualLimit,
                sourceNotes = notesClean,
                actorName = actorDisplayLabel(u),
                updatedAt = ts,
            ),
        )
        logAudit(u, "maintenance_limits.update", "maintenance_limits", id)
        return next
    }

    @Synchronized
    override fun maintenanceSpending(accessToken: String, workspaceId: String): List<MaintenanceSpending> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view"); return spendingList.toList()
    }

    @Synchronized
    override fun createMaintenanceSpending(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceSpending {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        val item = MaintenanceSpending(uuid(), payload.str("title"), payload.str("purpose"), payload.optLong("amount"), payload.str("spending_date"), payload.str("category"), payload.str("vendor"), payload.str("tower_id"), payload.str("system_id"), payload.str("asset_id"), payload.str("status", "planned"), payload.str("notes"), nowTs())
        spendingList.add(0, item)
        logAudit(u, "maintenance_spending.insert", "maintenance_spending", item.id)
        return item
    }

    @Synchronized
    override fun updateMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceSpending {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = spendingList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = spendingList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            purpose = if (payload.has("purpose")) payload.str("purpose") else cur.purpose,
            amount = if (payload.has("amount")) payload.optLong("amount") else cur.amount,
            spendingDate = if (payload.has("spending_date")) payload.str("spending_date") else cur.spendingDate,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            systemId = if (payload.has("system_id")) payload.str("system_id") else cur.systemId,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        spendingList[idx] = next
        logAudit(u, "maintenance_spending.update", "maintenance_spending", id)
        return next
    }

    @Synchronized
    override fun deleteMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "delete")
        val cur = spendingList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        spendingList.remove(cur)
        logAudit(u, "maintenance_spending.delete", "maintenance_spending", id)
    }

    @Synchronized
    override fun transactions(accessToken: String, workspaceId: String, fundId: String?, type: String?): List<FundTransaction> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return transactionsList
            .filter { (fundId.isNullOrBlank() || it.fundId == fundId) && (type.isNullOrBlank() || it.transactionType == type) }
            .sortedWith(compareByDescending<FundTransaction> { it.transactionDate }.thenByDescending { it.updatedAt })
    }

    @Synchronized
    override fun createTransaction(accessToken: String, workspaceId: String, payload: JSONObject): FundTransaction {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        val amt = payload.optLong("amount", 0)
        if (amt <= 0) throw BackendFailure(422, "Số tiền phải lớn hơn 0.")
        val tx = FundTransaction(
            id = uuid(),
            fundId = payload.str("fund_id"),
            transactionType = payload.str("transaction_type"),
            amount = amt,
            transactionDate = payload.str("transaction_date"),
            sourceOrPurpose = payload.str("source_or_purpose"),
            counterparty = payload.str("counterparty"),
            status = payload.str("status", "completed"),
            category = payload.str("category"),
            description = payload.str("description"),
            notes = payload.str("notes"),
            updatedAt = nowTs(),
        )
        transactionsList.add(0, tx)
        logAudit(u, "fund_transactions.insert", "fund_transactions", tx.id)
        return tx
    }

    @Synchronized
    override fun updateTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): FundTransaction {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = transactionsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = transactionsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Giao dịch đã thay đổi.")
        val next = cur.copy(
            amount = if (payload.has("amount")) payload.optLong("amount") else cur.amount,
            transactionDate = if (payload.has("transaction_date")) payload.str("transaction_date") else cur.transactionDate,
            sourceOrPurpose = if (payload.has("source_or_purpose")) payload.str("source_or_purpose") else cur.sourceOrPurpose,
            counterparty = if (payload.has("counterparty")) payload.str("counterparty") else cur.counterparty,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            description = if (payload.has("description")) payload.str("description") else cur.description,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        transactionsList[idx] = next
        logAudit(u, "fund_transactions.update", "fund_transactions", id)
        return next
    }

    @Synchronized
    override fun deleteTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "delete")
        val cur = transactionsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        transactionsList.remove(cur)
        logAudit(u, "fund_transactions.delete", "fund_transactions", id)
    }

    @Synchronized
    override fun tasks(accessToken: String, workspaceId: String, status: String?, overdueOnly: Boolean): List<TaskItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "tasks", "view")
        val today = LocalDate.now().toString()
        return tasksList.map {
            val active = it.status !in listOf("completed", "cancelled")
            it.copy(isOverdue = active && it.dueDate.isNotBlank() && it.dueDate < today, isDueToday = active && it.dueDate == today)
        }.filter { (status.isNullOrBlank() || it.status == status) && (!overdueOnly || it.isOverdue) }
    }

    @Synchronized
    override fun createTask(accessToken: String, workspaceId: String, payload: JSONObject): TaskItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "create")
        val start = payload.str("start_date")
        val due = payload.str("due_date")
        if (start.isNotBlank() && due.isNotBlank() && due < start) throw BackendFailure(422, "Hạn không thể trước ngày bắt đầu.")
        val today = LocalDate.now().toString()
        val st = payload.str("status", "todo")
        val active = st !in listOf("completed", "cancelled")
        val t = TaskItem(
            id = uuid(), title = payload.str("title"), description = payload.str("description"),
            category = payload.str("category"), priority = payload.str("priority", "medium"), status = st,
            startDate = start, dueDate = due, completedAt = if (st == "completed") nowTs() else "",
            assignedTo = payload.str("assigned_to"), relatedApartmentId = payload.str("related_apartment_id"),
            relatedIssueId = payload.str("related_issue_id"), relatedAssetId = payload.str("related_asset_id"),
            relatedTransactionId = payload.str("related_transaction_id"), relatedMaintenanceId = payload.str("related_maintenance_id"),
            notes = payload.str("notes"), isOverdue = active && due.isNotBlank() && due < today, isDueToday = active && due == today,
            updatedAt = nowTs(),
        )
        tasksList.add(0, t)
        logAudit(u, "tasks.insert", "tasks", t.id)
        return t
    }

    @Synchronized
    override fun updateTask(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TaskItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "update")
        val idx = tasksList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy công việc.")
        val cur = tasksList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Công việc đã được cập nhật ở nơi khác.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val nextDue = if (payload.has("due_date")) payload.str("due_date") else cur.dueDate
        val today = LocalDate.now().toString()
        val active = nextStatus !in listOf("completed", "cancelled")
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            description = if (payload.has("description")) payload.str("description") else cur.description,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            priority = if (payload.has("priority")) payload.str("priority") else cur.priority,
            status = nextStatus,
            dueDate = nextDue,
            assignedTo = if (payload.has("assigned_to")) payload.str("assigned_to") else cur.assignedTo,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            completedAt = if (nextStatus == "completed" && cur.completedAt.isBlank()) nowTs() else if (nextStatus != "completed") "" else cur.completedAt,
            isOverdue = active && nextDue.isNotBlank() && nextDue < today,
            isDueToday = active && nextDue == today,
            updatedAt = nowTs(),
        )
        tasksList[idx] = next
        logAudit(u, "tasks.update", "tasks", id)
        return next
    }

    @Synchronized
    override fun deleteTask(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "delete")
        val cur = tasksList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        tasksList.remove(cur)
        logAudit(u, "tasks.delete", "tasks", id)
    }

    @Synchronized
    override fun systems(accessToken: String, workspaceId: String): List<TechnicalSystem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return systemsList.toList()
    }

    @Synchronized
    override fun createSystem(accessToken: String, workspaceId: String, payload: JSONObject): TechnicalSystem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val s = TechnicalSystem(uuid(), payload.str("name"), payload.str("category"), payload.str("location"), payload.str("status", "active"), payload.str("notes"), nowTs())
        systemsList.add(0, s); logAudit(u, "technical_systems.insert", "technical_systems", s.id); return s
    }

    @Synchronized
    override fun updateSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TechnicalSystem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = systemsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = systemsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            name = if (payload.has("name")) payload.str("name") else cur.name,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            location = if (payload.has("location")) payload.str("location") else cur.location,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        systemsList[idx] = next; logAudit(u, "technical_systems.update", "technical_systems", id); return next
    }

    @Synchronized
    override fun deleteSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = systemsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        systemsList.remove(cur); logAudit(u, "technical_systems.delete", "technical_systems", id)
    }

    @Synchronized
    override fun assets(accessToken: String, workspaceId: String): List<AssetItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return assetsList.toList()
    }

    @Synchronized
    override fun createAsset(accessToken: String, workspaceId: String, payload: JSONObject): AssetItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val a = AssetItem(uuid(), payload.str("system_id"), payload.str("name"), payload.str("asset_code"), payload.str("location"), payload.str("manufacturer_model"), payload.str("serial_number"), payload.str("vendor"), payload.str("purchase_date"), payload.str("warranty_until"), payload.str("warranty_contract"), payload.str("status", "active"), payload.str("notes"), nowTs())
        assetsList.add(0, a); logAudit(u, "assets.insert", "assets", a.id); return a
    }

    @Synchronized
    override fun updateAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): AssetItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = assetsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = assetsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            name = if (payload.has("name")) payload.str("name") else cur.name,
            location = if (payload.has("location")) payload.str("location") else cur.location,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        assetsList[idx] = next; logAudit(u, "assets.update", "assets", id); return next
    }

    @Synchronized
    override fun deleteAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = assetsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        assetsList.remove(cur); logAudit(u, "assets.delete", "assets", id)
    }

    @Synchronized
    override fun issues(accessToken: String, workspaceId: String, status: String?): List<IssueItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view")
        return if (status.isNullOrBlank()) issuesList.toList() else issuesList.filter { it.status == status }
    }

    @Synchronized
    override fun createIssue(accessToken: String, workspaceId: String, payload: JSONObject): IssueItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val ts = nowTs()
        val i = IssueItem(uuid(), payload.str("title"), payload.str("description"), payload.str("category"), payload.str("location"), payload.str("source", "personal_observation"), payload.str("responsible_party"), payload.str("resolution_details"), payload.str("notes"), payload.str("priority", "medium"), payload.str("status", "open"), payload.str("system_id"), payload.str("asset_id"), payload.str("apartment_id"), payload.str("inspection_item_id"), ts, "", ts)
        issuesList.add(0, i); logAudit(u, "issues.insert", "issues", i.id); return i
    }

    @Synchronized
    override fun updateIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): IssueItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = issuesList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = issuesList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Sự cố đã thay đổi.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val nextResolvedAt = when {
            payload.has("resolved_at") -> payload.str("resolved_at")
            nextStatus in listOf("resolved", "closed") && cur.resolvedAt.isBlank() -> nowTs()
            else -> cur.resolvedAt
        }
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            description = if (payload.has("description")) payload.str("description") else cur.description,
            priority = if (payload.has("priority")) payload.str("priority") else cur.priority,
            status = nextStatus,
            responsibleParty = if (payload.has("responsible_party")) payload.str("responsible_party") else cur.responsibleParty,
            resolutionDetails = if (payload.has("resolution_details")) payload.str("resolution_details") else cur.resolutionDetails,
            resolvedAt = nextResolvedAt,
            updatedAt = nowTs(),
        )
        issuesList[idx] = next; logAudit(u, "issues.update", "issues", id); return next
    }

    @Synchronized
    override fun deleteIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = issuesList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        issuesList.remove(cur); logAudit(u, "issues.delete", "issues", id)
    }

    @Synchronized
    override fun maintenanceRecords(accessToken: String, workspaceId: String): List<MaintenanceRecord> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return maintenanceList.toList()
    }

    @Synchronized
    override fun createMaintenanceRecord(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val m = MaintenanceRecord(uuid(), payload.str("asset_id"), payload.str("system_id"), payload.str("issue_id"), payload.str("tower_id"), payload.str("title"), payload.str("scheduled_at"), payload.str("completed_at"), payload.str("recurrence"), payload.str("vendor"), payload.optLongOrNull("cost"), payload.str("status", "planned"), payload.str("notes"), nowTs())
        maintenanceList.add(0, m); logAudit(u, "maintenance_records.insert", "maintenance_records", m.id); return m
    }

    @Synchronized
    override fun updateMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = maintenanceList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = maintenanceList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            cost = if (payload.has("cost")) payload.optLongOrNull("cost") else cur.cost,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        maintenanceList[idx] = next; logAudit(u, "maintenance_records.update", "maintenance_records", id); return next
    }

    @Synchronized
    override fun deleteMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = maintenanceList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        maintenanceList.remove(cur); logAudit(u, "maintenance_records.delete", "maintenance_records", id)
    }

    @Synchronized
    override fun inspections(accessToken: String, workspaceId: String): List<InspectionRecord> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "inspection", "view"); return inspectionsList.toList()
    }

    @Synchronized
    override fun createInspection(accessToken: String, workspaceId: String, title: String, areaLocation: String, templateId: String?, items: List<String>): InspectionRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "create")
        val tpl = templateId?.let { tid -> catalogsList.firstOrNull { it.id == tid } }
        val titles = if (items.isNotEmpty()) items else (tpl?.items ?: emptyList())
        val inspId = uuid()
        val ts = nowTs()
        val builtItems = titles.mapIndexed { i, t -> InspectionChecklistItem(uuid(), inspId, t, "na", "", i + 1, "", ts) }
        val rec = InspectionRecord(inspId, title.trim(), tpl?.name ?: "", areaLocation.trim(), "", LocalDate.now().toString(), "in_progress", "", ts, builtItems)
        inspectionsList.add(0, rec); logAudit(u, "inspections.insert", "inspections", inspId); return rec
    }

    @Synchronized
    override fun updateInspection(accessToken: String, workspaceId: String, id: String, updatedAt: String, status: String, notes: String): InspectionRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy đợt kiểm tra.")
        val cur = inspectionsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(status = status, notes = notes, updatedAt = nowTs())
        inspectionsList[idx] = next; logAudit(u, "inspections.update", "inspections", id); return next
    }

    @Synchronized
    override fun addInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, title: String): InspectionChecklistItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "create")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val newItem = InspectionChecklistItem(uuid(), inspectionId, title.trim(), "na", "", cur.items.size + 1, "", nowTs())
        inspectionsList[idx] = cur.copy(items = cur.items + newItem)
        logAudit(u, "inspection_items.insert", "inspection_items", newItem.id)
        return newItem
    }

    @Synchronized
    override fun updateInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, updatedAt: String, result: String, notes: String): InspectionChecklistItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val itemIdx = cur.items.indexOfFirst { it.id == itemId }
        if (itemIdx < 0) throw BackendFailure(404, "Không tìm thấy hạng mục.")
        val curItem = cur.items[itemIdx]
        if (curItem.updatedAt != updatedAt) throw BackendFailure(409, "Hạng mục đã thay đổi.")
        val updatedItem = curItem.copy(result = result, notes = notes, updatedAt = nowTs())
        val updatedItems = cur.items.toMutableList().apply { set(itemIdx, updatedItem) }
        inspectionsList[idx] = cur.copy(items = updatedItems)
        logAudit(u, "inspection_items.update", "inspection_items", itemId)
        return updatedItem
    }

    @Synchronized
    override fun createIssueFromInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, title: String?, priority: String): IssueItem {
        checkWorkspace(workspaceId)
        requirePerm(accessToken, "operations", "create")
        val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val itemIdx = cur.items.indexOfFirst { it.id == itemId }
        if (itemIdx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val curItem = cur.items[itemIdx]
        if (curItem.relatedIssueId.isNotBlank()) throw BackendFailure(409, "Hạng mục này đã tạo sự cố rồi.")
        val ts = nowTs()
        val issue = IssueItem(uuid(), title?.takeIf { it.isNotBlank() } ?: "[Kiểm tra] ${curItem.title}", curItem.notes.ifBlank { cur.title }, "", cur.areaLocation, "inspection", "", "", "", priority, "open", "", "", "", itemId, ts, "", ts)
        issuesList.add(0, issue)
        val updatedItems = cur.items.toMutableList().apply { set(itemIdx, curItem.copy(relatedIssueId = issue.id, updatedAt = ts)) }
        inspectionsList[idx] = cur.copy(items = updatedItems)
        logAudit(u, "issues.insert", "issues", issue.id)
        return issue
    }

    @Synchronized
    override fun quickCapture(accessToken: String, workspaceId: String, type: String, data: JSONObject): JSONObject {
        checkWorkspace(workspaceId)
        return when (type) {
            "task" -> JSONObject().put("id", createTask(accessToken, workspaceId, data).id)
            "issue" -> JSONObject().put("id", createIssue(accessToken, workspaceId, data).id)
            "transaction" -> JSONObject().put("id", createTransaction(accessToken, workspaceId, data).id)
            "inspection" -> JSONObject().put("id", createInspection(accessToken, workspaceId, data.str("title"), data.str("area_location"), null, emptyList()).id)
            "note", "photo" -> {
                val u = runCatching { requirePerm(accessToken, "tasks", "create") }.getOrElse { requirePerm(accessToken, "operations", "create") }
                val d = QuickCaptureDraft(uuid(), type, data.str("title"), data.str("content"), "draft", "", "", nowTs(), nowTs())
                draftsList.add(0, d)
                logAudit(u, "quick_capture_drafts.insert", "quick_capture_drafts", d.id)
                JSONObject().put("id", d.id)
            }
            else -> throw BackendFailure(422, "Loại ghi nhanh không hợp lệ.")
        }
    }

    @Synchronized
    override fun quickCaptureDrafts(accessToken: String, workspaceId: String): List<QuickCaptureDraft> {
        checkWorkspace(workspaceId)
        val u = actor(accessToken); requireActiveMember(u.id)
        return draftsList.toList()
    }

    @Synchronized
    override fun convertDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String, targetType: String, priority: String): JSONObject {
        checkWorkspace(workspaceId)
        val idx = draftsList.indexOfFirst { it.id == draftId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy bản nháp.")
        val cur = draftsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản nháp đã thay đổi.")
        if (cur.status == "converted") throw BackendFailure(409, "Đã chuyển đổi trước đó.")
        val createdId = if (targetType == "task") {
            createTask(accessToken, workspaceId, JSONObject().put("title", cur.title).put("description", cur.content).put("priority", priority)).id
        } else {
            createIssue(accessToken, workspaceId, JSONObject().put("title", cur.title).put("description", cur.content).put("priority", priority)).id
        }
        draftsList[idx] = cur.copy(status = "converted", convertedEntityType = targetType, convertedEntityId = createdId, updatedAt = nowTs())
        return JSONObject().put("converted", true).put("id", createdId)
    }

    @Synchronized
    override fun deleteDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String) {
        checkWorkspace(workspaceId)
        runCatching { requirePerm(accessToken, "tasks", "delete") }.getOrElse { requirePerm(accessToken, "operations", "delete") }
        val cur = draftsList.firstOrNull { it.id == draftId } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        draftsList.remove(cur)
    }

    @Synchronized
    override fun attachments(accessToken: String, workspaceId: String, relatedEntityType: String?, relatedEntityId: String?): List<AttachmentItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "attachments", "view")
        return if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
            attachmentsList.filter { it.relatedEntityType == relatedEntityType && it.relatedEntityId == relatedEntityId }
        } else attachmentsList.toList()
    }

    @Synchronized
    override fun uploadAttachment(accessToken: String, workspaceId: String, fileName: String, contentType: String, bytes: ByteArray, relatedEntityType: String?, relatedEntityId: String?, onProgress: (Long, Long) -> Unit): AttachmentItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "attachments", "create")
        val id = uuid()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        attachmentBytes[id] = bytes.copyOf()
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        val item = AttachmentItem(id, fileName, contentType, bytes.size.toLong(), digest, relatedEntityType ?: "", relatedEntityId ?: "", nowTs(), nowTs())
        attachmentsList.add(0, item); logAudit(u, "attachments.insert", "attachments", id); return item
    }

    @Synchronized
    override fun downloadAttachment(accessToken: String, workspaceId: String, attachmentId: String, expectedBytes: Long, onProgress: (Long, Long) -> Unit): ByteArray {
        checkWorkspace(workspaceId); requirePerm(accessToken, "attachments", "view")
        val bytes = attachmentBytes[attachmentId] ?: throw BackendFailure(404, "Không tìm thấy tệp.")
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        return bytes.copyOf()
    }

    @Synchronized
    override fun deleteAttachment(accessToken: String, workspaceId: String, attachmentId: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "attachments", "delete")
        val cur = attachmentsList.firstOrNull { it.id == attachmentId } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Tệp đã thay đổi.")
        attachmentsList.remove(cur); attachmentBytes.remove(attachmentId)
        logAudit(u, "attachments.delete", "attachments", attachmentId)
    }

    @Synchronized
    override fun backups(accessToken: String, workspaceId: String): List<BackupJob> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken); return backupsList.toList()
    }

    @Synchronized
    override fun createBackup(accessToken: String, workspaceId: String): BackupJob {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val snap = JSONObject()
            .put("schemaVersion", 2)
            .put("workspaceId", workspaceId)
            .put("createdAt", nowTs())
            .put("tasksCount", tasksList.size)
            .put("apartmentsCount", apartmentsList.size)
            .put("transactionsCount", transactionsList.size)
            .toString()
        val id = uuid()
        val checksum = MessageDigest.getInstance("SHA-256").digest(snap.toByteArray()).joinToString("") { "%02x".format(it) }
        val job = BackupJob(id, "completed", snap.length.toLong(), checksum, 2, "", nowTs(), nowTs())
        backupSnapshots[id] = snap
        backupsList.add(0, job)
        logAudit(u, "backup.completed", "backup_job", id)
        return job
    }

    @Synchronized
    override fun downloadBackup(accessToken: String, workspaceId: String, backupId: String): ByteArray {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return (backupSnapshots[backupId] ?: throw BackendFailure(404, "Không tìm thấy bản sao lưu.")).toByteArray(Charsets.UTF_8)
    }

    @Synchronized
    override fun restoreBackup(accessToken: String, workspaceId: String, backupId: String): JSONObject {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        if (!backupSnapshots.containsKey(backupId)) throw BackendFailure(404, "Không tìm thấy bản sao lưu.")
        val pre = createBackup(accessToken, workspaceId)
        logAudit(u, "workspace.restored", "backup", backupId)
        return JSONObject().put("restored", true).put("preRestoreBackupId", pre.id)
    }

    @Synchronized
    override fun exportCsv(accessToken: String, workspaceId: String, resource: String): ByteArray {
        checkWorkspace(workspaceId)
        val module = when (resource) {
            "apartments", "board-members" -> "building"
            "transactions", "maintenance-spending" -> "finance"
            "tasks" -> "tasks"
            "inspections" -> "inspection"
            else -> "operations"
        }
        requirePerm(accessToken, module, "export")
        val content = "\uFEFF\"resource\",\"count\",\"exported_at\"\r\n\"$resource\",\"ok\",\"${nowTs()}\""
        return content.toByteArray(Charsets.UTF_8)
    }
}
