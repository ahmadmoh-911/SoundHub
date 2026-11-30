package com.jamra.soundhub

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Profiles.init(this)
        Bt.init(this)
    }
}
