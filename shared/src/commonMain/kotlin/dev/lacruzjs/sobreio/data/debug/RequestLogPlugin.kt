package dev.lacruzjs.sobreio.data.debug

import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource

/**
 * Installed on the Supabase HTTP client: reports every request to [observer] with its duration, measured around the
 * whole exchange, and the size the server declared. A request that fails without an answer is reported with
 * [RequestLog.FAILED], one the app stopped waiting for (the screen loaded again or closed) with [RequestLog.CANCELLED].
 */
fun requestLogPlugin(observer: RequestObserver) = createClientPlugin("SobreioRequestLog") {
    on(Send) { request ->
        val target = describeRequest(request.method.value, request.url.build().encodedPath)
        val startedAt = TimeSource.Monotonic.markNow()
        val call = try {
            proceed(request)
        } catch (e: CancellationException) {
            observer.request(target, RequestLog.CANCELLED, startedAt.elapsedNow(), null)
            throw e
        } catch (e: Throwable) {
            observer.request(target, RequestLog.FAILED, startedAt.elapsedNow(), null)
            throw e
        }
        observer.request(
            target,
            call.response.status.value,
            startedAt.elapsedNow(),
            call.response.headers[HttpHeaders.ContentLength]?.toLongOrNull(),
        )
        call
    }
}
