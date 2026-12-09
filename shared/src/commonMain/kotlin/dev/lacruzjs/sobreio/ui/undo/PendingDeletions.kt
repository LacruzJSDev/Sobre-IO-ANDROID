package dev.lacruzjs.sobreio.ui.undo

import dev.lacruzjs.sobreio.data.cache.CacheOnlyPass
import kotlinx.coroutines.currentCoroutineContext

/**
 * The rows a screen has hidden while their delete waits for the Undo snackbar or for the write (the "hide now, write
 * later" pattern of [UndoController]). Hiding a row by dropping it from the list in memory is not enough: any read that
 * lands later (a load that was already in flight, a refresh, a page, a realtime notice, a cache paint) replaces the list
 * and brings the row back. So the keys are kept here and **every list the screen publishes goes through [visible]**.
 *
 * Life of a key:
 * - [hiding] adds it when the row is hidden.
 * - An Undo, or a commit that fails (the controller calls `restore`), removes it ([restored]).
 * - A commit that succeeds ([committed]) keeps it: a read that started before the write finished may still answer with
 *   the old row. It is dropped by the first read that started after the commit and asked the database ([visible] with
 *   a ticket from [beginRead]): the database no longer has the row, so there is nothing left to filter. A read in the
 *   cache-only pass does not release it, because the cache keeps the pre-delete answer (stale, but painted) until the
 *   database pass replaces it.
 *
 * One instance per kind of row of a ViewModel, keyed by whatever identifies the row in its list.
 */
class PendingDeletions<K> {
    private val hidden = mutableSetOf<K>()
    private val committedAt = mutableMapOf<K, Long>()
    private var clock = 0L

    /** How many rows are hidden (committed ones that no read has released yet included). */
    val size: Int get() = hidden.size

    /**
     * How many hidden rows a read that began at [readStartedAt] may still count in a total: the ones whose write was not
     * done yet, or finished after the read began.
     */
    fun stillCountedBy(readStartedAt: Long): Int =
        hidden.count { key -> committedAt[key].let { it == null || it > readStartedAt } }

    /** The key is hidden from now on; returns [action] so that its outcome keeps this set in step. */
    fun hiding(key: K, action: UndoableAction): UndoableAction {
        hidden += key
        committedAt -= key
        return UndoableAction(
            message = action.message,
            argument = action.argument,
            amountCents = action.amountCents,
            commit = { action.commit().onSuccess { committed(key) } },
            undo = action.undo,
            restore = {
                restored(key)
                action.restore()
            },
        )
    }

    fun restored(key: K) {
        hidden -= key
        committedAt -= key
    }

    /** The write succeeded. Only the first call counts, so a caller that reloads from its `commit` can mark it before. */
    fun committed(key: K) {
        if (key in hidden && key !in committedAt) committedAt[key] = ++clock
    }

    /** Call when a read starts, before its first request; pass the result to [visible] with that read's answer. */
    fun beginRead(): Long = ++clock

    /** [items] without the hidden rows. A read that began after a commit finished (database pass) releases that key. */
    suspend fun <T> visible(items: List<T>, readStartedAt: Long, key: (T) -> K): List<T> {
        if (hidden.isEmpty()) return items
        if (currentCoroutineContext()[CacheOnlyPass] == null) {
            committedAt.filterValues { it < readStartedAt }.keys.forEach { restored(it) }
        }
        if (hidden.isEmpty()) return items
        return items.filterNot { key(it) in hidden }
    }
}
