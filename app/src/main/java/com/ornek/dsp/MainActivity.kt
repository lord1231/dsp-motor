package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var premiumUi: PremiumUi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        premiumUi = PremiumUi(
            activity = this,
            prefs = prefs,
            isServiceRunning = { DspService.active },
            onStart = {
                startForegroundService(Intent(this, DspService::class.java))
            },
            onStop = {
                stopService(Intent(this, DspService::class.java))
            }
        )
        setContentView(premiumUi.create())
    }

    override fun onResume() {
        super.onResume()
        if (::premiumUi.isInitialized) premiumUi.refresh()
    }
}
