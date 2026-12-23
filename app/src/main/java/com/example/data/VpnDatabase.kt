package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "servers",
    indices = [Index(value = ["fingerprint"], unique = true)]
)
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val securityTag: String?,
    val transportTag: String?,
    val countryFlag: String?,
    val fingerprint: String,
    val encryptedUri: String,
    val encryptedConfigJson: String,
    val latencyMs: Long? = null,
    val lastTestedAt: Long? = null,
    val lastConnectedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
)

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY sortOrder ASC, createdAt DESC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ServerEntity?

    @Query("SELECT COUNT(*) FROM servers WHERE fingerprint = :fingerprint")
    suspend fun countByFingerprint(fingerprint: String): Int

    @Query("SELECT id FROM servers WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findIdByFingerprint(fingerprint: String): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerEntity): Long

    @Query("UPDATE servers SET name = :name, countryFlag = :countryFlag WHERE id = :id")
    suspend fun rename(id: Long, name: String, countryFlag: String?)

    @Query("UPDATE servers SET latencyMs = :latencyMs, lastTestedAt = :testedAt WHERE id = :id")
    suspend fun updateLatency(id: Long, latencyMs: Long?, testedAt: Long)

    @Query("UPDATE servers SET lastConnectedAt = :connectedAt WHERE id = :id")
    suspend fun updateLastConnected(id: Long, connectedAt: Long)

    @Query("UPDATE servers SET encryptedConfigJson = :encryptedConfigJson WHERE id = :id")
    suspend fun updateCompiledConfig(id: Long, encryptedConfigJson: String)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM servers")
    suspend fun clearAll()
}

@Database(entities = [ServerEntity::class], version = 1, exportSchema = false)
abstract class VpnDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
}
