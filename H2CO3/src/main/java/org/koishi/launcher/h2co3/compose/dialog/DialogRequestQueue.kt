package org.koishi.launcher.h2co3.compose.dialog

import androidx.compose.runtime.mutableStateListOf

/**
 * Pure queue core for compose-tree dialog requests. Kept free of Android
 * framework types so FIFO/dedup/removal contracts are JVM unit-testable.
 */
class DialogRequestQueue<T> {

    private val _items = mutableStateListOf<T>()
    val items: List<T>
        get() = _items

    fun addUnique(item: T): Boolean {
        if (_items.contains(item)) return false
        _items.add(item)
        return true
    }

    fun remove(item: T): Boolean = _items.remove(item)

    fun contains(item: T): Boolean = _items.contains(item)

    val size: Int
        get() = _items.size

    fun clear() {
        _items.clear()
    }
}
