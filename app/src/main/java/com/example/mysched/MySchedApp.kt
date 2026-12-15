package com.example.mysched

import android.app.Application
import com.example.mysched.data.ScheduleDatabase
import com.example.mysched.data.ScheduleRepository
import com.example.mysched.data.prefs.AppPrefs

/**
 * Application que expone un [ScheduleRepository] único para toda la app
 * y carga las [AppPrefs] al iniciar (tema + formato de hora).
 */
class MySchedApp : Application() {

    val repository: ScheduleRepository by lazy {
        ScheduleRepository(ScheduleDatabase.get(this))
    }

    override fun onCreate() {
        super.onCreate()
        AppPrefs.load(this)
    }

    companion object {
        fun from(app: Application): MySchedApp = app as MySchedApp
    }
}
