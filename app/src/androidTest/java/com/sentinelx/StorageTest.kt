package com.sentinelx

import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import androidx.lifecycle.Lifecycle
import com.sentinelx.data.*
import com.sentinelx.domain.*
import com.sentinelx.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: SentinelDb
    private val bad = RiskEngine.assess(AppFacts("A", "a", setOf("android.permission.READ_SMS"),
        false, InstallSource.LOCAL_FILE, true, false))

    @Before fun open() { db = Room.inMemoryDatabaseBuilder(context, SentinelDb::class.java).build() }
    @After fun close() = db.close()

    private fun repository(results: () -> List<com.sentinelx.domain.Assessment>) =
        ScanRepository(context, database = { db }, scanner = results)

    @Test fun repeatedScansDoNotDuplicateThreats() = runBlocking {
        val repo = repository { listOf(bad) }
        assertTrue(repo.runScan().baseline)
        assertFalse(repo.runScan().baseline)
        val events = db.dao().allEvents()
        assertEquals(1, events.count { it.kind == EventKind.THREAT })
        assertEquals(2, events.count { it.kind == EventKind.SCAN })
        assertEquals("a", db.dao().snapshot().single().packageName)
    }

    @Test fun pendingAlertClearsAfterNotification() = runBlocking {
        val repo = repository { listOf(bad) }
        repo.markNotified(repo.runScan().pendingAlerts)
        assertTrue(repo.runScan().pendingAlerts.isEmpty())
    }

    @Test fun failureKeepsSnapshotAndLogsErrorOnce() = runBlocking {
        repository { listOf(bad) }.runScan()
        val failing = repository { emptyList() }
        repeat(2) { assertTrue(runCatching { failing.runScan() }.isFailure) }
        assertEquals(1, db.dao().snapshot().size)
        assertEquals(1, db.dao().allEvents().count { it.kind == EventKind.ERROR })
    }

    @Test fun databaseOnDiskIsEncryptedAndReadable() = runBlocking {
        SentinelDb.destroy(context)
        SentinelDb.get(context).dao().addEvents(listOf(SecurityEvent(time = 1, kind = EventKind.SCAN, type = "x")))
        assertEquals("x", SentinelDb.get(context).dao().allEvents().single().type)
        val header = context.getDatabasePath(SentinelDb.NAME).inputStream().use { s -> ByteArray(15).also { s.read(it) } }
        assertNotEquals("SQLite format 3", String(header))
        SentinelDb.destroy(context)
    }

    @Test fun legacyPlaintextDataIsMigratedAndRemoved() {
        val name = "legacy_test.db"
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("CREATE TABLE events(id INTEGER PRIMARY KEY, time INTEGER, type TEXT, packageName TEXT, appName TEXT, level TEXT, detail TEXT)")
            it.execSQL("CREATE TABLE snapshot(packageName TEXT PRIMARY KEY, name TEXT, level TEXT, permissions TEXT, accessibility INTEGER, admin INTEGER)")
            it.execSQL("INSERT INTO events VALUES(1, 5, 't', 'p', 'n', 'l', 'd')")
            it.execSQL("INSERT INTO snapshot VALUES('p', 'n', 'LOW', '', 1, 0)")
        }
        LegacyMigration.run(context, db, name)
        runBlocking {
            assertEquals("t", db.dao().allEvents().single().type)
            assertTrue(db.dao().snapshot().single().accessibility)
        }
        assertFalse(context.getDatabasePath(name).exists())
    }

    @Test fun appLaunches() {
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue(it.state.isAtLeast(Lifecycle.State.STARTED))
        }
    }
}
