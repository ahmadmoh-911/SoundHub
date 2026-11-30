package com.jamra.soundhub

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AppRoot(onGranted = ::onGranted)
                }
            }
        }
    }

    private fun onGranted() {
        Bt.onPermissionsGranted()
        try {
            ContextCompat.startForegroundService(this, Intent(this, SoundService::class.java))
        } catch (_: Throwable) {
        }
    }

    override fun onResume() {
        super.onResume()
        if (Bt.hasConnectPerm()) Bt.refresh()
    }
}
