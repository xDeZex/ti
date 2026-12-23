package orrery.testkit

import orrery.store.Clock

/** Stands still until a test moves [time]. */
class FakeClock(var time: Long) : Clock {
    override fun now(): Long = time
}
