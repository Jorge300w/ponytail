package com.swipeclean.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import com.swipeclean.R
import com.swipeclean.data.MediaItem
import com.swipeclean.data.uri
import kotlin.math.abs
import androidx.media3.common.MediaItem as ExoItem

val CardShape = RoundedCornerShape(28.dp)

/**
 * Tarjeta de un archivo. [progress] va de -1 (eliminar) a 1 (conservar) según el arrastre.
 * Solo la tarjeta [active] reproduce video; la de debajo muestra una miniatura.
 */
@Composable
fun MediaCard(
    item: MediaItem,
    progress: Float,
    active: Boolean,
    muted: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (progress >= 0) KeepGreen else DeleteRed
    Surface(
        modifier = modifier,
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = 6.dp,
        border = if (progress != 0f) BorderStroke(4.dp, tint.copy(alpha = abs(progress))) else null,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (item.isVideo && active) {
                VideoPlayer(item.uri, muted, onToggleMute, Modifier.fillMaxSize())
            } else {
                Picture(item.uri, Modifier.fillMaxSize())
                if (item.isVideo) {
                    Icon(
                        painterResource(R.drawable.ic_play), null, tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(56.dp),
                    )
                }
            }
            if (progress != 0f) {
                SwipeLabel(
                    text = if (progress > 0) "CONSERVAR" else "ELIMINAR",
                    color = tint,
                    modifier = Modifier
                        .align(if (progress > 0) Alignment.TopStart else Alignment.TopEnd)
                        .padding(28.dp)
                        .rotate(if (progress > 0) -12f else 12f)
                        .alpha(abs(progress)),
                )
            }
        }
    }
}

@Composable
private fun SwipeLabel(text: String, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.25f),
        border = BorderStroke(3.dp, color),
    ) {
        Text(
            text, color = color, fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** Imagen (o miniatura de video) con mensaje si el archivo está dañado o ya no existe. */
@Composable
private fun Picture(uri: Uri, modifier: Modifier) {
    var failed by remember(uri) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onError = { failed = true },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed) ErrorText("No se puede mostrar este archivo.\nPuedes deslizarlo igualmente.")
    }
}

@Composable
private fun ErrorText(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(24.dp),
)

/**
 * Video en bucle, silenciado según [muted]; tocar pausa/reanuda.
 * El reproductor se crea por archivo y se libera al salir de la tarjeta.
 */
@Composable
private fun VideoPlayer(uri: Uri, muted: Boolean, onToggleMute: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var failed by remember(uri) { mutableStateOf(false) }
    var playing by remember(uri) { mutableStateOf(true) }
    var firstFrame by remember(uri) { mutableStateOf(false) }
    var aspect by remember(uri) { mutableFloatStateOf(0f) }

    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onRenderedFirstFrame() { firstFrame = true }
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.height > 0) aspect = size.width * size.pixelWidthHeightRatio / size.height
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    // Pausa si la app pasa a segundo plano.
    LifecycleResumeEffect(player) {
        if (playing) player.play()
        onPauseOrDispose { player.pause() }
    }

    Box(
        modifier.clickable(onClickLabel = if (playing) "Pausar" else "Reproducir") {
            playing = !playing
            if (playing) player.play() else player.pause()
        },
        contentAlignment = Alignment.Center,
    ) {
        if (!firstFrame || failed) Picture(uri, Modifier.fillMaxSize())
        if (!failed) {
            key(player) {
                AndroidView(
                    // TextureView (no SurfaceView) para que rote y se mueva junto con la tarjeta.
                    factory = { TextureView(it).also(player::setVideoTextureView) },
                    modifier = if (aspect > 0f) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize(),
                )
            }
        } else {
            ErrorText("Este video no se puede reproducir.")
        }
        if (!playing && !failed) {
            Icon(painterResource(R.drawable.ic_play), "En pausa", tint = Color.White, modifier = Modifier.size(64.dp))
        }
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                .background(Color.Black.copy(alpha = 0.4f), CircleShape),
        ) {
            Icon(
                painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                if (muted) "Activar sonido" else "Silenciar",
                tint = Color.White,
            )
        }
    }
}
