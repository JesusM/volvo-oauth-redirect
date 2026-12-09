package com.jesusm.volcontroller

import com.jesusm.volcontroller.api.VolvoApi
import com.jesusm.volcontroller.auth.AuthManager
import com.jesusm.volcontroller.data.KeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The app's long-lived objects. Create one per process and keep it for the app's lifetime. */
class AppGraph(config: VolvoConfig, store: KeyValueStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val httpClient = VolvoApi.createHttpClient()

    val auth = AuthManager(config, store, httpClient)
    val api = VolvoApi(config, httpClient, auth::accessToken)

    /** Call with every `com.jesusm.volcontroller://` link the platform hands to the app. */
    fun handleAppLink(uri: String) {
        scope.launch { auth.completeSignIn(uri) }
    }
}
