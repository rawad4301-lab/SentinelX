package com.sentinelx.data

import android.content.Context
import androidx.room.withTransaction
import com.sentinelx.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ScanOutcome(
    val results: List<Assessment>, val changes: List<Change>, val baseline: Boolean, val time: Long,
    val pendingAlerts: List<String>,
)

class ScanRepository(
    context: Context,
    private val database: () -> SentinelDb = { SentinelDb.get(context) },
    private val scanner: () -> List<Assessment> = { AppScanner(context.applicationContext).scan() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val app = context.applicationContext

    fun events(): Flow<List<SecurityEvent>> = flow { emitAll(database().dao().events()) }.flowOn(Dispatchers.IO)
    fun openIncidents(): Flow<List<Incident>> = flow { emitAll(database().dao().openIncidents()) }.flowOn(Dispatchers.IO)

    suspend fun runScan(): ScanOutcome = lock.withLock {
        withContext(Dispatchers.IO) {
            val db = database()
            try {
                scanInto(db)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching { logError(db, "فشل الفحص", e.javaClass.simpleName) }
                throw e
            }
        }
    }

    private suspend fun scanInto(db: SentinelDb): ScanOutcome {
        val results = scanner()
        check(results.isNotEmpty()) { "لم تُرجع المنصة أي تطبيقات" }
        val now = clock()
        return db.withTransaction {
            val dao = db.dao()
            val previous = dao.snapshot().map {
                Snapshot(it.packageName, it.name, RiskLevel.valueOf(it.level),
                    it.permissions.split(',').filter(String::isNotEmpty).toSet(), it.accessibility, it.admin)
            }.ifEmpty { null }
            val current = results.map { it.toSnapshot() }
            val changes = ScanDiff.compare(previous, current)
            val incidents = IncidentTracker.reconcile(dao.incidents().map {
                IncidentState(it.packageName, it.appName, RiskLevel.valueOf(it.level), it.open, it.firstSeen, it.lastSeen, it.notifiedAt)
            }, results, now)
            fun threat(type: String, i: IncidentState) = SecurityEvent(time = now, kind = EventKind.THREAT, type = type,
                packageName = i.packageName, appName = i.appName, level = i.level.label)
            dao.addEvents(
                listOf(SecurityEvent(time = now, kind = EventKind.SCAN, type = "اكتمل الفحص",
                    detail = "تطبيقات: ${results.size}، تغييرات: ${changes.size}")) +
                changes.map {
                    SecurityEvent(time = now, kind = EventKind.CHANGE, type = it.type.label, packageName = it.packageName,
                        appName = it.name, level = it.level.label, detail = it.detail)
                } +
                incidents.opened.map { threat("ظهر مؤشر", it) } +
                incidents.escalated.map { threat("تصاعد المؤشر", it) } +
                incidents.resolved.map { threat("لم يعد المؤشر قائماً", it) }
            )
            dao.saveIncidents(incidents.all.map {
                Incident(it.packageName, it.appName, it.level.name, it.open, it.firstSeen, it.lastSeen, it.notifiedAt)
            })
            dao.prune(now - 90L * 24 * 60 * 60 * 1000)
            dao.clearSnapshot()
            dao.addSnapshot(current.map {
                SnapshotRow(it.packageName, it.name, it.level.name, it.permissions.joinToString(","), it.accessibility, it.admin)
            })
            // Unnotified open incidents stay pending until a notification or the screen shows them.
            val pending = incidents.all.filter { it.open && it.notifiedAt == null }.map { it.packageName }
            ScanOutcome(results, changes, previous == null, now, pending)
        }
    }

    suspend fun markNotified(packages: List<String>) = withContext(Dispatchers.IO) {
        if (packages.isNotEmpty()) database().dao().markNotified(packages, clock())
    }

    suspend fun recordError(type: String, detail: String) = withContext(Dispatchers.IO) { logError(database(), type, detail) }

    /** The same error is recorded at most once a day. */
    private suspend fun logError(db: SentinelDb, type: String, detail: String) {
        val now = clock()
        val last = db.dao().lastError()
        if (last != null && last.type == type && last.detail == detail && now - last.time < IncidentTracker.COOLDOWN) return
        db.dao().addEvents(listOf(SecurityEvent(time = now, kind = EventKind.ERROR, type = type, detail = detail)))
    }

    suspend fun deleteAll() = lock.withLock { withContext(Dispatchers.IO) { SentinelDb.destroy(app) } }

    private companion object { val lock = Mutex() }
}
