package com.soundhub.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Profiles.init(this)
        BatteryLog.init(this)
        Usage.init(this)
        Bt.init(this)
    }
}
