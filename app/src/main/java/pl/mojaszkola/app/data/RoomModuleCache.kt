package pl.mojaszkola.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(
    tableName = "module_cache",
    primaryKeys = ["module", "cacheKey"]
)
data class ModuleCacheEntity(
    val module: String,
    val cacheKey: String,
    val encryptedPayload: String,
    val updatedAtEpochMillis: Long
)

@Dao
interface ModuleCacheDao {
    @Query("SELECT * FROM module_cache WHERE module = :module AND cacheKey = :cacheKey LIMIT 1")
    fun read(module: String, cacheKey: String): ModuleCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun write(entity: ModuleCacheEntity)

    @Query("DELETE FROM module_cache WHERE module = :module AND cacheKey = :cacheKey")
    fun delete(module: String, cacheKey: String)

    @Query("DELETE FROM module_cache WHERE module = :module")
    fun deleteModule(module: String)
}

@Database(entities = [ModuleCacheEntity::class], version = 1, exportSchema = false)
abstract class MojaSzkolaCacheDatabase : RoomDatabase() {
    abstract fun moduleCacheDao(): ModuleCacheDao
}

class RoomModuleCacheStorage(
    private val dao: ModuleCacheDao
) : ModuleCacheStorage {
    override fun read(module: String, cacheKey: String): ModuleCacheRecord? =
        dao.read(module, cacheKey)?.let {
            ModuleCacheRecord(it.module, it.cacheKey, it.encryptedPayload, it.updatedAtEpochMillis)
        }

    override fun write(record: ModuleCacheRecord) {
        dao.write(
            ModuleCacheEntity(
                record.module,
                record.cacheKey,
                record.encryptedPayload,
                record.updatedAtEpochMillis
            )
        )
    }

    override fun delete(module: String, cacheKey: String) = dao.delete(module, cacheKey)
    override fun deleteModule(module: String) = dao.deleteModule(module)
}
