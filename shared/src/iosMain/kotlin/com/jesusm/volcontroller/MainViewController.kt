package com.jesusm.volcontroller

import androidx.compose.ui.window.ComposeUIViewController
import com.jesusm.volcontroller.data.UserDefaultsStore
import com.jesusm.volcontroller.ui.App
import platform.UIKit.UIViewController

/** Builds the app's objects from the values in the Xcode project's Info.plist. */
fun createAppGraph(clientId: String, clientSecret: String, apiKey: String, redirectUri: String): AppGraph =
    AppGraph(
        config = VolvoConfig(clientId = clientId, clientSecret = clientSecret, apiKey = apiKey, redirectUri = redirectUri),
        store = UserDefaultsStore(),
    )

fun MainViewController(graph: AppGraph): UIViewController = ComposeUIViewController { App(graph) }
