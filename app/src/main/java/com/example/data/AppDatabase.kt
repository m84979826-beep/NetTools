package com.example.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "test_history")
data class TestHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // SPEED, PING, IP, DNS_CHECK
    val title: String,
    val summary: String,
    val details: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "dns_provider_meta")
data class DnsProviderMetaEntity(
    @PrimaryKey val providerId: String,
    val isFavorite: Boolean = false,
    val lastUsedAtMillis: Long = 0L,
    val lastLatencyMs: Long = -1L
)

@Dao
interface TestHistoryDao {
    @Query("SELECT * FROM test_history ORDER BY timestampMillis DESC LIMIT 100")
    fun observeHistory(): Flow<List<TestHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TestHistoryEntity)

    @Query("DELETE FROM test_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM test_history")
    suspend fun clearAll()
}

@Dao
interface DnsProviderMetaDao {
    @Query("SELECT * FROM dns_provider_meta")
    fun observeAll(): Flow<List<DnsProviderMetaEntity>>

    @Query("SELECT * FROM dns_provider_meta WHERE providerId = :providerId LIMIT 1")
    suspend fun getById(providerId: String): DnsProviderMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: DnsProviderMetaEntity)
}

@Database(
    entities = [TestHistoryEntity::class, DnsProviderMetaEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun testHistoryDao(): TestHistoryDao
    abstract fun dnsProviderMetaDao(): DnsProviderMetaDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nettools_local.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
