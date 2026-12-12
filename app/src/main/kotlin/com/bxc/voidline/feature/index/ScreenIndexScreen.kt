package com.bxc.voidline.feature.index

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bxc.voidline.designsystem.components.ConsoleScreen
import com.bxc.voidline.designsystem.components.VoidCard
import com.bxc.voidline.designsystem.theme.Void
import com.bxc.voidline.nav.SCREEN_INDEX

/** Prototype-only: jump to any screen by its VOIDLINE reference ID. */
@Composable
fun ScreenIndexScreen(go: (String) -> Unit, back: () -> Unit) {
    ConsoleScreen("Índice de pantallas", "Prototipo", onBack = back) {
        LazyVerticalGrid(GridCells.Adaptive(220.dp), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(SCREEN_INDEX) { s ->
                VoidCard(onClick = { go(s.route) }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(s.id, style = MaterialTheme.typography.headlineSmall, color = Void.Text)
                        Text(s.name, style = MaterialTheme.typography.labelSmall, color = Void.TextDim)
                    }
                }
            }
        }
    }
}
