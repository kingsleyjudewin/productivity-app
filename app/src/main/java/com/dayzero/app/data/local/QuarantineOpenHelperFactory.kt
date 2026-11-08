package com.dayzero.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.dayzero.app.domain.health.HealthKind
import com.dayzero.app.domain.health.HealthStore
import java.io.File

/**
 * Android's default reaction to a corrupt database is to DELETE it and silently start empty, which
 * would turn a damaged file into total, unannounced data loss. This keeps the framework behaviour
 * of "start fresh so the app still works" but renames the damaged file (bytes preserved for manual
 * recovery) and records the event so Device Health can tell the user to restore a backup.
 */
class QuarantineOpenHelperFactory(
    private val health: HealthStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val delegate: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
) : SupportSQLiteOpenHelper.Factory {

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val inner = configuration.callback
        val wrapped = object : SupportSQLiteOpenHelper.Callback(inner.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = inner.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = inner.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = inner.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = inner.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = inner.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                val path = db.path
                if (path != null && path != ":memory:" && quarantine(File(path), now())) health.mark(HealthKind.DB_QUARANTINED, now())
                else inner.onCorruption(db)                       // could not set it aside: framework default
            }
        }
        val config = SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
            .name(configuration.name).callback(wrapped)
            .noBackupDirectory(configuration.useNoBackupDirectory)
            .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
            .build()
        return delegate.create(config)
    }

    companion object {
        /** Renames dbfile -> dbfile.corrupt-<ts>; stale -wal/-shm/-journal belong to the broken file and are removed. */
        fun quarantine(db: File, ts: Long): Boolean {
            val moved = db.renameTo(File(db.path + ".corrupt-" + ts))
            for (s in listOf("-wal", "-shm", "-journal")) File(db.path + s).delete()
            return moved
        }
    }
}
