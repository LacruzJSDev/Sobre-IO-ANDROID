package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.domain.model.AppLink

/**
 * Website addresses the app opens (D-60). Failures are [dev.lacruzjs.sobreio.domain.error.AppError]s; callers treat a
 * failure (outage, a database without D-60) as "no link": the help entries just do not show.
 */
interface AppLinksRepository {

    /** The help (frequently asked questions) page, or null when none is published. */
    suspend fun getFaq(): Result<AppLink?>
}
