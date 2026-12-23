package orrery.store

/** Now, in epoch milliseconds. */
fun interface Clock {
    fun now(): Long
}
