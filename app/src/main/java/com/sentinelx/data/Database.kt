package com.sentinelx.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

enum class EventKind(val label: String) { SCAN("فحص"), CHANGE("تغيير"), THREAT("مؤشر خطر"), ERROR("خطأ") }

@Entity(tableName = "events")
data class SecurityEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long, val kind: EventKind, val type: String, val packageName: String = "",
    val appName: String = "", val level: String = "", val detail: String = "",
)

@Entity(tableName = "snapshot")
data class SnapshotRow(
    @PrimaryKey val packageName: String, val name: String, val level: String,
    val permissions: String, val accessibility: Boolean, val admin: Boolean,
)

@Entity(tableName = "incidents")
data class Incident(
    @PrimaryKey val packageName: String, val appName: String, val level: String,
    val open: Boolean, val firstSeen: Long, val lastSeen: Long, val notifiedAt: Long?,
)

@Dao
interface SecurityDao {
    @Query("SELECT * FROM events ORDER BY time DESC, id DESC LIMIT 200") fun events(): Flow<List<SecurityEvent>>
    @Query("SELECT * FROM events ORDER BY time, id") suspend fun allEvents(): List<SecurityEvent>
    @Query("SELECT * FROM events WHERE kind = 'ERROR' ORDER BY time DESC LIMIT 1") suspend fun lastError(): SecurityEvent?
    @Insert suspend fun addEvents(events: List<SecurityEvent>)
    @Query("DELETE FROM events WHERE time < :before") suspend fun prune(before: Long)
    @Query("SELECT * FROM snapshot") suspend fun snapshot(): List<SnapshotRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addSnapshot(rows: List<SnapshotRow>)
    @Query("DELETE FROM snapshot") suspend fun clearSnapshot()
    @Query("DELETE FROM events") suspend fun clearEvents()
    @Query("SELECT * FROM incidents") suspend fun incidents(): List<Incident>
    @Query("SELECT * FROM incidents WHERE open = 1") fun openIncidents(): Flow<List<Incident>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveIncidents(rows: List<Incident>)
    @Query("UPDATE incidents SET notifiedAt = :time WHERE packageName IN (:packages)")
    suspend fun markNotified(packages: List<String>, time: Long)
    @Query("DELETE FROM incidents") suspend fun clearIncidents()
}

@Database(entities = [SecurityEvent::class, SnapshotRow::class, Incident::class], version = 1, exportSchema = false)
abstract class SentinelDb : RoomDatabase() {
    abstract fun dao(): SecurityDao

    companion object {
        const val NAME = "sentinel_enc.db"
        private const val LEGACY = "sentinel.db"
        private var instance: SentinelDb? = null

        @Synchronized
        fun get(context: Context): SentinelDb {
            instance?.let { return it }
            val app = context.applicationContext
            System.loadLibrary("sqlcipher")
            val key = DatabaseKey.load(app, databaseExists = app.getDatabasePath(NAME).exists())
            val db = Room.databaseBuilder(app, SentinelDb::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(key)).build()
            try {
                LegacyMigration.run(app, db, LEGACY)
            } catch (e: Exception) {
                db.close(); throw e
            }
            return db.also { instance = it }
        }

        /** Irreversibly removes all local data and the key. Also recovers from a lost Keystore key. */
        @Synchronized
        fun destroy(context: Context) {
            instance?.close(); instance = null
            context.deleteDatabase(NAME); context.deleteDatabase(LEGACY)
            DatabaseKey.delete(context)
        }
    }
}
