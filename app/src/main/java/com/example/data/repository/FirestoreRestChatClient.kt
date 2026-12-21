package com.example.data.repository

import com.example.data.model.ChatMessage
import com.example.data.model.ChatModerationStatus
import com.example.data.model.PendingSharedTarget
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Direct Firestore REST v1 client used automatically whenever Firebase Android SDK
 * resources (google-services.json) are omitted from an external APK build (e.g. GitHub Actions).
 * Honors the exact same project, named database, and firestore.rules constraints.
 */
class FirestoreRestChatClient(
    private val projectId: String,
    private val databaseId: String
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseDocumentsUrl(): String =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents"

    suspend fun fetchMessages(roomId: String): List<ChatMessage> = withContext(Dispatchers.IO) {
        val url = "${baseDocumentsUrl()}/chat_rooms/$roomId:runQuery"
        val queryJson = JSONObject().apply {
            put(
                "structuredQuery",
                JSONObject().apply {
                    put("from", JSONArray().put(JSONObject().put("collectionId", "messages")))
                    put(
                        "orderBy",
                        JSONArray().put(
                            JSONObject().apply {
                                put("field", JSONObject().put("fieldPath", "createdAt"))
                                put("direction", "DESCENDING")
                            }
                        )
                    )
                    put("limit", 100)
                }
            )
        }

        val req = Request.Builder()
            .url(url)
            .post(queryJson.toString().toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractFirestoreRestError(resp.code, raw))
            }
            val arr = JSONArray(raw.ifBlank { "[]" })
            val parsed = ArrayList<ChatMessage>(arr.length())
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val doc = entry.optJSONObject("document") ?: continue
                val name = doc.optString("name", "")
                val docId = name.substringAfterLast("/").takeIf { it.isNotBlank() } ?: continue
                val fields = doc.optJSONObject("fields") ?: continue

                val senderId = fields.optStringField("senderId") ?: continue
                val senderName = fields.optStringField("senderName") ?: "Спостерігач"
                val senderRole = fields.optStringField("senderRole") ?: "USER"
                val docRoomId = fields.optStringField("roomId") ?: roomId
                val text = fields.optStringField("text") ?: continue
                val createdAt = fields.optTimestampField("createdAt")

                parsed.add(
                    ChatMessage(
                        id = docId,
                        senderId = senderId,
                        senderName = senderName,
                        senderRole = senderRole,
                        roomId = docRoomId,
                        text = text,
                        replyToMessageId = fields.optStringField("replyToMessageId"),
                        replyToSenderName = fields.optStringField("replyToSenderName"),
                        replyToSnippet = fields.optStringField("replyToSnippet"),
                        isDeleted = fields.optBooleanField("isDeleted") ?: false,
                        deletedBy = fields.optStringField("deletedBy"),
                        attachedTargetLabel = fields.optStringField("attachedTargetLabel"),
                        attachedThreatType = fields.optStringField("attachedThreatType"),
                        attachedLat = fields.optDoubleField("attachedLat"),
                        attachedLon = fields.optDoubleField("attachedLon"),
                        createdAt = createdAt
                    )
                )
            }
            parsed
        }
    }

    suspend fun fetchModeration(senderId: String): ChatModerationStatus? = withContext(Dispatchers.IO) {
        val url = "${baseDocumentsUrl()}/chat_moderation/$senderId"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return@withContext null
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@withContext null
            val doc = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext null
            val fields = doc.optJSONObject("fields") ?: return@withContext null
            ChatModerationStatus(
                id = senderId,
                senderId = fields.optStringField("senderId") ?: senderId,
                senderName = fields.optStringField("senderName") ?: "",
                banned = fields.optBooleanField("banned") ?: false,
                mutedUntilMillis = fields.optLongField("mutedUntilMillis") ?: 0L,
                reason = fields.optStringField("reason") ?: "",
                moderatorUid = fields.optStringField("moderatorUid") ?: "",
                moderatorName = fields.optStringField("moderatorName") ?: "",
                updatedAtMillis = fields.optLongField("updatedAtMillis") ?: 0L
            )
        }
    }

    suspend fun sendMessage(
        roomId: String,
        senderId: String,
        senderName: String,
        senderRole: String,
        text: String,
        replyTo: ChatMessage?,
        attachment: PendingSharedTarget?
    ) = withContext(Dispatchers.IO) {
        val docId = "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val fullName = "projects/$projectId/databases/$databaseId/documents/chat_rooms/$roomId/messages/$docId"

        val fields = JSONObject().apply {
            put("senderId", JSONObject().put("stringValue", senderId))
            put("senderName", JSONObject().put("stringValue", senderName))
            put("senderRole", JSONObject().put("stringValue", senderRole))
            put("roomId", JSONObject().put("stringValue", roomId))
            put("text", JSONObject().put("stringValue", text))
            put("isDeleted", JSONObject().put("booleanValue", false))
            if (replyTo != null && replyTo.id.isNotBlank()) {
                put("replyToMessageId", JSONObject().put("stringValue", replyTo.id.take(128)))
                put("replyToSenderName", JSONObject().put("stringValue", replyTo.senderName.take(60).ifBlank { "Спостерігач" }))
                val snippet = if (replyTo.isDeleted) {
                    "Повідомлення видалено"
                } else {
                    replyTo.text.replace(Regex("\\s+"), " ").take(120)
                }
                put("replyToSnippet", JSONObject().put("stringValue", snippet.ifBlank { "..." }))
            }
            if (attachment != null) {
                val safeLabel = attachment.label.trim().take(100).ifBlank { "Ціль на мапі" }
                put("attachedTargetLabel", JSONObject().put("stringValue", safeLabel))
                put("attachedThreatType", JSONObject().put("stringValue", attachment.threatType.name))
                put("attachedLat", JSONObject().put("doubleValue", attachment.coordinate.lat))
                put("attachedLon", JSONObject().put("doubleValue", attachment.coordinate.lon))
            }
        }

        val writeObj = JSONObject().apply {
            put(
                "update",
                JSONObject().apply {
                    put("name", fullName)
                    put("fields", fields)
                }
            )
            put("currentDocument", JSONObject().put("exists", false))
            put(
                "updateTransforms",
                JSONArray().put(
                    JSONObject().apply {
                        put("fieldPath", "createdAt")
                        put("setToServerValue", "REQUEST_TIME")
                    }
                )
            )
        }

        val commitBody = JSONObject().put("writes", JSONArray().put(writeObj))
        val url = "${baseDocumentsUrl()}:commit"

        val req = Request.Builder()
            .url(url)
            .post(commitBody.toString().toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractFirestoreRestError(resp.code, raw))
            }
        }
    }

    private fun extractFirestoreRestError(code: Int, rawBody: String): String {
        val parsedMsg = runCatching {
            val err = JSONObject(rawBody).optJSONObject("error")
            val status = err?.optString("status").orEmpty()
            val msg = err?.optString("message").orEmpty()
            listOf(status, msg).filter { it.isNotBlank() }.joinToString(": ")
        }.getOrNull()
        return when {
            code == 403 -> "Немає доступу до хмарного чату (HTTP 403${parsedMsg?.let { ": $it" }.orEmpty()})"
            code == 404 -> "Базу чату не знайдено (HTTP 404)"
            !parsedMsg.isNullOrBlank() -> "Помилка чату ($code): $parsedMsg"
            else -> "Помилка з'єднання з сервером чату (HTTP $code)"
        }
    }

    private fun JSONObject.optStringField(key: String): String? {
        val obj = optJSONObject(key) ?: return null
        return if (obj.has("stringValue")) obj.optString("stringValue") else null
    }

    private fun JSONObject.optBooleanField(key: String): Boolean? {
        val obj = optJSONObject(key) ?: return null
        return if (obj.has("booleanValue")) obj.optBoolean("booleanValue") else null
    }

    private fun JSONObject.optLongField(key: String): Long? {
        val obj = optJSONObject(key) ?: return null
        return when {
            obj.has("integerValue") -> obj.optString("integerValue").toLongOrNull()
            obj.has("doubleValue") -> obj.optDouble("doubleValue").toLong()
            else -> null
        }
    }

    private fun JSONObject.optDoubleField(key: String): Double? {
        val obj = optJSONObject(key) ?: return null
        return when {
            obj.has("doubleValue") -> obj.optDouble("doubleValue")
            obj.has("integerValue") -> obj.optString("integerValue").toDoubleOrNull()
            else -> null
        }
    }

    private fun JSONObject.optTimestampField(key: String): Timestamp? {
        val iso = optJSONObject(key)?.optString("timestampValue")?.takeIf { it.isNotBlank() } ?: return null
        val millis = parseFirestoreIso(iso) ?: return null
        return Timestamp(Date(millis))
    }

    private fun parseFirestoreIso(iso: String): Long? {
        val normalized = iso.replace(Regex("\\.(\\d{3})\\d+(Z|[+-]\\d{2}:\\d{2})$"), ".$1$2")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
        )
        for (p in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(normalized)?.time?.let { return it }
            }
        }
        return null
    }
}
