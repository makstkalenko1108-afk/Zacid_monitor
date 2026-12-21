package com.example.data.firebase

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

@Serializable
data class AuthInfoDto(
    val userId: String? = null,
    val email: String? = null,
    val displayName: String? = null
)

@Serializable
data class FirestoreErrorInfo(
    val error: String,
    val operationType: String,
    val path: String?,
    val authInfo: AuthInfoDto
)

fun Throwable.unwrapFirestoreException(): FirebaseFirestoreException? {
    var cursor: Throwable? = this
    var depth = 0
    while (cursor != null && depth < 12) {
        if (cursor is FirebaseFirestoreException) return cursor
        cursor = cursor.cause
        depth++
    }
    return null
}

fun handleFirestoreError(
    error: Exception,
    operationType: OperationType,
    path: String?,
    senderId: String? = null
): Nothing {
    val firestoreException = error.unwrapFirestoreException()
    if (error is CancellationException && firestoreException == null) {
        throw error
    }
    val errInfo = FirestoreErrorInfo(
        error = (firestoreException ?: error).message ?: error.toString(),
        operationType = operationType.name.lowercase(),
        path = path,
        authInfo = AuthInfoDto(
            userId = senderId,
            email = null,
            displayName = null
        )
    )
    Log.e("FirestoreError", Json.encodeToString(errInfo))
    throw (firestoreException ?: error)
}
