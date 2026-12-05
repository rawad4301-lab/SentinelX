package com.sentinelx.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.runBlocking

/** Moves the plaintext 0.2.0 database into the encrypted one, then deletes it. Call off the main thread. */
object LegacyMigration {
    fun run(context: Context, target: SentinelDb, name: String) {
        val file = context.getDatabasePath(name)
        if (!file.exists()) return
        val events = mutableListOf<SecurityEvent>()
        val snapshot = mutableListOf<SnapshotRow>()
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
            old.rawQuery("SELECT time,type,packageName,appName,level,detail FROM events", null).use {
                while (it.moveToNext()) events += SecurityEvent(
                    time = it.getLong(0), kind = EventKind.CHANGE, type = it.getString(1),
                    packageName = it.getString(2), appName = it.getString(3), level = it.getString(4), detail = it.getString(5))
            }
            old.rawQuery("SELECT packageName,name,level,permissions,accessibility,admin FROM snapshot", null).use {
                while (it.moveToNext()) snapshot += SnapshotRow(
                    it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getInt(4) != 0, it.getInt(5) != 0)
            }
        }
        runBlocking {
            target.withTransaction {
                // Replacing makes a retry after an interrupted migration safe.
                target.dao().clearEvents()
                target.dao().addEvents(events)
                target.dao().clearSnapshot()
                target.dao().addSnapshot(snapshot)
            }
        }
        context.deleteDatabase(name)
    }
}
