package com.openappslabs.fiveg.ui.screens.shizukuscreen

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.openappslabs.fiveg.FiveGApplication
import com.openappslabs.fiveg.data.model.AppControlMode
import com.openappslabs.fiveg.data.model.ShizukuStatus
import com.openappslabs.fiveg.shizuku.NetworkController
import com.openappslabs.fiveg.shizuku.ShizukuManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow

sealed interface ShizukuScreenEffect {
    data class ShowMessage(val message: String) : ShizukuScreenEffect
}

@Stable
interface ShizukuScreenActions {
    fun refreshStatus()
    fun installShizukuFromPlayStore()
    fun installShizukuFromGitHub()
    fun openShizukuApp()
    fun requestPermission()
    fun activateShizukuControlMode()
}

class ShizukuScreenViewModel(
    private val shizukuManager: ShizukuManager,
    private val networkController: NetworkController,
) : ViewModel(), ShizukuScreenActions {

    val status: StateFlow<ShizukuStatus> = shizukuManager.status

    private val _effects = Channel<ShizukuScreenEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    override fun refreshStatus() {
        shizukuManager.refreshStatus()
    }

    override fun installShizukuFromPlayStore() {
        shizukuManager.openShizukuPlayStore()
    }

    override fun installShizukuFromGitHub() {
        shizukuManager.openShizukuGitHub()
    }

    override fun openShizukuApp() {
        if (!shizukuManager.openShizukuApp()) {
            _effects.trySend(ShizukuScreenEffect.ShowMessage("Shizuku app not installed"))
        }
    }

    override fun requestPermission() {
        if (!shizukuManager.requestPermission()) {
            _effects.trySend(ShizukuScreenEffect.ShowMessage("Start Shizuku first"))
        }
    }

    override fun activateShizukuControlMode() {
        networkController.selectControlMode(AppControlMode.SHIZUKU)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FiveGApplication
                return ShizukuScreenViewModel(
                    shizukuManager = app.shizukuManager,
                    networkController = app.networkController,
                ) as T
            }
        }
    }
}
