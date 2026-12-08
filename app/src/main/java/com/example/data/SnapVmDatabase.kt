package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VirtualMachineEntity::class,
        VirtualDiskEntity::class,
        VmSnapshotEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SnapVmDatabase : RoomDatabase() {
    abstract fun vmDao(): VirtualMachineDao
    abstract fun diskDao(): VirtualDiskDao
    abstract fun snapshotDao(): VmSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: SnapVmDatabase? = null

        fun getInstance(context: Context): SnapVmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SnapVmDatabase::class.java,
                    "snapvm_studio.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
