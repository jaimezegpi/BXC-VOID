package com.bxc.voidline.feature

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bxc.voidline.data.model.Asset
import com.bxc.voidline.data.model.AssetType
import com.bxc.voidline.designsystem.art.GenerativeArt
import com.bxc.voidline.designsystem.components.MockBadge
import com.bxc.voidline.designsystem.components.StatusChip
import com.bxc.voidline.designsystem.theme.Void

/** Newest real file of an asset (latest AI version if any, else the original). */
val Asset.displayUri: String? get() = versions.lastOrNull { it.uri != null }?.uri ?: uri

/** Thumbnail for an asset. Real captures show their metadata; sample data shows placeholder art. */
@Composable
fun AssetThumb(asset: Asset, modifier: Modifier = Modifier, showTitle: Boolean = true, onClick: () -> Unit) {
    Column(modifier.border(1.dp, Void.Line).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
            val shown = asset.displayUri
            if (shown != null) AssetImage(asset, Modifier.fillMaxSize(), uriOverride = shown, maxSide = 480)
            else GenerativeArt(asset.art, Modifier.fillMaxSize(), seed = asset.id.hashCode())
            Row(Modifier.align(Alignment.TopEnd).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (asset.favorite) Icon(Icons.Outlined.Star, "Favorito", tint = Void.Text, modifier = Modifier.size(14.dp))
                if (asset.type == AssetType.VIDEO) Icon(Icons.Outlined.Videocam, "Video", tint = Void.Text, modifier = Modifier.size(14.dp))
            }
            Row(Modifier.align(Alignment.BottomStart).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (asset.isMock) MockBadge()
                if (asset.derivedCount > 0) StatusChip("+${asset.derivedCount} v")
            }
        }
        if (showTitle) Text(asset.title, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall, color = Void.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Loads a real capture from a content URI (downsampled). Falls back to placeholder art. */
@Composable
fun AssetImage(asset: Asset, modifier: Modifier = Modifier, uriOverride: String? = null, maxSide: Int = 1600) {
    val uri = uriOverride ?: asset.uri
    if (uri == null) { GenerativeArt(asset.art, modifier, seed = asset.id.hashCode()); return }
    val context = androidx.compose.ui.platform.LocalContext.current
    val bmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, uri) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                if (MediaIO.isVideo(context, uri)) return@runCatching MediaIO.videoFrame(context, uri)
                val u = android.net.Uri.parse(uri)
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
                context.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
            }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), asset.title, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else GenerativeArt(asset.art, modifier, seed = asset.id.hashCode())
}
