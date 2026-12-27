package com.example.data

import kotlinx.coroutines.flow.Flow

class NetToolsRepository(
    private val historyDao: TestHistoryDao,
    private val dnsMetaDao: DnsProviderMetaDao
) {
    val history: Flow<List<TestHistoryEntity>> = historyDao.observeHistory()
    val dnsMeta: Flow<List<DnsProviderMetaEntity>> = dnsMetaDao.observeAll()

    suspend fun addHistory(
        type: String,
        title: String,
        summary: String,
        details: String
    ) {
        historyDao.insert(
            TestHistoryEntity(
                type = type,
                title = title,
                summary = summary,
                details = details
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }

    suspend fun toggleFavoriteDns(providerId: String) {
        val current = dnsMetaDao.getById(providerId) ?: DnsProviderMetaEntity(providerId)
        dnsMetaDao.upsert(current.copy(isFavorite = !current.isFavorite))
    }

    suspend fun markDnsUsed(providerId: String) {
        val current = dnsMetaDao.getById(providerId) ?: DnsProviderMetaEntity(providerId)
        dnsMetaDao.upsert(current.copy(lastUsedAtMillis = System.currentTimeMillis()))
    }

    suspend fun saveDnsLatency(providerId: String, latencyMs: Long) {
        val current = dnsMetaDao.getById(providerId) ?: DnsProviderMetaEntity(providerId)
        dnsMetaDao.upsert(current.copy(lastLatencyMs = latencyMs))
    }
}
