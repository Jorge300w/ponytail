package com.swipeclean.ui

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.swipeclean.R
import com.swipeclean.data.PendingEntity

/** Cuadrícula de pendientes: tocar uno lo saca de la lista. El botón inferior confirma el envío. */
@Composable
fun ReviewScreen(
    pending: List<PendingEntity>,
    busy: Boolean,
    onUnmark: (PendingEntity) -> Unit,
    onSend: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), "Volver") }
            Text("Pendientes (${pending.size})", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            if (pending.isEmpty()) "No hay archivos pendientes."
            else "Toca un archivo para sacarlo de la lista. Volverá a aparecer para que decidas de nuevo.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(pending, key = { it.id }) { p ->
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Sacar de la lista") { onUnmark(p) },
                ) {
                    AsyncImage(
                        model = p.uri,
                        contentDescription = if (p.isVideo) "Video pendiente" else "Foto pendiente",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (p.isVideo) {
                        Icon(
                            painterResource(R.drawable.ic_play), null, tint = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(20.dp),
                        )
                    }
                }
            }
        }
        Button(
            onClick = onSend,
            enabled = pending.isNotEmpty() && !busy,
            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
        ) {
            val size = Formatter.formatShortFileSize(context, pending.sumOf { it.size })
            Text("Enviar ${pending.size} a la papelera · $size", style = MaterialTheme.typography.titleMedium)
        }
    }
}
