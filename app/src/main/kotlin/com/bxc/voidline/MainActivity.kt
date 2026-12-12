package com.bxc.voidline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.designsystem.theme.VoidlineTheme
import com.bxc.voidline.nav.BxcNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoidlineTheme {
                Box(Modifier.fillMaxSize().background(Void.Black).safeDrawingPadding()) {
                    BxcNavHost()
                }
            }
        }
    }
}
