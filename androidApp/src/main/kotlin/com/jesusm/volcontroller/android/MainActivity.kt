package com.jesusm.volcontroller.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jesusm.volcontroller.ui.App

class MainActivity : ComponentActivity() {
    private val graph get() = (application as VolControllerApplication).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A link that started the activity; not again when the activity is recreated.
        if (savedInstanceState == null) handleLink(intent)
        setContent { App(graph) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(graph::handleAppLink)
    }
}
