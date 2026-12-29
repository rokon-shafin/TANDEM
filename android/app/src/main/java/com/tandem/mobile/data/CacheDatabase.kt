package com.tandem.mobile.data

import androidx.room.*
import androidx.room.withTransaction
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Entity(tableName = "module_cache", indices = [Index(value = ["accountId", "module"]), Index(value = ["accountId", "ownerId"])])
data class CachedRecord(
    @PrimaryKey val cacheKey: String,
    val accountId: Long,
    val ownerId: Long,
    val module: String,
    val recordId: String,
    val payload: String,
    val validatedAt: Long,
    val crossUser: Boolean
)

@Dao interface CacheDao {
    @Query("SELECT * FROM module_cache WHERE accountId=:account AND module=:module ORDER BY validatedAt DESC") suspend fun module(account: Long, module: String): List<CachedRecord>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAll(rows: List<CachedRecord>)
    @Query("DELETE FROM module_cache WHERE accountId=:account AND module=:module") suspend fun clearModule(account: Long, module: String)
    @Query("DELETE FROM module_cache WHERE accountId=:account AND crossUser=1 AND validatedAt<:cutoff") suspend fun clearExpiredShared(account: Long, cutoff: Long)
    @Query("DELETE FROM module_cache WHERE accountId=:account") suspend fun clearAccount(account: Long)
    @Query("DELETE FROM module_cache") suspend fun clearAll()
}

@Database(entities = [CachedRecord::class], version = 1, exportSchema = true)
abstract class TandemCacheDatabase : RoomDatabase() { abstract fun cache(): CacheDao }

class AccountCache(
    private val dao: CacheDao, private val gson: Gson = Gson(), private val db: TandemCacheDatabase? = null
) {
    private suspend fun <T> transaction(block: suspend () -> T): T =
        if (db != null) db.withTransaction { block() } else block()

    /** Replace only records covered by the response. An unscoped replacement covers the whole module. */
    suspend fun <T : Any> replaceModule(
        accountId: Long, module: String, rows: List<T>, owner: (T) -> Long?, id: (T) -> Any,
        inScope: (CachedRecord) -> Boolean = { true }
    ) = withContext(Dispatchers.IO) {
        transaction {
            val retained = dao.module(accountId, module).filterNot(inScope)
            dao.clearModule(accountId, module)
            if (retained.isNotEmpty()) dao.putAll(retained)
            putRows(accountId, module, rows, owner, id)
        }
    }

    /** Merge partial responses whose coverage cannot safely be inferred. */
    suspend fun <T : Any> merge(
        accountId: Long, module: String, rows: List<T>, owner: (T) -> Long?, id: (T) -> Any
    ) = withContext(Dispatchers.IO) {
        transaction { putRows(accountId, module, rows, owner, id) }
    }

    private suspend fun <T : Any> putRows(
        accountId: Long, module: String, rows: List<T>, owner: (T) -> Long?, id: (T) -> Any
    ) {
        val now = System.currentTimeMillis()
        dao.putAll(rows.mapNotNull { row -> owner(row)?.let { ownerId ->
            val key = "$accountId:$ownerId:$module:${id(row)}"
            CachedRecord(key, accountId, ownerId, module, id(row).toString(), gson.toJson(row), now, ownerId != accountId)
        } })
    }

    suspend fun read(accountId: Long, module: String): List<CachedRecord> = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - SHARED_PERMISSION_TTL_MS
        dao.clearExpiredShared(accountId, cutoff)
        dao.module(accountId, module).filter { !it.crossUser || it.validatedAt >= cutoff }
    }

    suspend fun clearAccount(accountId: Long) = withContext(Dispatchers.IO) { dao.clearAccount(accountId) }
    suspend fun clearAll() = withContext(Dispatchers.IO) { dao.clearAll() }

    companion object { const val SHARED_PERMISSION_TTL_MS = 15 * 60 * 1000L }
}
