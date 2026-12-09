package dev.lacruzjs.sobreio.ui.undo

/**
 * The list with [item] in it exactly once: what an Undo or a failed commit puts back. A reload may already have brought
 * the item back, and a lazy list with two rows of the same key closes the app.
 */
fun <T, K> List<T>.plusOnce(item: T, key: (T) -> K): List<T> {
    val itemKey = key(item)
    return filterNot { key(it) == itemKey } + item
}
