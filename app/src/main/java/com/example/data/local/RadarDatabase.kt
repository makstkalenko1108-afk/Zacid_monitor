package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus
import com.example.data.model.TelegramChannelInfo
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "telegram_channels")
data class TelegramChannelEntity(
    @PrimaryKey val username: String,
    val title: String,
    val category: String,
    val regionHint: String?,
    val reliabilityWeight: Float,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
    val syncStatus: String,
    val lastSyncMillis: Long,
    val lastPostMillis: Long,
    val parsedMessagesCount: Int,
    val latencyMs: Long
) {
    fun toDomain(): TelegramChannelInfo = TelegramChannelInfo(
        username = username,
        title = title,
        category = runCatching { ChannelCategory.valueOf(category) }.getOrDefault(ChannelCategory.CUSTOM),
        regionHint = regionHint,
        reliabilityWeight = reliabilityWeight,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        syncStatus = runCatching { ChannelSyncStatus.valueOf(syncStatus) }.getOrDefault(ChannelSyncStatus.IDLE),
        lastSyncMillis = lastSyncMillis,
        lastPostMillis = lastPostMillis,
        parsedMessagesCount = parsedMessagesCount,
        latencyMs = latencyMs
    )
}

@Entity(tableName = "watchlist_locations")
data class WatchlistEntity(
    @PrimaryKey val key: String, // e.g., "oblast:kyiv_oblast" or "city:odesa"
    val kind: String, // "oblast" or "city"
    val refId: String,
    val displayName: String,
    val addedAtMillis: Long
)

@Entity(tableName = "cached_telegram_posts")
data class CachedPostEntity(
    @PrimaryKey val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val rawText: String,
    val timestampMillis: Long,
    val replyToPostId: String? = null
)

@Entity(tableName = "persisted_region_alerts")
data class PersistedAlertEntity(
    @PrimaryKey val key: String, // "raion:<id>" or "oblast:<id>"
    val raionId: String?,
    val oblastId: String?,
    val regionName: String,
    val threatType: String,
    val isActive: Boolean,
    val startedAtMillis: Long,
    val lastEventMillis: Long
)

@Entity(tableName = "manual_targets")
data class ManualTargetEntity(
    @PrimaryKey val id: String,
    val threatType: String,
    val quantity: Int,
    val cityId: String?,
    val raionId: String?,
    val oblastId: String?,
    val locationLabel: String,
    val lat: Double,
    val lon: Double,
    val destinationCityId: String?,
    val destinationLabel: String?,
    val headingDegrees: Float?,
    val altitudeMeters: Int?,
    val speedKmh: Int,
    val notes: String,
    val isDowned: Boolean,
    val isFalling: Boolean,
    val isExplosion: Boolean,
    val isAirDefense: Boolean,
    val motionCue: String,
    val waypointsEncoded: String, // "lat,lon,label,ts|..."
    val adminName: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isActive: Boolean = true
)

@Entity(tableName = "disputed_messages")
data class DisputedMessageEntity(
    @PrimaryKey val id: String,
    val primaryMessageId: String,
    val conflictingMessageId: String,
    val channelA: String,
    val channelB: String,
    val threatTypeA: String,
    val threatTypeB: String,
    val cityNameA: String,
    val cityNameB: String,
    val summaryA: String,
    val summaryB: String,
    val oblastId: String?,
    val raionId: String?,
    val lat: Double?,
    val lon: Double?,
    val timestampMillis: Long,
    val status: String // PENDING, APPROVED_A, APPROVED_B, DISMISSED
)

@Entity(tableName = "historical_events")
data class HistoricalEventEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val threatType: String,
    val eventKind: String, // TRACK, FALLING_IMPACT, DOWNED, AIR_DEFENSE_WORK, EXPLOSION_IMPACT
    val quantity: Int,
    val lat: Double,
    val lon: Double,
    val headingDegrees: Float?,
    val speedKmh: Int,
    val altitudeMeters: Int,
    val oblastId: String?,
    val raionId: String?,
    val cityId: String?,
    val locationLabel: String,
    val destinationLabel: String?,
    val sourceChannel: String,
    val sourceKind: String,
    val summary: String,
    val timestampMillis: Long
)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM telegram_channels ORDER BY isBuiltIn ASC, reliabilityWeight DESC, title ASC")
    fun observeAll(): Flow<List<TelegramChannelEntity>>

    @Query("SELECT * FROM telegram_channels WHERE isEnabled = 1")
    suspend fun getEnabledChannels(): List<TelegramChannelEntity>

    @Query("SELECT * FROM telegram_channels")
    suspend fun getAllOnce(): List<TelegramChannelEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(channels: List<TelegramChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(channel: TelegramChannelEntity)

    @Query("UPDATE telegram_channels SET isEnabled = :enabled WHERE username = :username")
    suspend fun setEnabled(username: String, enabled: Boolean)

    @Query("UPDATE telegram_channels SET syncStatus = :status, lastSyncMillis = :syncMillis, lastPostMillis = :postMillis, parsedMessagesCount = :count, latencyMs = :latency WHERE username = :username")
    suspend fun updateSyncStats(
        username: String,
        status: String,
        syncMillis: Long,
        postMillis: Long,
        count: Int,
        latency: Long
    )

    @Transaction
    suspend fun updateSyncStatsBatch(updates: List<ChannelSyncStatUpdate>) {
        for (u in updates) {
            updateSyncStats(
                username = u.username,
                status = u.status,
                syncMillis = u.syncMillis,
                postMillis = u.postMillis,
                count = u.count,
                latency = u.latency
            )
        }
    }

    @Query("DELETE FROM telegram_channels WHERE username = :username AND isBuiltIn = 0")
    suspend fun deleteCustom(username: String)
}

