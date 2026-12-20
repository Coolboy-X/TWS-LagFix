package com.latencyremover

import android.app.Application
import com.latencyremover.data.AppContainer

class TwsLagFixApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
