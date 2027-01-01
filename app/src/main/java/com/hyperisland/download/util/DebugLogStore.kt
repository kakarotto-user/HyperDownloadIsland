package com.hyperisland.download.util

import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

object DebugLogStore {
    private const val MAX_ENTRIES = 30
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun log(tag: String, message: String) {
        val line = "[${timeFormat.format(Date())}] $tag: $message"
        if (entries.size >= MAX_ENTRIES) {
            entries.removeFirst()
        }
        entries.addLast(line)
        listeners.forEach { it.invoke() }
    }

    @Synchronized
    fun getLogText(): String {
        if (entries.isEmpty()) return "Chưa có sự kiện tải xuống nào..."
        return entries.reversed().joinToString("\n")
    }

    @Synchronized
    fun clear() {
        entries.clear()
        listeners.forEach { it.invoke() }
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }
}
