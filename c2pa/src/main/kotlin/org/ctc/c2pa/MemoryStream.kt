package org.ctc.c2pa

import com.sun.jna.Pointer

internal class MemoryStream(private var data: ByteArray = ByteArray(0)) : AutoCloseable {
    private var size = data.size
    private var position = 0

    // Referenced as fields so the garbage collector keeps them while native code may call them.
    private val read = C2paLibrary.Transfer { _, target, length ->
        val count = minOf(length, (size - position).toLong()).coerceAtLeast(0).toInt()
        target.write(0, data, position, count)
        position += count
        count.toLong()
    }
    private val seek = C2paLibrary.Seek { _, offset, mode ->
        val target = offset + when (mode) {
            0 -> 0
            1 -> position
            else -> size
        }
        if (target in 0..Int.MAX_VALUE) {
            position = target.toInt()
            target
        } else {
            -1
        }
    }
    private val write = C2paLibrary.Transfer { _, source, length ->
        val end = position + length.toInt()
        if (end > data.size) data = data.copyOf(maxOf(end, data.size * 2))
        source.read(0, data, position, length.toInt())
        position = end
        size = maxOf(size, end)
        length
    }
    private val flush = C2paLibrary.Flush { 0 }

    val pointer: Pointer = C2paLibrary.INSTANCE.c2pa_create_stream(null, read, seek, write, flush)
        ?: throw C2paException("Could not create stream")

    fun toByteArray(): ByteArray = data.copyOf(size)

    override fun close() = C2paLibrary.INSTANCE.c2pa_release_stream(pointer)
}
