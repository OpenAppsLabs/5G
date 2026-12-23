package com.openappslabs.fiveg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.openappslabs.fiveg.ui.components.ToastEffect
import com.openappslabs.fiveg.ui.navigation.AppNavGraph
import com.openappslabs.fiveg.ui.theme._5GTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val networkController = (application as FiveGApplication).networkController

        setContent {
            LifecycleResumeEffect(networkController) {
                networkController.refreshState()
                onPauseOrDispose { }
            }

            ToastEffect(networkController.messages)

            _5GTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavGraph()
                }
            }
        }
    }
}
