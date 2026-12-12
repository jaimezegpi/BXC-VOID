package com.bxc.voidline.feature.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bxc.voidline.AppState
import com.bxc.voidline.data.model.AssetType
import com.bxc.voidline.designsystem.components.*
import com.bxc.voidline.feature.AssetThumb
import com.bxc.voidline.nav.Routes

@Composable
fun GalleryScreen(app: AppState, go: (String) -> Unit, back: () -> Unit) {
    val ctx by app.store.context.collectAsStateWithLifecycle()
    val all by app.store.assets.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val list = app.store.assetsFor(ctx).let { l ->
        when (tab) { 1 -> l.filter { it.type == AssetType.PHOTO }; 2 -> l.filter { it.type == AssetType.VIDEO }; 3 -> l.filter { it.favorite }; else -> l }
    }
    ConsoleScreen("Galería", ctx.label, "07", onBack = back) {
        Row(Modifier.padding(horizontal = 8.dp)) {
            SegmentedTabs(listOf("Todo", "Fotos", "Videos", "Favoritos"), tab, { tab = it })
            Spacer(Modifier.weight(1f))
            VoidButton("Biblioteca", { go(Routes.LIBRARY) }, Modifier.padding(8.dp))
        }
        if (all.isEmpty() || list.isEmpty()) StateView(UiState.EMPTY, "No hay capturas en este contexto.", actionLabel = "Abrir cámara", onAction = back)
        else LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.id }) { a -> AssetThumb(a, showTitle = false) { go(Routes.result(a.id)) } }
        }
    }
}
