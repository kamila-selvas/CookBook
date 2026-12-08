package com.example.cookbook

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.cookbook.di.NetworkModule
import com.example.cookbook.domain.usecase.IsLoggedInUseCase
import com.example.cookbook.domain.usecase.ObserveSessionExpiredUseCase
import com.example.cookbook.ui.navigation.AppNavHost
import com.example.cookbook.ui.navigation.Screen
import com.example.cookbook.ui.theme.CookBookTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var isLoggedInUseCase: IsLoggedInUseCase

    @Inject
    lateinit var observeSessionExpiredUseCase: ObserveSessionExpiredUseCase

    private var isReadyForNetwork by mutableStateOf(false)
    private var showLocalNetworkDeniedBanner by mutableStateOf(false)
    private var waitingLocalNetworkResult = false

    private val permissionPrefs by lazy {
        getSharedPreferences(PREFS_PERMISSION_STATE, MODE_PRIVATE)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // El flujo de la app continúa con normalidad independientemente de la respuesta
    }

    private val localNetworkPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        waitingLocalNetworkResult = false
        permissionPrefs.edit().putBoolean(KEY_LOCAL_NETWORK_ASKED, true).apply()
        showLocalNetworkDeniedBanner = !isGranted
        isReadyForNetwork = true
        requestNotificationPermissionIfNeeded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        waitingLocalNetworkResult =
            savedInstanceState?.getBoolean(KEY_WAITING_LOCAL_NETWORK_RESULT, false) ?: false

        prepareLocalNetworkPermissionBeforeConnect()

        val startDestination = if (isLoggedInUseCase()) {
            Screen.RecipeList.route
        } else {
            Screen.Login.route
        }

        setContent {
            CookBookTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (!isReadyForNetwork) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (showLocalNetworkDeniedBanner) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Permiso de red local denegado. La app funcionará sin conexión al servidor local.",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { showLocalNetworkDeniedBanner = false }
                                        ) {
                                            Text("Entendido")
                                        }
                                    }
                                }
                            }
                            AppNavHost(
                                modifier = Modifier.weight(1f),
                                startDestination = startDestination,
                                observeSessionExpiredUseCase = observeSessionExpiredUseCase
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (showLocalNetworkDeniedBanner && hasLocalNetworkPermission()) {
            showLocalNetworkDeniedBanner = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_WAITING_LOCAL_NETWORK_RESULT, waitingLocalNetworkResult)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Actualiza el Intent sin recrear la actividad ni reiniciar el Back Stack
        setIntent(intent)
    }

    private fun prepareLocalNetworkPermissionBeforeConnect() {
        if (!requiresLocalNetworkPermission() || hasLocalNetworkPermission()) {
            isReadyForNetwork = true
            showLocalNetworkDeniedBanner = false
            requestNotificationPermissionIfNeeded()
            return
        }

        val alreadyAsked = permissionPrefs.getBoolean(KEY_LOCAL_NETWORK_ASKED, false)
        if (alreadyAsked) {
            isReadyForNetwork = true
            showLocalNetworkDeniedBanner = true
            requestNotificationPermissionIfNeeded()
            return
        }

        isReadyForNetwork = false
        if (!waitingLocalNetworkResult) {
            waitingLocalNetworkResult = true
            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    private fun requiresLocalNetworkPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            isLocalBackendUrl(NetworkModule.resolveBaseUrl())
    }

    private fun hasLocalNetworkPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_LOCAL_NETWORK
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isLocalBackendUrl(baseUrl: String): Boolean {
        val host = runCatching { Uri.parse(baseUrl).host?.lowercase() }.getOrNull() ?: return false
        return host == "10.0.2.2" ||
            host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            isPrivate172Host(host)
    }

    private fun isPrivate172Host(host: String): Boolean {
        if (!host.startsWith("172.")) return false
        val secondOctet = host.removePrefix("172.").substringBefore('.').toIntOrNull() ?: return false
        return secondOctet in 16..31
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!isGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private companion object {
        const val PREFS_PERMISSION_STATE = "cookbook_permission_state"
        const val KEY_LOCAL_NETWORK_ASKED = "local_network_asked"
        const val KEY_WAITING_LOCAL_NETWORK_RESULT = "waiting_local_network_result"
    }
}
