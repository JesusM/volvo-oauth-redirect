package com.jesusm.volcontroller.android

import android.app.Application
import com.jesusm.volcontroller.AppGraph
import com.jesusm.volcontroller.BuildConfig
import com.jesusm.volcontroller.VolvoConfig
import com.jesusm.volcontroller.data.EncryptedPreferencesStore

class VolControllerApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(
            config = VolvoConfig(
                clientId = BuildConfig.VOLVO_CLIENT_ID,
                clientSecret = BuildConfig.VOLVO_CLIENT_SECRET,
                apiKey = BuildConfig.VOLVO_API_KEY,
            ),
            store = EncryptedPreferencesStore(this),
        )
    }
}
