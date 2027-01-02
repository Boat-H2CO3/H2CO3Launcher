package org.koishi.launcher.h2co3.compose.event

import androidx.compose.runtime.mutableStateListOf

/**
 * FIFO queue for in-composition dialogs backed by a Compose SnapshotStateList.
 * Pure Kotlin/JVM logic, safe to unit-test without an Android device.
 */
class H2CO3DialogQueue<T> {

    private val backing = mutableStateListOf<T>()

    val size: Int
        get() = backing.size

    val isEmpty: Boolean
        get() = backing.isEmpty()

    val current: T?
        get() = backing.firstOrNull()

    fun enqueue(item: T) {
        backing.add(item)
    }

    fun dismissCurrent(): T? {
        if (backing.isEmpty()) return null
        backing.removeAt(0)
        return current
    }

    fun remove(item: T): Boolean = backing.remove(item)

    fun clear() {
        backing.clear()
    }
}
