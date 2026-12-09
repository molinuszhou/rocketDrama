package com.dramaflow.app

import android.app.Application
import android.util.Log
import com.dramaflow.app.content.ShortDramaSdkManager

/**
 * Pure short-drama application entry point.
 *
 * Initializes only the content catalog and video player SDK without ad, reward, or attribution SDKs.
 */
class DramaFlowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ShortDramaSdkManager.get(this).initializeIfEnabled { result ->
            when (result) {
                ShortDramaSdkManager.Initialization.Disabled -> Log.w(TAG, "Short-drama SDK is disabled")
                ShortDramaSdkManager.Initialization.Ready -> Log.i(TAG, "Short-drama SDK initialization completed")
                is ShortDramaSdkManager.Initialization.InvalidConfiguration -> Log.w(TAG, result.message)
                is ShortDramaSdkManager.Initialization.Failed -> Log.w(TAG, result.message)
            }
        }
    }

    private companion object {
        const val TAG = "DramaFlowApplication"
    }
}
