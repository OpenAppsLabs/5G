package com.openappslabs.fiveg.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

@Composable
fun ToastEffect(messages: Flow<String>) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(messages, lifecycle) {
        var activeToast: Toast? = null
        try {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                messages.collect { message ->
                    activeToast?.cancel()
                    activeToast = Toast.makeText(
                        context,
                        message,
                        Toast.LENGTH_SHORT,
                    ).also { it.show() }
                }
            }
        } finally {
            activeToast?.cancel()
        }
    }
}
