package com.tandem.mobile.data

import androidx.room.*
import androidx.room.withTransaction
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local cache buckets for the offline store.
 *
 * These are deliberately prefixed so they can never be mistaken for the
 * server's access-matrix feature ids (TASKS, PLANNER, HABITS), which use a
 * different vocabulary entirely.
 */
internal const val CACHE_TASKS = "cache:tasks"
internal const val CACHE_PLANNER = "cache:planner"
internal const val CACHE_HABITS = "cache:habits"
internal val SHARED_CACHE_MODULES = listOf(CACHE_TASKS, CACHE_PLANNER, CACHE_HABITS)

/** Cache bucket for a server sharing/access type, or null when that type is never cached. */
internal fun sharedCacheModuleForType(type: String?): String? = when (type?.trim()?.uppercase()) {
    "TASKS", "TASK" -> CACHE_TASKS
    "PLANNER", "PLAN" -> CACHE_PLANNER
    "HABITS", "HABIT" -> CACHE_HABITS
    else -> null
}

/**
 * A cache write may only land for the account captured when its request
 * started. If the signed-in account changed (or signed out) while the
 * request was in flight, the write is discarded instead of merging one
 * account's data under another account or resurrecting rows a logout purge
 * already removed.
 */
internal fun sameAccount(captured: Long?, current: Long?): Boolean =
    captured != null && captured == current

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

    /**
     * Apply one successful (authoritative) server response for a module.
     *
     * Another member's rows are replaced exactly by the rows in this
     * response: a shared row the server no longer returns — because the
     * admin revoked visibility, the member paused/withdrew consent, or the
     * row was deleted/completed elsewhere — is purged immediately, even
     * when the response itself is partial (dashboard priorities, one tasks
     * page, one planner date). Absence from a partial response cannot be
     * told apart from revocation, so shared offline rows never outlive the
     * next successful refresh of their module; still-shared rows simply
     * return on the next full refresh.
     *
     * The account's own rows follow [retainOwn]: partial responses retain
     * all of them (offline own data is preserved), scoped responses retain
     * only own rows outside the scope, and an unscoped authoritative
     * response retains none.
     */
    suspend fun <T : Any> refreshModule(
        accountId: Long, module: String, rows: List<T>, owner: (T) -> Long?, id: (T) -> Any,
        retainOwn: (CachedRecord) -> Boolean = { true }
    ) = withContext(Dispatchers.IO) {
        transaction {
            val retained = dao.module(accountId, module)
                .filter { it.ownerId == accountId && retainOwn(it) }
            dao.clearModule(accountId, module)
            if (retained.isNotEmpty()) dao.putAll(retained)
            putRows(accountId, module, rows, owner, id)
        }
    }

    /** Rewrite a module only when [keep] actually removes rows. */
    private suspend fun retainModule(
        accountId: Long, module: String, keep: (CachedRecord) -> Boolean
    ) {
        val existing = dao.module(accountId, module)
        val retained = existing.filter(keep)
        if (retained.size != existing.size) {
            dao.clearModule(accountId, module)
            if (retained.isNotEmpty()) dao.putAll(retained)
        }
    }

    /**
     * Purge one other member's cached rows in [modules] after an observable
     * revocation/consent/deletion signal. Never purges the account's own
     * rows, so a signal about the signed-in member cannot erase their
     * offline data.
     */
    suspend fun purgeOwner(accountId: Long, ownerId: Long, modules: Collection<String>) {
        if (ownerId == accountId || modules.isEmpty()) return
        withContext(Dispatchers.IO) {
            transaction {
                for (module in modules.distinct()) {
                    retainModule(accountId, module) { it.ownerId != ownerId }
                }
            }
        }
    }

    /** Purge every other member's cached rows in [modules], keeping own rows. */
    suspend fun purgeCrossUser(accountId: Long, modules: Collection<String>) {
        if (modules.isEmpty()) return
        withContext(Dispatchers.IO) {
            transaction {
                for (module in modules.distinct()) {
                    retainModule(accountId, module) { it.ownerId == accountId }
                }
            }
        }
    }

    /**
     * Keep only the other-member rows an authoritative sharing signal says
     * are still viewable: [viewableModulesByOwner] maps owner id to the
     * cache modules still viewable for that owner. Owners absent from the
     * map, and modules absent for an owner, are purged. Own rows are kept.
     */
    suspend fun retainCrossOwners(
        accountId: Long, modules: Collection<String>,
        viewableModulesByOwner: Map<Long, Set<String>>
    ) {
        if (modules.isEmpty()) return
        withContext(Dispatchers.IO) {
            transaction {
                for (module in modules.distinct()) {
                    retainModule(accountId, module) { record ->
                        record.ownerId == accountId ||
                            viewableModulesByOwner[record.ownerId]?.contains(module) == true
                    }
                }
            }
        }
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
        // Bounded expiry for other members' rows: even without any refresh
        // or revocation signal reaching this device, shared rows stop being
        // served offline once they have not been revalidated within the TTL.
        // Own rows never expire here. Ownership, not the stored flag, decides.
        val cutoff = System.currentTimeMillis() - SHARED_PERMISSION_TTL_MS
        dao.clearExpiredShared(accountId, cutoff)
        dao.module(accountId, module).filter { it.ownerId == accountId || it.validatedAt >= cutoff }
    }

    suspend fun clearAccount(accountId: Long) = withContext(Dispatchers.IO) { dao.clearAccount(accountId) }
    suspend fun clearAll() = withContext(Dispatchers.IO) { dao.clearAll() }

    companion object { const val SHARED_PERMISSION_TTL_MS = 15 * 60 * 1000L }
}
