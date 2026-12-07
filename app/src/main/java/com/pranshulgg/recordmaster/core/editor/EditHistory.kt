package com.pranshulgg.recordmaster.core.editor

/**
 * Bounded undo/redo for immutable edit sessions. Only timeline state is stored;
 * PCM and decoded source files are never copied into history.
 */
class EditHistory(initial: EditSession, private val limit: Int = 30) {

    init {
        require(limit >= 2) { "History limit must be at least 2" }
    }

    private val snapshots = mutableListOf(initial)
    private var index = 0

    val current: EditSession get() = snapshots[index]
    val canUndo: Boolean get() = index > 0
    val canRedo: Boolean get() = index < snapshots.lastIndex

    fun commit(next: EditSession) {
        if (next == current) return
        while (index < snapshots.lastIndex) snapshots.removeAt(snapshots.lastIndex)
        snapshots.add(next)
        index = snapshots.lastIndex
        while (snapshots.size > limit) {
            snapshots.removeAt(0)
            index--
        }
    }

    fun undo(): EditSession? {
        if (!canUndo) return null
        index--
        return current
    }

    fun redo(): EditSession? {
        if (!canRedo) return null
        index++
        return current
    }
}
