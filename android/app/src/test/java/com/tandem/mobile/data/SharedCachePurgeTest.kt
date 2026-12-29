package com.tandem.mobile.data

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cached shared data must not survive revocation, consent-off, or deletion
 * elsewhere: authoritative refreshes replace other members' rows exactly,
 * observable revocation signals purge them, and unrefreshed shared rows
 * expire. Own offline rows are preserved throughout.
 */
class SharedCachePurgeTest {
    private class MemoryDao : CacheDao {
        val rows = mutableMapOf<String, CachedRecord>()
        override suspend fun module(account: Long, module: String) =
            rows.values.filter { it.accountId == account && it.module == module }
        override suspend fun putAll(rows: List<CachedRecord>) { rows.forEach { this.rows[it.cacheKey] = it } }
        override suspend fun clearModule(account: Long, module: String) {
            rows.entries.removeAll { it.value.accountId == account && it.value.module == module }
        }
        override suspend fun clearExpiredShared(account: Long, cutoff: Long) {
            rows.entries.removeAll { it.value.accountId == account && it.value.crossUser && it.value.validatedAt < cutoff }
        }
        override suspend fun clearAccount(account: Long) { rows.entries.removeAll { it.value.accountId == account } }
        override suspend fun clearAll() { rows.clear() }
    }

    private data class Row(val id: Long, val owner: Long, val date: String = "2026-12-30")

    private fun owners(cache: AccountCache, account: Long, module: String): List<Pair<Long, String>> =
        runBlocking { cache.read(account, module).map { it.ownerId to it.recordId }.sortedBy { it.second } }

    @Test fun partialRefreshPurgesAbsentSharedRowsAndPreservesOwn() = runBlocking {
        val cache = AccountCache(MemoryDao(), Gson())
        // Dashboard priorities / one tasks page previously merged: member 2's
        // task stayed cached after revocation because it was simply absent.
        cache.merge(1, CACHE_TASKS, listOf(Row(10, 1), Row(20, 2), Row(21, 2)), { it.owner }, { it.id })
        cache.refreshModule(1, CACHE_TASKS, listOf(Row(11, 1), Row(21, 2)), { it.owner }, { it.id })
        // Own row 10 absent from the partial response is retained offline;
        // member 2's absent row 20 is purged, present row 21 refreshed.
        assertEquals(listOf(1L to "10", 1L to "11", 2L to "21"), owners(cache, 1, CACHE_TASKS))
    }

    @Test fun scopedPlannerRefreshPurgesSharedRowsOnOtherDates() = runBlocking {
        val gson = Gson()
        val cache = AccountCache(MemoryDao(), gson)
        fun key(row: Row) = "${row.date}:${row.id}"
        cache.merge(
            1, CACHE_PLANNER,
            listOf(Row(1, 1, "2026-12-30"), Row(2, 1, "2026-12-31"), Row(3, 2, "2026-12-31")),
            { it.owner }, ::key,
        )
        // Refreshing 2026-12-30 (now empty) previously retained member 2's
        // 2026-12-31 block under the scoped replace.
        cache.refreshModule(1, CACHE_PLANNER, emptyList<Row>(), { it.owner }, ::key) {
            gson.fromJson(it.payload, Row::class.java).date != "2026-12-30"
        }
        assertEquals(listOf(1L to "2026-12-31:2"), owners(cache, 1, CACHE_PLANNER))
    }

    @Test fun unscopedRefreshReplacesOwnAndSharedExactly() = runBlocking {
        val cache = AccountCache(MemoryDao(), Gson())
        cache.merge(1, CACHE_HABITS, listOf(Row(1, 1), Row(2, 2)), { it.owner }, { it.id })
        cache.refreshModule(1, CACHE_HABITS, listOf(Row(3, 2)), { it.owner }, { it.id }) { false }
        assertEquals(listOf(2L to "3"), owners(cache, 1, CACHE_HABITS))
    }

