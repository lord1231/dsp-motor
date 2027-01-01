package com.ornek.dsp

import android.app.Activity
import android.graphics.Color
import android.os.Bundle

class MainActivity : Activity() {
    private lateinit var ui: StudioUi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(6, 12, 22)
        requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        ui = StudioUi(this, getSharedPreferences("eq", MODE_PRIVATE))
        EqLayout.attach(ui.view) { ui.render() }
        setContentView(ui.view)
        if (savedInstanceState == null) Updater.check(this)
    }

    override fun onResume() {
        super.onResume()
        ui.render()
    }
}
