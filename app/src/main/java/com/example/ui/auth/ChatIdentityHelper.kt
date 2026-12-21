package com.example.ui.auth

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import java.util.UUID

private const val PREFS_NAME = "abk_chat_identity"
private const val KEY_SENDER_ID = "device_sender_id"
private const val FIREBASE_INIT_TAG = "FirebaseInit"

fun getFirebaseConfigurationDiagnostic(context: Context): String? {
    val appCtx = context.applicationContext ?: context
    return try {
        if (FirebaseApp.getApps(appCtx).isNotEmpty()) return null
        if (FirebaseApp.initializeApp(appCtx) != null) return null

        val required = listOf("google_app_id", "google_api_key", "project_id")
        val missing = required.filter { resName ->
            val id = appCtx.resources.getIdentifier(resName, "string", appCtx.packageName)
            id == 0 || runCatching { appCtx.getString(id) }.getOrNull().isNullOrBlank()
        }
        val msg = if (missing.isNotEmpty()) {
            "Firebase не налаштовано: у збірці APK відсутній app/google-services.json (немає: ${missing.joinToString(", ")})"
        } else {
            "Firebase не налаштовано: не вдалося ініціалізувати FirebaseApp"
        }
        Log.e(FIREBASE_INIT_TAG, msg)
        msg
    } catch (e: Exception) {
        val msg = "Firebase не налаштовано: ${e.javaClass.simpleName}: ${e.localizedMessage ?: "помилка ініціалізації"}"
        Log.e(FIREBASE_INIT_TAG, msg, e)
        msg
    }
}

fun isFirebaseConfigured(context: Context): Boolean =
    getFirebaseConfigurationDiagnostic(context) == null

fun getOrCreateChatSenderId(context: Context): String {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing = prefs.getString(KEY_SENDER_ID, null)
        ?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{4,64}$")) }
    if (existing != null) return existing
    val generated = "obs_" + UUID.randomUUID().toString().replace("-", "").take(12)
    prefs.edit().putString(KEY_SENDER_ID, generated).apply()
    return generated
}

fun isMainAdminNickSpoof(nickname: String, isMainAdmin: Boolean): Boolean {
    return !isMainAdmin && AdminIdentityGuard.isReservedMainAdminNickname(nickname)
}

fun resolveChatDisplayName(
    nickname: String,
    senderId: String,
    isMainAdmin: Boolean = false
): String {
    val clean = nickname.trim().replace(Regex("\\s+"), " ").take(40)
    if (clean.isNotEmpty() && !isMainAdminNickSpoof(clean, isMainAdmin)) {
        return clean
    }
    val suffix = senderId.takeLast(4).uppercase().ifBlank { "ABK" }
    return "Спостерігач-$suffix"
}
