package com.abulkhair.wealthlab

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.nav.WealthLabNavHost
import com.abulkhair.wealthlab.ui.screens.OnboardingScreen
import com.abulkhair.wealthlab.ui.screens.LockScreen
import com.abulkhair.wealthlab.ui.theme.WealthLabTheme
import com.abulkhair.wealthlab.widget.WidgetRefresh

/**
 * Single activity. The routing decision is explicit and testable:
 *  - no space yet → onboarding
 *  - app lock enabled → lock screen
 *  - otherwise → the 5-tab shell
 * Deep links (widget, reminders, assistant answers) arrive as `wealthlab://<route>` and are handed
 * to the navigation host so a notification opens the exact entity (B6).
 */
class MainActivity : ComponentActivity() {

    private var pendingRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingRoute = intent?.data?.let { routeOf(it) }
        setContent {
            val vm: AppViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.prefs.appLockEnabled) { if (state.prefs.appLockEnabled) vm.requireLock() }

            val profileTheme = state.activeProfile?.themeId?.let { com.abulkhair.wealthlab.ui.theme.ThemeCatalogue.byId(it) }
            WealthLabTheme(
                spec = profileTheme ?: state.theme,
                arabic = state.arabic,
                easternDigits = state.prefs.easternDigits,
                hideAmounts = state.prefs.hideAmounts
            ) {
                Surface(Modifier.fillMaxSize()) {
                    val route = remember { pendingRoute }
                    when {
                        !state.prefs.onboardingDone || state.prefs.activeProfileId == 0L -> OnboardingScreen(vm, state)
                        state.lockscreen -> LockScreen(vm, state)
                        else -> WealthLabNavHost(vm, state, initialRoute = route) { pendingRoute = null }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        pendingRoute = intent.data?.let { routeOf(it) }
    }

    override fun onResume() {
        super.onResume()
        // refresh the widget whenever the user comes back to the app after using it elsewhere
        WidgetRefresh.request(this)
    }

    private fun routeOf(uri: Uri): String? {
        if (uri.scheme != "wealthlab") return null
        val path = uri.host + (uri.path ?: "")
        return path.trim('/').ifBlank { null }
    }
}
