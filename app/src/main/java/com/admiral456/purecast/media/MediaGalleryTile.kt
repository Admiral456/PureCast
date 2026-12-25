package com.admiral456.purecast.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun MediaGalleryTile(
    file: MediaFile,
    sizeLabel: String,
    isBusy: Boolean,
    isQueued: Boolean,
    canPlayDlna: Boolean,
    canPlayMediaViewer: Boolean,
    canPlayBrowser: Boolean,
    canAddToQueue: Boolean,
    hasSharedQueue: Boolean,
    canAddToSharedQueue: Boolean,
    onRemove: () -> Unit,
    onPlayDlna: () -> Unit,
    onPlayMediaViewer: () -> Unit,
    onPlayBrowser: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToSharedQueue: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showTechnicalInfo by remember(file.uri) { mutableStateOf(false) }
    var technicalInfo by remember(file.uri) { mutableStateOf<MediaTechnicalInfo?>(null) }
    var technicalInfoRequested by remember(file.uri) { mutableStateOf(false) }
    var loadingTechnicalInfo by remember(file.uri) { mutableStateOf(false) }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = file.uri) {
        value = MediaThumbnailLoader.loadLimited(context, file)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        )
    ) {
        Column(
            modifier = Modifier.padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = file.displayName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        if (file.isVideo) "VIDEO" else "FOTO",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (file.isVideo) "VIDEO" else "FOTO",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    file.displayName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(
                    onClick = {
                        showTechnicalInfo = !showTechnicalInfo
                        if (showTechnicalInfo && !technicalInfoRequested) {
                            technicalInfoRequested = true
                            scope.launch {
                                loadingTechnicalInfo = true
                                try {
                                    technicalInfo = MediaInspector.inspectLimited(context, file)
                                } finally {
                                    loadingTechnicalInfo = false
                                }
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                ) { Text("Info", style = MaterialTheme.typography.labelSmall) }
                TextButton(
                    onClick = onRemove,
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                ) { Text("Odebrat", style = MaterialTheme.typography.labelSmall) }
            }
            if (showTechnicalInfo) {
                val summary = technicalInfo?.summary(file.isVideo)
                Text(
                    when {
                        loadingTechnicalInfo -> "Načítám technické údaje…"
                        summary != null -> summary
                        else -> "Technické údaje se nepodařilo přečíst. Soubor můžeš přesto odeslat do TV."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                "${file.mimeType} · $sizeLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (canPlayMediaViewer) {
                Button(
                    onClick = onPlayMediaViewer,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Přehrát v nativním LG přehrávači")
                    }
                }
                if (canPlayDlna) {
                    OutlinedButton(
                        onClick = onPlayDlna,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) { Text("Zkusit DLNA") }
                }
            } else {
                Button(
                    onClick = onPlayDlna,
                    enabled = canPlayDlna && !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Přehrát přímo přes DLNA")
                    }
                }
            }
            if (canPlayBrowser) {
                TextButton(
                    onClick = onPlayBrowser,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text("Nouzově otevřít ve webovém prohlížeči")
                }
            }
            TextButton(
                onClick = onAddToQueue,
                enabled = canAddToQueue,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                Text(if (isQueued) "✓ Ve frontě" else "＋ Přidat do fronty")
            }
            if (hasSharedQueue) {
                TextButton(
                    onClick = onAddToSharedQueue,
                    enabled = canAddToSharedQueue,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) { Text("＋ Sdílet") }
            }
        }
    }
}
