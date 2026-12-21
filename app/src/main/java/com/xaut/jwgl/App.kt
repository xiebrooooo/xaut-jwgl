package com.xaut.jwgl

import android.app.Application
import com.xaut.jwgl.data.JwglRepository
import com.xaut.jwgl.data.UpdateTaskStore

class App : Application() {
    lateinit var repository: JwglRepository
        private set

    override fun onCreate() {
        super.onCreate()
        UpdateTaskStore.init(this)
        repository = JwglRepository(this)
    }
}
