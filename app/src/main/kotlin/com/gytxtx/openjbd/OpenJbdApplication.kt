package com.gytxtx.openjbd

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class OpenJbdApplication : Application() {
    @Inject lateinit var connectionManager: BmsConnectionManager

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(connectionManager)
    }
}