data class ChannelSyncStatUpdate(
    val username: String,
    val status: String,
    val syncMillis: Long,
    val postMillis: Long,
    val count: Int,
    val latency: Long
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist_locations ORDER BY addedAtMillis DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist_locations WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface CachedPostDao {
    @Query("SELECT * FROM cached_telegram_posts ORDER BY timestampMillis DESC LIMIT 600")
    fun observeRecent(): Flow<List<CachedPostEntity>>

    @Query("SELECT * FROM cached_telegram_posts WHERE LOWER(channelUsername) = LOWER(:username) ORDER BY timestampMillis ASC")
    suspend fun getByChannelChronological(username: String): List<CachedPostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(posts: List<CachedPostEntity>)

    @Query("DELETE FROM cached_telegram_posts WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)
}

@Dao
interface PersistedAlertDao {
    @Query("SELECT * FROM persisted_region_alerts WHERE isActive = 1")
    fun observeActive(): Flow<List<PersistedAlertEntity>>

    @Query("SELECT * FROM persisted_region_alerts WHERE isActive = 1")
    suspend fun getActiveOnce(): List<PersistedAlertEntity>

    @Query("SELECT * FROM persisted_region_alerts")
    suspend fun getAllOnce(): List<PersistedAlertEntity>

    @Query("SELECT COUNT(*) FROM persisted_region_alerts")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(alerts: List<PersistedAlertEntity>)

    @Query("DELETE FROM persisted_region_alerts WHERE lastEventMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM persisted_region_alerts")
    suspend fun clearAll()
}

@Dao
interface ManualTargetDao {
    @Query("SELECT * FROM manual_targets WHERE isActive = 1 ORDER BY updatedAtMillis DESC")
    fun observeActive(): Flow<List<ManualTargetEntity>>

    @Query("SELECT * FROM manual_targets WHERE isActive = 1 ORDER BY updatedAtMillis DESC")
    suspend fun getActiveOnce(): List<ManualTargetEntity>

    @Query("SELECT * FROM manual_targets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ManualTargetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ManualTargetEntity)

    @Query("UPDATE manual_targets SET isActive = 0, updatedAtMillis = :nowMillis WHERE id = :id")
    suspend fun deactivate(id: String, nowMillis: Long)

    @Query("DELETE FROM manual_targets WHERE updatedAtMillis < :cutoffMillis AND isActive = 0")
    suspend fun pruneInactiveOlderThan(cutoffMillis: Long)
}

@Dao
interface DisputedMessageDao {
    @Query("SELECT * FROM disputed_messages ORDER BY timestampMillis DESC LIMIT 120")
    fun observeAll(): Flow<List<DisputedMessageEntity>>

    @Query("SELECT * FROM disputed_messages WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<DisputedMessageEntity>

    @Query("SELECT * FROM disputed_messages WHERE status != 'PENDING'")
    suspend fun getResolvedOnce(): List<DisputedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<DisputedMessageEntity>)

    @Query("UPDATE disputed_messages SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("DELETE FROM disputed_messages WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)
}

@Dao
interface HistoricalEventDao {
    @Query("SELECT * FROM historical_events WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC LIMIT 4000")
    fun observeSince(sinceMillis: Long): Flow<List<HistoricalEventEntity>>

    @Query("SELECT * FROM historical_events WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC LIMIT 4000")
    suspend fun getSinceOnce(sinceMillis: Long): List<HistoricalEventEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<HistoricalEventEntity>)

    @Query("DELETE FROM historical_events WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)
}

@Database(
    entities = [
        TelegramChannelEntity::class,
        WatchlistEntity::class,
        CachedPostEntity::class,
        PersistedAlertEntity::class,
        ManualTargetEntity::class,
        DisputedMessageEntity::class,
        HistoricalEventEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class RadarDatabase : RoomDatabase() {
    abstract fun channelDao(): ChannelDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun cachedPostDao(): CachedPostDao
    abstract fun persistedAlertDao(): PersistedAlertDao
    abstract fun manualTargetDao(): ManualTargetDao
    abstract fun disputedMessageDao(): DisputedMessageDao
    abstract fun historicalEventDao(): HistoricalEventDao

    companion object {
        @Volatile
        private var INSTANCE: RadarDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `persisted_region_alerts` (
                        `key` TEXT NOT NULL PRIMARY KEY,
                        `raionId` TEXT,
                        `oblastId` TEXT,
                        `regionName` TEXT NOT NULL,
                        `threatType` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `startedAtMillis` INTEGER NOT NULL,
                        `lastEventMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cached_telegram_posts` ADD COLUMN `replyToPostId` TEXT")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `manual_targets` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `threatType` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `cityId` TEXT,
                        `raionId` TEXT,
                        `oblastId` TEXT,
                        `locationLabel` TEXT NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `destinationCityId` TEXT,
                        `destinationLabel` TEXT,
                        `headingDegrees` REAL,
                        `altitudeMeters` INTEGER,
                        `speedKmh` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isDowned` INTEGER NOT NULL,
                        `isFalling` INTEGER NOT NULL,
                        `isExplosion` INTEGER NOT NULL,
                        `isAirDefense` INTEGER NOT NULL,
                        `motionCue` TEXT NOT NULL,
                        `waypointsEncoded` TEXT NOT NULL,
                        `operatorName` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `disputed_messages` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `primaryMessageId` TEXT NOT NULL,
                        `conflictingMessageId` TEXT NOT NULL,
                        `channelA` TEXT NOT NULL,
                        `channelB` TEXT NOT NULL,
                        `threatTypeA` TEXT NOT NULL,
                        `threatTypeB` TEXT NOT NULL,
                        `cityNameA` TEXT NOT NULL,
                        `cityNameB` TEXT NOT NULL,
                        `summaryA` TEXT NOT NULL,
                        `summaryB` TEXT NOT NULL,
                        `oblastId` TEXT,
                        `raionId` TEXT,
                        `lat` REAL,
                        `lon` REAL,
                        `timestampMillis` INTEGER NOT NULL,
                        `status` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `historical_events` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `trackId` TEXT NOT NULL,
                        `threatType` TEXT NOT NULL,
                        `eventKind` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `headingDegrees` REAL,
                        `speedKmh` INTEGER NOT NULL,
                        `altitudeMeters` INTEGER NOT NULL,
                        `oblastId` TEXT,
                        `raionId` TEXT,
                        `cityId` TEXT,
                        `locationLabel` TEXT NOT NULL,
                        `destinationLabel` TEXT,
                        `sourceChannel` TEXT NOT NULL,
                        `sourceKind` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `manual_targets_new` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `threatType` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `cityId` TEXT,
                        `raionId` TEXT,
                        `oblastId` TEXT,
                        `locationLabel` TEXT NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `destinationCityId` TEXT,
                        `destinationLabel` TEXT,
                        `headingDegrees` REAL,
                        `altitudeMeters` INTEGER,
                        `speedKmh` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isDowned` INTEGER NOT NULL,
                        `isFalling` INTEGER NOT NULL,
                        `isExplosion` INTEGER NOT NULL,
                        `isAirDefense` INTEGER NOT NULL,
                        `motionCue` TEXT NOT NULL,
                        `waypointsEncoded` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `manual_targets_new` (
                        `id`, `threatType`, `quantity`, `cityId`, `raionId`, `oblastId`,
                        `locationLabel`, `lat`, `lon`, `destinationCityId`, `destinationLabel`,
                        `headingDegrees`, `altitudeMeters`, `speedKmh`, `notes`, `isDowned`,
                        `isFalling`, `isExplosion`, `isAirDefense`, `motionCue`, `waypointsEncoded`,
                        `adminName`, `createdAtMillis`, `updatedAtMillis`, `isActive`
                    )
                    SELECT
                        `id`, `threatType`, `quantity`, `cityId`, `raionId`, `oblastId`,
                        `locationLabel`, `lat`, `lon`, `destinationCityId`, `destinationLabel`,
                        `headingDegrees`, `altitudeMeters`, `speedKmh`, `notes`, `isDowned`,
                        `isFalling`, `isExplosion`, `isAirDefense`, `motionCue`, `waypointsEncoded`,
                        `operatorName`, `createdAtMillis`, `updatedAtMillis`, `isActive`
                    FROM `manual_targets`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `manual_targets`")
                db.execSQL("ALTER TABLE `manual_targets_new` RENAME TO `manual_targets`")
            }
        }

        fun getInstance(context: Context): RadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RadarDatabase::class.java,
                    "skyradar_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
