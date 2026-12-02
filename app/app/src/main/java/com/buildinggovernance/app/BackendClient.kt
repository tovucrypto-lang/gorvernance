package com.buildinggovernance.app

import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class BackendFailure(val status: Int, message: String) : IOException(message)

class BackendClient {
    fun signIn(email: String, password: String): AuthSession {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val payload = JSONObject().put("email", email.trim()).put("password", password)
        val response = request(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=password",
            method = "POST",
            body = payload.toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        val expiresIn = response.optLong("expires_in", 3600)
        return response.toSession(expiresIn)
    }

    fun createAccount(email: String, password: String): AuthSession? {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val response = request(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/signup",
            method = "POST",
            body = JSONObject().put("email", email.trim()).put("password", password).toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        if (response.optString("access_token").isBlank()) return null
        return response.toSession(response.optLong("expires_in", 3600))
    }

    fun refresh(session: AuthSession): AuthSession {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val response = request(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=refresh_token",
            method = "POST",
            body = JSONObject().put("refresh_token", session.refreshToken).toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        return response.toSession(response.optLong("expires_in", 3600))
    }

    fun acceptInvitation(accessToken: String, invitationToken: String): JSONObject = request(
        url = apiUrl("/v1/invitations/accept"),
        method = "POST",
        body = JSONObject().put("token", invitationToken.trim()).toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    )

    fun me(accessToken: String): JSONObject {
        requireConfigured(BuildConfig.API_BASE_URL, "API_BASE_URL")
        return request(
            url = apiUrl("/v1/me"),
            method = "GET",
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun members(accessToken: String, workspaceId: String): JSONArray {
        val response = request(
            url = apiUrl("/v1/workspaces/$workspaceId/members"),
            method = "GET",
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
        return response.optJSONArray("members") ?: JSONArray()
    }

    fun permissions(accessToken: String, workspaceId: String): JSONArray {
        val response = request(
            url = apiUrl("/v1/workspaces/$workspaceId/permissions"),
            method = "GET",
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
        return response.optJSONArray("permissions") ?: JSONArray()
    }

    fun savePermissions(accessToken: String, workspaceId: String, values: JSONArray) {
        request(
            url = apiUrl("/v1/workspaces/$workspaceId/permissions"),
            method = "PUT",
            body = JSONObject().put("permissions", values).toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun createInvitation(accessToken: String, workspaceId: String, role: String): JSONObject = request(
        url = apiUrl("/v1/workspaces/$workspaceId/invitations"),
        method = "POST",
        body = JSONObject().put("role", role).put("expiresInDays", 7).toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    )

    fun invitations(accessToken: String, workspaceId: String): JSONArray {
        val response = request(
            url = apiUrl("/v1/workspaces/$workspaceId/invitations"),
            method = "GET",
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
        return response.optJSONArray("invitations") ?: JSONArray()
    }

    fun updateMember(accessToken: String, workspaceId: String, userId: String, role: String? = null, status: String? = null) {
        val body = JSONObject()
        role?.let { body.put("role", it) }
        status?.let { body.put("status", it) }
        request(
            url = apiUrl("/v1/workspaces/$workspaceId/members/${android.net.Uri.encode(userId)}"),
            method = "PATCH",
            body = body.toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun attachments(
        accessToken: String,
        workspaceId: String,
        relatedEntityType: String? = null,
        relatedEntityId: String? = null,
    ): JSONArray {
        val relationQuery = if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
            "?related_entity_type=${android.net.Uri.encode(relatedEntityType)}&related_entity_id=${android.net.Uri.encode(relatedEntityId)}"
        } else ""
        return request(
        url = workspaceUrl(workspaceId, "attachments") + relationQuery,
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
        ).optJSONArray("attachments") ?: JSONArray()
    }

    fun uploadAttachment(
        accessToken: String,
        workspaceId: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        relatedEntityType: String? = null,
        relatedEntityId: String? = null,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): JSONObject {
        val connection = (URL(workspaceUrl(workspaceId, "attachments")).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 120_000
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("X-File-Name", android.net.Uri.encode(fileName, "-_.~"))
            if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
                setRequestProperty("X-Related-Entity-Type", relatedEntityType)
                setRequestProperty("X-Related-Entity-Id", relatedEntityId)
            }
        }
        try {
            connection.outputStream.use { output ->
                var offset = 0
                val chunkSize = 16 * 1024
                while (offset < bytes.size) {
                    val count = minOf(chunkSize, bytes.size - offset)
                    output.write(bytes, offset, count)
                    offset += count
                    onProgress(offset.toLong(), bytes.size.toLong())
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw BackendFailure(status, responseMessage(status, responseText))
            return JSONObject(responseText).optJSONObject("attachment") ?: JSONObject()
        } finally {
            connection.disconnect()
        }
    }

    fun downloadAttachment(
        accessToken: String,
        workspaceId: String,
        attachmentId: String,
        expectedBytes: Long,
        onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
    ): ByteArray {
        val connection = (URL(workspaceUrl(workspaceId, "attachments/${android.net.Uri.encode(attachmentId)}/content")).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw BackendFailure(status, responseMessage(status, errorText))
            }
            val total = connection.getHeaderFieldLong("Content-Length", expectedBytes)
            val output = ByteArrayOutputStream(total.coerceAtLeast(0).coerceAtMost(10L * 1024 * 1024).toInt())
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var received = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    received += count
                    if (received > 10L * 1024 * 1024) throw IOException("Tệp tải xuống vượt giới hạn 10 MB.")
                    output.write(buffer, 0, count)
                    onProgress(received, total)
                }
            }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    fun revokeInvitation(accessToken: String, workspaceId: String, invitationId: String) {
        request(
            url = apiUrl("/v1/workspaces/$workspaceId/invitations/${android.net.Uri.encode(invitationId)}"),
            method = "PATCH",
            body = JSONObject().put("status", "revoked").toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun building(accessToken: String, workspaceId: String): JSONObject = request(
        url = workspaceUrl(workspaceId, "building"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("building") ?: JSONObject()

    fun towers(accessToken: String, workspaceId: String): JSONArray = request(
        url = workspaceUrl(workspaceId, "towers"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("records") ?: JSONArray()

    fun floors(accessToken: String, workspaceId: String, towerId: String): JSONArray = request(
        url = workspaceUrl(workspaceId, "floors") + "?tower_id=${android.net.Uri.encode(towerId)}&limit=200",
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("records") ?: JSONArray()

    fun apartments(accessToken: String, workspaceId: String): JSONArray = request(
        url = workspaceUrl(workspaceId, "apartments?limit=200"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("records") ?: JSONArray()

    fun createTower(accessToken: String, workspaceId: String, code: String, totalFloors: Int): JSONObject = request(
        url = workspaceUrl(workspaceId, "towers"),
        method = "POST",
        body = JSONObject().put("code", code).put("total_floors", totalFloors).toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("record") ?: JSONObject()

    fun createApartment(
        accessToken: String,
        workspaceId: String,
        towerId: String,
        floorId: String,
        apartmentNumber: Int,
        status: String,
        contactName: String,
        contactPhone: String,
    ): JSONObject = request(
        url = workspaceUrl(workspaceId, "apartments"),
        method = "POST",
        body = JSONObject()
            .put("tower_id", towerId)
            .put("floor_id", floorId)
            .put("apartment_number", apartmentNumber)
            .put("status", status)
            .apply {
                if (contactName.isNotBlank()) put("contact_name", contactName.trim())
                if (contactPhone.isNotBlank()) put("contact_phone", contactPhone.trim())
            }
            .toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("record") ?: JSONObject()

    fun tasks(accessToken: String, workspaceId: String): JSONArray = request(
        url = workspaceUrl(workspaceId, "tasks?limit=100"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("records") ?: JSONArray()

    fun createTask(accessToken: String, workspaceId: String, title: String, dueDate: String, priority: String): JSONObject = request(
        url = workspaceUrl(workspaceId, "tasks"),
        method = "POST",
        body = JSONObject().put("title", title.trim()).put("priority", priority).apply {
            if (dueDate.isNotBlank()) put("due_date", dueDate.trim())
        }.toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("record") ?: JSONObject()

    fun quickCapture(accessToken: String, workspaceId: String, type: String, data: JSONObject): JSONObject = request(
        url = workspaceUrl(workspaceId, "quick-captures"),
        method = "POST",
        body = JSONObject().put("type", type).put("data", data).toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("record") ?: JSONObject()

    fun updateTaskStatus(accessToken: String, workspaceId: String, id: String, updatedAt: String, status: String) {
        request(
            url = workspaceUrl(workspaceId, "tasks/${android.net.Uri.encode(id)}"),
            method = "PATCH",
            body = JSONObject().put("status", status).toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken", "If-Match" to "\"$updatedAt\""),
        )
    }

    fun financeSummary(accessToken: String, workspaceId: String, year: Int): JSONObject = request(
        url = workspaceUrl(workspaceId, "finance/summary?year=$year"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    )

    fun dashboard(accessToken: String, workspaceId: String): JSONObject = request(
        url = workspaceUrl(workspaceId, "dashboard"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("dashboard") ?: JSONObject()

    fun transactions(accessToken: String, workspaceId: String): JSONArray = operationsList(accessToken, workspaceId, "transactions")

    fun operationsList(accessToken: String, workspaceId: String, resource: String): JSONArray = request(
        url = workspaceUrl(workspaceId, resource),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("records") ?: JSONArray()

    fun createSystem(accessToken: String, workspaceId: String, name: String, category: String, location: String) {
        request(
            url = workspaceUrl(workspaceId, "systems"),
            method = "POST",
            body = JSONObject().put("name", name.trim()).put("category", category.trim()).put("location", location.trim()).toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun createIssue(accessToken: String, workspaceId: String, title: String, description: String, priority: String) {
        request(
            url = workspaceUrl(workspaceId, "issues"),
            method = "POST",
            body = JSONObject().put("title", title.trim()).put("description", description.trim()).put("priority", priority).toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun createAsset(accessToken: String, workspaceId: String, name: String, assetCode: String, location: String, systemId: String): JSONObject {
        val payload = JSONObject().put("name", name.trim())
        if (assetCode.isNotBlank()) payload.put("asset_code", assetCode.trim())
        if (location.isNotBlank()) payload.put("location", location.trim())
        if (systemId.isNotBlank()) payload.put("system_id", systemId)
        return createRecord(accessToken, workspaceId, "assets", payload)
    }

    fun createMaintenanceRecord(
        accessToken: String,
        workspaceId: String,
        title: String,
        scheduledAt: String,
        vendor: String,
        cost: Long?,
        status: String,
        assetId: String,
    ): JSONObject {
        val payload = JSONObject().put("title", title.trim()).put("status", status)
        if (scheduledAt.isNotBlank()) payload.put("scheduled_at", scheduledAt.trim())
        if (vendor.isNotBlank()) payload.put("vendor", vendor.trim())
        cost?.let { payload.put("cost", it) }
        if (assetId.isNotBlank()) payload.put("asset_id", assetId)
        return createRecord(accessToken, workspaceId, "maintenance", payload)
    }

    fun createFundTransaction(
        accessToken: String,
        workspaceId: String,
        fundId: String,
        amount: Long,
        transactionDate: String,
        sourceOrPurpose: String,
    ) {
        request(
            url = workspaceUrl(workspaceId, "transactions"),
            method = "POST",
            body = JSONObject()
                .put("fund_id", fundId)
                .put("transaction_type", "expense")
                .put("amount", amount)
                .put("transaction_date", transactionDate)
                .put("source_or_purpose", sourceOrPurpose.trim())
                .toString(),
            headers = mapOf("Authorization" to "Bearer $accessToken"),
        )
    }

    fun backups(accessToken: String, workspaceId: String): JSONArray = request(
        url = workspaceUrl(workspaceId, "backups"),
        method = "GET",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONArray("backups") ?: JSONArray()

    fun createBackup(accessToken: String, workspaceId: String): JSONObject = request(
        url = workspaceUrl(workspaceId, "backups"),
        method = "POST",
        body = "{}",
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("backup") ?: JSONObject()

    fun restoreBackup(accessToken: String, workspaceId: String, backupId: String): JSONObject = request(
        url = workspaceUrl(workspaceId, "backups/${android.net.Uri.encode(backupId)}/restore"),
        method = "POST",
        body = JSONObject().put("confirm", true).toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    )

    private fun workspaceUrl(workspaceId: String, resource: String): String =
        apiUrl("/v1/workspaces/${android.net.Uri.encode(workspaceId)}/$resource")

    private fun createRecord(accessToken: String, workspaceId: String, resource: String, payload: JSONObject): JSONObject = request(
        url = workspaceUrl(workspaceId, resource),
        method = "POST",
        body = payload.toString(),
        headers = mapOf("Authorization" to "Bearer $accessToken"),
    ).optJSONObject("record") ?: JSONObject()

    private fun request(
        url: String,
        method: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Accept", "application/json")
            headers.forEach(::setRequestProperty)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }

        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val message = response.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() }
                    ?: response.optString("error_description").takeIf { it.isNotBlank() }
                    ?: response.optString("msg").takeIf { it.isNotBlank() }
                    ?: "Yêu cầu thất bại (HTTP $status)."
                throw BackendFailure(status, message.ifBlank { "Yêu cầu thất bại (HTTP $status)." })
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun requireConfigured(value: String, name: String) {
        if (value.isBlank() || value.startsWith("replace-with") || value.contains("your-project")) {
            throw IOException("Chưa cấu hình $name trong app/secrets.properties.")
        }
    }

    private fun apiUrl(path: String): String {
        requireConfigured(BuildConfig.API_BASE_URL, "API_BASE_URL")
        return "${BuildConfig.API_BASE_URL.trimEnd('/')}$path"
    }

    private fun responseMessage(status: Int, responseText: String): String {
        val response = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
        return response.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: response.optString("error_description").takeIf { it.isNotBlank() }
            ?: response.optString("msg").takeIf { it.isNotBlank() }
            ?: "Yêu cầu thất bại (HTTP $status)."
    }

    private fun JSONObject.toSession(expiresIn: Long): AuthSession = AuthSession(
        accessToken = getString("access_token"),
        refreshToken = getString("refresh_token"),
        expiresAt = System.currentTimeMillis() / 1000 + expiresIn,
    )
}

