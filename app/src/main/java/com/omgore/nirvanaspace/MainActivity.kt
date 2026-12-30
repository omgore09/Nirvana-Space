package com.omgore.nirvanaspace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.design.NirvanaSpaceTheme
import com.omgore.nirvanaspace.navigation.NirvanaNavHost

class MainActivity : ComponentActivity() {

    private val container get() = (application as NirvanaSpaceApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by container.currentSettings.collectAsStateWithLifecycle()
            NirvanaSpaceTheme(
                themeMode = settings.themeMode,
                accentPalette = settings.accentPalette,
                animationIntensity = settings.animationIntensity,
                hapticsEnabled = settings.hapticsEnabled
            ) {
                NirvanaNavHost(container = container)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.deviceRepository.startMonitoring()
        container.audioRepository.startMonitoring()
    }

    override fun onResume() {
        super.onResume()
        container.syncCallStateMonitor()
        container.voiceAssistantController.refreshPermissionState()
        container.deviceRepository.refresh()
        container.audioRepository.refresh()
    }

    override fun onStop() {
        container.deviceRepository.stopMonitoring()
        container.audioRepository.stopMonitoring()
        if (!isChangingConfigurations) {
            container.voiceAssistantController.stopListening()
        }
        super.onStop()
    }
}