    @Test fun purgeOwnerRemovesOnlyThatMemberAndNeverOwnRows() = runBlocking {
        val cache = AccountCache(MemoryDao(), Gson())
        cache.merge(1, CACHE_TASKS, listOf(Row(1, 1), Row(2, 2), Row(3, 3)), { it.owner }, { it.id })
        cache.merge(1, CACHE_HABITS, listOf(Row(4, 2)), { it.owner }, { it.id })
        cache.purgeOwner(1, 2, SHARED_CACHE_MODULES)
        assertEquals(listOf(1L to "1", 3L to "3"), owners(cache, 1, CACHE_TASKS))
        assertEquals(emptyList<Pair<Long, String>>(), owners(cache, 1, CACHE_HABITS))
        // A signal about the signed-in member must not erase own offline data.
        cache.purgeOwner(1, 1, SHARED_CACHE_MODULES)
        assertEquals(listOf(1L to "1", 3L to "3"), owners(cache, 1, CACHE_TASKS))
    }

    @Test fun retainCrossOwnersPurgesRevokedModulesAndAbsentMembers() = runBlocking {
        val cache = AccountCache(MemoryDao(), Gson())
        cache.merge(1, CACHE_TASKS, listOf(Row(1, 1), Row(2, 2), Row(3, 3)), { it.owner }, { it.id })
        cache.merge(1, CACHE_PLANNER, listOf(Row(4, 2)), { it.owner }, { it.id })
        // Member 2 may still share tasks only; member 3 no longer viewable
        // at all (revoked, consent paused, or deleted).
        cache.retainCrossOwners(1, SHARED_CACHE_MODULES, mapOf(2L to setOf(CACHE_TASKS)))
        assertEquals(listOf(1L to "1", 2L to "2"), owners(cache, 1, CACHE_TASKS))
        assertEquals(emptyList<Pair<Long, String>>(), owners(cache, 1, CACHE_PLANNER))
    }

    @Test fun purgeCrossUserKeepsOwnRows() = runBlocking {
        val cache = AccountCache(MemoryDao(), Gson())
        cache.merge(1, CACHE_TASKS, listOf(Row(1, 1), Row(2, 2)), { it.owner }, { it.id })
        cache.purgeCrossUser(1, listOf(CACHE_TASKS))
        assertEquals(listOf(1L to "1"), owners(cache, 1, CACHE_TASKS))
    }

    @Test fun unrefreshedSharedRowsExpireButOwnRowsDoNot() = runBlocking {
        val dao = MemoryDao()
        val cache = AccountCache(dao, Gson())
        val stale = System.currentTimeMillis() - AccountCache.SHARED_PERMISSION_TTL_MS - 1_000
        dao.putAll(
            listOf(
                CachedRecord("1:1:$CACHE_TASKS:1", 1, 1, CACHE_TASKS, "1", "{}", stale, false),
                CachedRecord("1:2:$CACHE_TASKS:2", 1, 2, CACHE_TASKS, "2", "{}", stale, true),
                CachedRecord(
                    "1:3:$CACHE_TASKS:3", 1, 3, CACHE_TASKS, "3", "{}",
                    System.currentTimeMillis(), true,
                ),
            ),
        )
        assertEquals(listOf(1L to "1", 3L to "3"), owners(cache, 1, CACHE_TASKS))
    }

    @Test fun cacheWriteIsDiscardedAfterAccountSwitchOrLogout() {
        assertTrue(sameAccount(1L, 1L))
        assertFalse(sameAccount(1L, 2L))
        assertFalse(sameAccount(1L, null))
        assertFalse(sameAccount(null, 1L))
        assertFalse(sameAccount(null, null))
    }

    @Test fun onlyCachedSharingTypesMapToCacheModules() {
        assertEquals(CACHE_TASKS, sharedCacheModuleForType("TASKS"))
        assertEquals(CACHE_PLANNER, sharedCacheModuleForType("planner"))
        assertEquals(CACHE_HABITS, sharedCacheModuleForType(" Habits "))
        assertNull(sharedCacheModuleForType("LOCATION"))
        assertNull(sharedCacheModuleForType("SCREEN_TIME"))
        assertNull(sharedCacheModuleForType(null))
    }
}
