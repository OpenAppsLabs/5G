package com.openappslabs.fiveg

import android.app.Application
import com.openappslabs.fiveg.data.preferences.AppPreferencesRepository
import com.openappslabs.fiveg.shizuku.NetworkController
import com.openappslabs.fiveg.shizuku.ShizukuManager

class FiveGApplication : Application() {

    val preferencesRepository: AppPreferencesRepository by lazy {
        AppPreferencesRepository(this)
    }

    val shizukuManager: ShizukuManager by lazy {
        ShizukuManager(this)
    }

    val networkController: NetworkController by lazy {
        NetworkController(
            preferencesRepository = preferencesRepository,
            shizukuManager = shizukuManager,
        )
    }
}
