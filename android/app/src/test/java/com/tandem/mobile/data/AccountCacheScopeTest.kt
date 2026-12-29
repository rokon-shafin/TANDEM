package com.tandem.mobile.data

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountCacheScopeTest {
    private class MemoryDao : CacheDao {
        private val rows = mutableMapOf<String, CachedRecord>()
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

    private data class Row(val id: Long, val owner: Long, val date: String)

    @Test fun replacingOneDatePreservesOtherDatesAndAccounts() = runBlocking {
        val gson = Gson()
        val cache = AccountCache(MemoryDao(), gson)
        val rows = listOf(Row(1, 1, "2026-12-29"), Row(1, 1, "2026-12-30"))
        fun key(row: Row) = "${row.date}:${row.id}"
        cache.merge(1, "planner", rows, { it.owner }, ::key)
        cache.merge(2, "planner", listOf(Row(2, 2, "2026-12-29")), { it.owner }, ::key)
        cache.replaceModule(1, "planner", emptyList<Row>(), { it.owner }, ::key) {
            gson.fromJson(it.payload, Row::class.java).date == "2026-12-29"
        }
        assertEquals(listOf("2026-12-30:1"), cache.read(1, "planner").map { it.recordId })
        assertEquals(listOf("2026-12-29:2"), cache.read(2, "planner").map { it.recordId })
    }
}
