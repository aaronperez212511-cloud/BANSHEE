package com.banshee.android.core.seismic

/**
 * Buffer circular de tamaño fijo para almacenamiento de muestras del acelerómetro.
 * Thread-safe para escritura desde el callback del sensor y lectura desde la coroutine de procesamiento.
 */
class CircularBuffer(private val capacity: Int) {

    private val buffer = DoubleArray(capacity)
    private var writeIndex = 0
    private var count = 0

    @Synchronized
    fun add(value: Double) {
        buffer[writeIndex] = value
        writeIndex = (writeIndex + 1) % capacity
        if (count < capacity) count++
    }

    @Synchronized
    fun toArray(): DoubleArray {
        if (count < capacity) return buffer.copyOf(count)
        val result = DoubleArray(capacity)
        val readStart = writeIndex
        for (i in 0 until capacity) {
            result[i] = buffer[(readStart + i) % capacity]
        }
        return result
    }

    @Synchronized
    fun isFull(): Boolean = count >= capacity

    @Synchronized
    fun size(): Int = count

    @Synchronized
    fun clear() {
        buffer.fill(0.0)
        writeIndex = 0
        count = 0
    }
}
