package orrery.store

import okio.Source

fun interface Http {
    /**
     * The body of a successful GET, for the caller to read and close. Blocks.
     *
     * @throws okio.IOException when offline and for every answer but 200
     */
    fun get(url: String): Source
}
