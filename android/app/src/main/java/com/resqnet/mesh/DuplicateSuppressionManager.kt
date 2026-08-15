package com.resqnet.mesh

import com.resqnet.database.dao.ProcessedPacketCacheDao
import com.resqnet.database.entities.ProcessedPacketCacheEntity
import com.resqnet.models.MeshPacket
import com.resqnet.utils.PacketHasher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Prevents infinite flooding by tracking recently processed packet IDs and hashes.
 * Uses in-memory LRU cache backed by Room for persistence across restarts.
 */
class DuplicateSuppressionManager(
    private val cacheDao: ProcessedPacketCacheDao,
    private val cacheTtlMs: Long = 3600_000L // 1 hour
) {
    private val memoryCache = LinkedHashMap<String, Long>(256, 0.75f, true)
    private val mutex = Mutex()

    suspend fun isDuplicate(packet: MeshPacket): Boolean {
        val hash = packet.payloadHash.ifEmpty { PacketHasher.hash(packet) }
        return mutex.withLock {
            if (memoryCache.containsKey(packet.messageId)) return@withLock true
            cacheDao.isDuplicate(packet.messageId, hash)
        }
    }

    suspend fun markProcessed(packet: MeshPacket) {
        val hash = packet.payloadHash.ifEmpty { PacketHasher.hash(packet) }
        val now = System.currentTimeMillis()
        mutex.withLock {
            memoryCache[packet.messageId] = now
            if (memoryCache.size > 500) {
                memoryCache.entries.take(100).forEach { memoryCache.remove(it.key) }
            }
        }
        cacheDao.insert(
            ProcessedPacketCacheEntity(
                messageId = packet.messageId,
                payloadHash = hash,
                processedAt = now
            )
        )
    }

    suspend fun purgeExpired() {
        cacheDao.purgeOlderThan(System.currentTimeMillis() - cacheTtlMs)
    }
}
