package com.xaut.jwgl

import android.app.Application
import com.xaut.jwgl.data.JwglRepository

class App : Application() {
    lateinit var repository: JwglRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = JwglRepository(this)
    }
}
