package dev.lacruzjs.sobreio.data.cache

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * How many times the data the app shows may have changed: [QueryCache] bumps it on every invalidation (a write, a
 * realtime notice) and when it is cleared (a change of user). A screen's load that started at the current value is
 * still reading up-to-date data, so asking for the same load again need not cancel it (`ui/loading/ScreenLoad`).
 */
object DataVersion {
    private val value = MutableStateFlow(0L)

    val current: Long get() = value.value

    fun bump() = value.update { it + 1 }
}
