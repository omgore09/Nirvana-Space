package com.omgore.nirvanaspace

import android.app.Application
import com.omgore.nirvanaspace.core.common.AppContainer
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class NirvanaSpaceApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch {
            container.currentSettings.collectLatest { settings ->
                container.callStateMonitor.syncWithSettings(settings)
            }
        }
    }
}
