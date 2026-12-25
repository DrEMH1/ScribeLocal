package com.scribelocal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.scribelocal.presentation.navigation.ScribeNavGraph
import com.scribelocal.presentation.theme.ScribeTheme
import dagger.hilt.android.AndroidEntryPoint

class PermissionRequester(private val launcher: ActivityResultLauncher<String>) {
    private var pending: ((Boolean) -> Unit)? = null

    fun request(permission: String, onResult: (Boolean) -> Unit) {
        pending = onResult
        launcher.launch(permission)
    }

    fun deliver(granted: Boolean) {
        val callback = pending
        pending = null
        callback?.invoke(granted)
    }
}

val LocalPermissionRequester = staticCompositionLocalOf<PermissionRequester> {
    error("PermissionRequester not provided")
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private lateinit var requester: PermissionRequester

    private val launcher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> requester.deliver(granted) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requester = PermissionRequester(launcher)

        setContent {
            ScribeTheme {
                CompositionLocalProvider(LocalPermissionRequester provides requester) {
                    NotificationPermissionGate()
                    ScribeNavGraph()
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionGate() {
    val context = LocalContext.current
    val requester = LocalPermissionRequester.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requester.request(Manifest.permission.POST_NOTIFICATIONS) { }
        }
    }
}
