package com.sonora.eq

import android.app.Application
import com.sonora.eq.engine.Engine
import com.sonora.eq.model.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Engine.init(this)
    }
}
