package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.geo.LatLon
import com.example.data.model.MotionCue
import com.example.data.model.RadarTarget
import com.example.data.model.TargetSourceKind
import com.example.data.model.ThreatType
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

enum class UserRoleKind(val level: Int, val labelUk: String) {
    USER(0, "Глядач"),
    SUPERADMIN(1, "Головний адмін («узшник»)")
}

data class CloudSyncMeta(
    val isFromCache: Boolean = true,
    val hasPendingWrites: Boolean = false,
    val lastServerSyncMillis: Long = 0L
)

class CloudAdminRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private const val TAG = "CloudAdminRepo"

        fun parseRoleKind(raw: String?): UserRoleKind = when (raw?.trim()?.lowercase()) {
            "superadmin" -> UserRoleKind.SUPERADMIN
            else -> UserRoleKind.USER
        }
    }

    private suspend fun <T> safeWrite(
        operationType: OperationType,
        path: String,
        uid: String?,
        block: suspend () -> T
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        val fsEx = e.unwrapFirestoreException()
        if (fsEx == null) throw e
        logFirestoreIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    } catch (e: Exception) {
        val fsEx = e.unwrapFirestoreException() ?: e
        logFirestoreIssue(fsEx, operationType, path, uid)
        Result.failure(fsEx)
    }

    private fun logFirestoreIssue(
        error: Exception,
        operationType: OperationType,
        path: String?,
        uid: String?
    ) {
        try {
            handleFirestoreError(error, operationType, path, uid)
        } catch (_: Exception) {
            // Structured error already logged inside handleFirestoreError
        }
    }

    fun observeMyRole(
        uid: String,
        isSuperadminClaim: Boolean
    ): Flow<UserRoleKind> {
        val docRef = db.collection("roles").document(uid)
        val fallbackRole = if (isSuperadminClaim) UserRoleKind.SUPERADMIN else UserRoleKind.USER
        return docRef.snapshots()
            .map { snap ->
                if (isSuperadminClaim) {
                    UserRoleKind.SUPERADMIN
                } else {
                    parseRoleKind(snap.getString("role"))
                }
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeMyRole cancelled with Firestore error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeMyRole failed: ${err.message}")
                }
                emit(fallbackRole)
            }
    }

    fun observeSharedTargets(): Flow<Pair<List<RadarTarget>, CloudSyncMeta>> {
        val query = db.collection("targets").limit(200)
        return query.snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
                    val lat = (doc.get("lat") as? Number)?.toDouble() ?: return@mapNotNull null
                    val lng = (doc.get("lng") as? Number)?.toDouble() ?: return@mapNotNull null
                    if (lat !in 43.0..54.0 || lng !in 21.0..42.0) return@mapNotNull null
                    val typeName = doc.getString("type") ?: return@mapNotNull null
                    val threatType = ThreatType.entries.firstOrNull { it.name == typeName } ?: ThreatType.UAV
                    val adminName = doc.getString("adminName").orEmpty().ifBlank { "Адмін" }
                    val locationLabel = doc.getString("locationLabel").orEmpty().ifBlank {
                        "%.3f, %.3f".format(lat, lng)
                    }
                    val destLabel = doc.getString("destinationLabel")?.takeIf { it.isNotBlank() }
                    val headingDeg = (doc.get("headingDegrees") as? Number)?.toFloat()
                    val altMeters = (doc.get("altitudeMeters") as? Number)?.toInt()
                    val speedKmh = (doc.get("speedKmh") as? Number)?.toInt() ?: threatType.estimatedSpeedKmh
                    val quantity = ((doc.get("quantity") as? Number)?.toInt() ?: 1).coerceIn(1, 99)
                    val notes = doc.getString("notes").orEmpty()
                    val isDowned = doc.getBoolean("isDowned") ?: false
                    val isFalling = doc.getBoolean("isFalling") ?: false
                    val expiresAtMillis = (doc.get("expiresAtMillis") as? Number)?.toLong()?.takeIf { it > 0L }
                    val createdMs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: System.currentTimeMillis()
                    val updatedMs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: createdMs
                    val coord = LatLon(lat, lng)
                    RadarTarget(
                        id = id,
                        threatType = threatType,
                        quantity = quantity,
                        coordinate = coord,
                        oblastId = null,
                        raionId = null,
                        cityId = doc.getString("cityId")?.takeIf { it.isNotBlank() },
                        targetCityId = doc.getString("destinationCityId")?.takeIf { it.isNotBlank() },
                        locationLabel = locationLabel,
                        destinationLabel = destLabel,
                        headingDegrees = headingDeg,
                        headingLabel = destLabel?.let { "→ $it" },
                        waypoints = listOf(coord),
                        waypointLabels = listOf(locationLabel),
                        waypointTimestampsMillis = listOf(updatedMs),
                        firstSeenMillis = createdMs,
                        lastSeenMillis = updatedMs,
                        confidence = 1.0f,
                        corroboratingChannels = listOf("Адмін: $adminName"),
                        latestSummary = notes.ifBlank { "${threatType.labelRu}: $locationLabel" },
                        isDowned = isDowned,
                        downedAtMillis = if (isDowned) updatedMs else null,
                        calculatedSpeedKmh = speedKmh,
                        sourceKind = TargetSourceKind.ADMIN_HUMAN,
                        altitudeMeters = altMeters,
                        isFalling = isFalling,
                        fallingAtMillis = if (isFalling) updatedMs else null,
                        motionCue = if (isFalling) MotionCue.FALLING else MotionCue.STATIC,
                        editedByAdminAtMillis = updatedMs,
                        editedByAdminName = adminName,
                        expiresAtMillis = expiresAtMillis
                    )
                }
                val isFromCache = snapshot.metadata.isFromCache
                list to CloudSyncMeta(
                    isFromCache = isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    lastServerSyncMillis = if (!isFromCache) System.currentTimeMillis() else 0L
                )
            }
            .catch { err ->
                if (err is CancellationException) {
                    val fs = err.unwrapFirestoreException() ?: throw err
                    Log.w(TAG, "observeSharedTargets error: ${fs.message}")
                } else {
                    Log.w(TAG, "observeSharedTargets failed: ${err.message}")
                }
                emit(emptyList<RadarTarget>() to CloudSyncMeta(isFromCache = true))
            }
    }

    suspend fun upsertSharedTarget(
        target: RadarTarget,
        adminUid: String,
        adminName: String,
        notes: String = ""
    ): Result<Unit> {
        val cleanId = target.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty target id"))
        val cleanUid = adminUid.trim()
        if (cleanUid.isEmpty()) return Result.failure(IllegalArgumentException("Sign in required"))
        return safeWrite(OperationType.WRITE, "targets/$cleanId", cleanUid) {
            val docRef = db.collection("targets").document(cleanId)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val createdAtValue: Any = existing?.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "id" to cleanId,
                "type" to target.threatType.name,
                "lat" to target.coordinate.lat.coerceIn(43.0, 54.0),
                "lng" to target.coordinate.lon.coerceIn(21.0, 42.0),
                "source" to "admin",
                "adminId" to cleanUid,
                "adminName" to adminName.trim().ifBlank { "Адмін" }.take(60),
                "locationLabel" to target.locationLabel.trim().take(80),
                "quantity" to target.quantity.coerceIn(1, 99),
                "speedKmh" to target.calculatedSpeedKmh.coerceIn(0, 12000),
                "isDowned" to target.isDowned,
                "isFalling" to target.isFalling,
                "createdAt" to createdAtValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            target.cityId?.takeIf { it.isNotBlank() }?.let { payload["cityId"] = it.take(64) }
            target.targetCityId?.takeIf { it.isNotBlank() }?.let { payload["destinationCityId"] = it.take(64) }
            target.destinationLabel?.takeIf { it.isNotBlank() }?.let { payload["destinationLabel"] = it.take(80) }
            target.headingDegrees?.let { h ->
                val norm = ((h.toDouble() % 360.0) + 360.0) % 360.0
                payload["headingDegrees"] = norm
            }
            target.altitudeMeters?.let { payload["altitudeMeters"] = it.coerceIn(0, 30000) }
            notes.trim().ifBlank { target.latestSummary.trim() }.take(240).takeIf { it.isNotBlank() }?.let {
                payload["notes"] = it
            }
            target.expiresAtMillis?.takeIf { it > 0L }?.let { payload["expiresAtMillis"] = it }
            docRef.set(payload).await()
            Unit
        }
    }

    suspend fun deleteSharedTarget(targetId: String, adminUid: String): Result<Unit> {
        val cleanId = targetId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Empty target id"))
        return safeWrite(OperationType.DELETE, "targets/$cleanId", adminUid) {
            db.collection("targets").document(cleanId).delete().await()
            Unit
        }
    }
}
