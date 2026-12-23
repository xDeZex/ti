package orrery.app.platform

import orrery.store.Clock

object SystemClock : Clock {
    override fun now(): Long = System.currentTimeMillis()
}
