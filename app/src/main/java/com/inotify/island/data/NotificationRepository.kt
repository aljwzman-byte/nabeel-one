package com.inotify.island.data

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Lightweight in-memory notification store with zero coroutines/AndroidX dependencies.
 */
object NotificationRepository {

    private const val MAX_ITEMS = 60
    private val items = CopyOnWriteArrayList<NotificationItem>()
    private val listeners = CopyOnWriteArrayList<(List<NotificationItem>) -> Unit>()

    fun snapshot(): List<NotificationItem> = items.toList()

    fun count(): Int = items.size

    fun addListener(listener: (List<NotificationItem>) -> Unit) {
        listeners.add(listener)
        listener(items.toList())
    }

    fun removeListener(listener: (List<NotificationItem>) -> Unit) {
        listeners.remove(listener)
    }

    fun add(item: NotificationItem) {
        if (item.key != null) {
            items.removeAll { it.key == item.key }
        }
        items.add(0, item)
        while (items.size > MAX_ITEMS) {
            items.removeAt(items.size - 1)
        }
        notifyListeners()
    }

    fun removeByKey(key: String) {
        val changed = items.removeAll { it.key == key }
        if (changed) notifyListeners()
    }

    fun clear() {
        items.clear()
        notifyListeners()
    }

    private fun notifyListeners() {
        val copy = items.toList()
        for (listener in listeners) {
            listener(copy)
        }
    }
}
