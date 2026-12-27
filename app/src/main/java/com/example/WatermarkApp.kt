package com.example

import android.app.Application
import com.example.data.repository.ServiceLocator

class WatermarkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
    }
}
