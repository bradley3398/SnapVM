package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VirtualMachineDao {
    @Query("SELECT * FROM virtual_machines ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VirtualMachineEntity>>

    @Query("SELECT * FROM virtual_machines WHERE id = :id")
    suspend fun getById(id: Long): VirtualMachineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(vm: VirtualMachineEntity): Long

    @Update
    suspend fun update(vm: VirtualMachineEntity)

    @Delete
    suspend fun delete(vm: VirtualMachineEntity)

    @Query("UPDATE virtual_machines SET attachedDiskId = NULL WHERE attachedDiskId = :diskId")
    suspend fun detachDisk(diskId: Long)
}

@Dao
interface VirtualDiskDao {
    @Query("SELECT * FROM virtual_disks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VirtualDiskEntity>>

    @Query("SELECT * FROM virtual_disks WHERE id = :id")
    suspend fun getById(id: Long): VirtualDiskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(disk: VirtualDiskEntity): Long

    @Update
    suspend fun update(disk: VirtualDiskEntity)

    @Delete
    suspend fun delete(disk: VirtualDiskEntity)
}

@Dao
interface VmSnapshotDao {
    @Query("SELECT * FROM vm_snapshots ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VmSnapshotEntity>>

    @Query("SELECT * FROM vm_snapshots WHERE vmId = :vmId ORDER BY createdAt DESC")
    fun observeForVm(vmId: Long): Flow<List<VmSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: VmSnapshotEntity): Long

    @Delete
    suspend fun delete(snapshot: VmSnapshotEntity)
}
