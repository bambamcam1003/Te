package com.rawnet.viewer.data

import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.rawnet.viewer.util.PcapWriter

/**
 * Buffers packet inserts off the capture hot path: CaptureVpnService calls [enqueue] from its
 * packet-forwarding loop, and a background coroutine batches those into Room writes so DB I/O
 * never blocks relaying traffic. Storage is capped to [MAX_STORED_PACKETS] as a rolling window.
 */
class PacketRepository(private val dao: PacketDao) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<PacketEntity>(capacity = Channel.UNLIMITED)

    init {
        scope.launch { flushLoop() }
    }

    fun enqueue(entity: PacketEntity) {
        queue.trySend(entity)
    }

    private suspend fun flushLoop() {
        val buffer = ArrayList<PacketEntity>(256)
        while (true) {
            buffer.add(queue.receive())
            while (buffer.size < BATCH_LIMIT) {
                val next = queue.tryReceive().getOrNull() ?: break
                buffer.add(next)
            }
            dao.insertAll(buffer)
            dao.trimToLast(MAX_STORED_PACKETS)
            buffer.clear()
            delay(FLUSH_INTERVAL_MS)
        }
    }

    fun observeRecent(limit: Int = MAX_STORED_PACKETS): Flow<List<PacketEntity>> =
        dao.observeLatestDesc(limit).map { it.asReversed() }

    fun observeCount(): Flow<Int> = dao.observeCount()

    suspend fun clear() = dao.clearAll()

    suspend fun exportPcap(out: OutputStream) {
        val writer = PcapWriter(out)
        writer.writeGlobalHeader()
        for (packet in dao.getAllForExport()) {
            writer.writePacket(packet.timestamp, packet.data)
        }
    }

    companion object {
        const val MAX_STORED_PACKETS = 5000
        private const val BATCH_LIMIT = 500
        private const val FLUSH_INTERVAL_MS = 150L
    }
}
