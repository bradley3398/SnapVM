package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VirtualMachineEntity::class, VmSnapshotEntity::class],
    version = 11,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun virtualMachineDao(): VirtualMachineDao

    companion object {
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN warmBootSnapshotTag TEXT NOT NULL DEFAULT 'warm_boot_state'")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN autoWarmResumeEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN l2CacheSizeMb INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN displayRenderScale REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN useUnixSocketVnc INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN micPassthroughEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN gamepadLayoutJson TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN useCustomTurnipDriver INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN useMemfdBackend INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN arm64Aarch64Off INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN virtualDisplayCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN ufsWriteBoosterEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN nativeContextGpuEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN autoCheckpointOnBoot INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN unattendedIsoPath TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN cloudInitIsoPath TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN luksEncrypted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN scheduleEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN scheduledBootHour INTEGER NOT NULL DEFAULT 8")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN scheduledBootMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN scheduledStopHour INTEGER NOT NULL DEFAULT 22")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN scheduledStopMinute INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN chargerOnlyMode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN remoteIsoUrl TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN arm64ShimPath TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN audioLatencyMode TEXT NOT NULL DEFAULT 'LOW_LATENCY'")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN pinnedForWidget INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN arm64VectorMode TEXT NOT NULL DEFAULT 'OFF'")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN experimentalGicV5 INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN ufsHidEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN rtcDriftfixSlew INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN dynamicMonitorQmpObject INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN nfsDiskUrl TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN bootSplashImagePath TEXT")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN networkProfile TEXT NOT NULL DEFAULT 'SLIRP_NAT'")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN adBlockDnsEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN pcapCaptureEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN vmcoreinfoEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN vmFolderTag TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN startupChimeId TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE virtual_machines ADD COLUMN biometricLocked INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "snapvm_local_db"
                )
                    .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
