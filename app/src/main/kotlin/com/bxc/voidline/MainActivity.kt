package com.bxc.voidline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.bxc.voidline.designsystem.components.StateView
import com.bxc.voidline.designsystem.components.UiState
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.designsystem.theme.VoidlineTheme
import com.bxc.voidline.nav.BxcNavHost
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

class MainActivity : ComponentActivity() {
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as BxcApp).appState
        setContent {
            VoidlineTheme {
                LaunchedEffect(Unit) { if (!app.restored) app.restore() }
                LaunchedEffect(app.restored) {
                    if (app.restored) snapshotFlow { app.prefsJson() }.distinctUntilChanged().drop(1).debounce(400).collect { app.savePrefs(it) }
                }
                // Insets are applied per screen: the camera draws its preview edge to edge.
                Box(Modifier.fillMaxSize().background(Void.Black)) {
                    if (app.restored) BxcNavHost(app = app)
                    else StateView(UiState.LOADING, "Cargando biblioteca local…")
                }
            }
        }
    }
}
