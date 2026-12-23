package orrery.app

import android.app.Application

class App : Application() {
    val graph by lazy { AppGraph(this) }
}
