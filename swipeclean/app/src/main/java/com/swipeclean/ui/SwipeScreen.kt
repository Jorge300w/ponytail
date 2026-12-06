package com.swipeclean.ui

import android.os.Build
import android.text.format.Formatter
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.swipeclean.R
import com.swipeclean.data.MediaItem
import com.swipeclean.data.Mode
import com.swipeclean.data.PendingEntity
import com.swipeclean.data.uri
import com.swipeclean.util.Feedback
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeScreen(
    vm: SwipeViewModel,
    state: UiState,
    pending: List<PendingEntity>,
    partial: Boolean,
    onPickMore: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val feedback = remember { Feedback(context) }
    DisposableEffect(Unit) { onDispose { feedback.release() } }

    var muted by rememberSaveable { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    val pendingBytes = pending.sumOf { it.size }
    val current = state.current

    // Desplazamiento de la tarjeta actual; se reinicia con cada archivo nuevo.
    val offset = remember(current?.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var flinging by remember(current?.id) { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(1f) }

    /** Saca la tarjeta por un lado y registra la decisión. Lo usan el gesto y los botones. */
    fun fling(keep: Boolean) {
        if (flinging || current == null) return
        flinging = true
        scope.launch {
            offset.animateTo(Offset(if (keep) widthPx * 1.5f else -widthPx * 1.5f, offset.value.y), tween(220))
            feedback.swiped(view, keep, state.soundOn)
            vm.swipe(keep)
        }
    }

    Box(modifier.fillMaxSize()) {
        Backdrop(current)
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            TopBar(state, pendingBytes, onMode = vm::setMode, onSettings = { showSettings = true })
            if (partial) PartialBanner(onPickMore)

            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                widthPx = constraints.maxWidth.toFloat()
                val threshold = widthPx * 0.3f
                when {
                    state.loading -> CircularProgressIndicator()
                    current == null -> DoneContent(state, pending, onReview, vm::undo)
                    else -> {
                        val progress = (offset.value.x / threshold).coerceIn(-1f, 1f)
                        // Arrastre en el contenedor (sin transformar) para que la velocidad sea fiable.
                        val dragModifier = Modifier.pointerInput(current.id) {
                            val tracker = VelocityTracker()
                            detectDragGestures(
                                onDragEnd = {
                                    val vx = tracker.calculateVelocity().x
                                    val x = offset.value.x
                                    tracker.resetTracking()
                                    when {
                                        abs(x) > threshold -> fling(keep = x > 0)
                                        abs(vx) > 1800f && (vx > 0) == (x > 0) -> fling(keep = vx > 0)
                                        else -> scope.launch { offset.animateTo(Offset.Zero, spring()) }
                                    }
                                },
                                onDragCancel = { scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                            ) { change, drag ->
                                if (flinging) return@detectDragGestures
                                tracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch { offset.snapTo(offset.value + drag) }
                            }
                        }
                        val peek = with(density) { 14.dp.toPx() }
                        Box(Modifier.fillMaxSize().padding(bottom = 16.dp).then(dragModifier)) {
                            state.next?.let { next ->
                                val p = abs(progress)
                                MediaCard(
                                    next, progress = 0f, active = false, muted = true, onToggleMute = {},
                                    modifier = Modifier.fillMaxSize().graphicsLayer {
                                        val s = 0.92f + 0.08f * p
                                        scaleX = s
                                        scaleY = s
                                        // Asoma por debajo de la actual y sube mientras se arrastra.
                                        translationY = (size.height * (1 - s) / 2 + peek) * (1 - p)
                                    },
                                )
                            }
                            MediaCard(
                                current, progress = progress, active = true, muted = muted,
                                onToggleMute = { muted = !muted },
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    translationX = offset.value.x
                                    translationY = offset.value.y
                                    rotationZ = offset.value.x / widthPx * 14f
                                },
                            )
                        }
                    }
                }
            }

            if (pending.isNotEmpty() && current != null) {
                TextButton(onClick = onReview, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(
                        "Enviar ${pending.size} a la papelera",
                        color = DeleteRed,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (current != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(R.drawable.ic_close, "Eliminar", DeleteRed, 72.dp) { fling(keep = false) }
                    RoundButton(
                        R.drawable.ic_undo, "Deshacer", MaterialTheme.colorScheme.onSurfaceVariant, 52.dp,
                        enabled = state.canUndo,
                    ) { vm.undo() }
                    RoundButton(R.drawable.ic_check, "Conservar", KeepGreen, 72.dp) { fling(keep = true) }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            ListItem(
                supportingContent = { Text("Respetan el modo silencio del teléfono") },
                trailingContent = { Switch(checked = state.soundOn, onCheckedChange = vm::setSound) },
            ) { Text("Sonidos") }
            ListItem(modifier = Modifier.clickable { showSettings = false; onReview() }) {
                Text("Revisar pendientes (${pending.size})")
            }
            ListItem(
                supportingContent = { Text("Los archivos que conservaste volverán a aparecer") },
                modifier = Modifier.clickable { showSettings = false; vm.resetKept() },
            ) { Text("Reiniciar archivos conservados") }
            Text(
                "Nada se borra definitivamente: los archivos van a la papelera del sistema y puedes recuperarlos durante unos 30 días desde tu galería.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            )
        }
    }
}

/** Foto actual muy difuminada y velada detrás de todo. En Android 11 blur no existe: fondo liso. */
@Composable
private fun Backdrop(item: MediaItem?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    val veil = MaterialTheme.colorScheme.background.copy(alpha = 0.6f)
    Crossfade(targetState = item, animationSpec = tween(400), label = "backdrop") { it ->
        if (it == null) return@Crossfade
        AsyncImage(
            // Una versión diminuta basta: tras el blur no se nota y cuesta mucho menos.
            model = ImageRequest.Builder(context).data(it.uri).size(96).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(48.dp).drawWithContent {
                drawContent()
                drawRect(veil)
            },
        )
    }
}

@Composable
private fun TopBar(state: UiState, pendingBytes: Long, onMode: (Mode) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                val labels = listOf(Mode.IMAGES to "Imágenes", Mode.VIDEOS to "Videos", Mode.MIXED to "Mixto")
                labels.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { onMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                        icon = {},
                    ) { Text(label, maxLines = 1) }
                }
            }
            IconButton(onClick = onSettings) { Icon(painterResource(R.drawable.ic_more), "Ajustes") }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${state.reviewed} / ${state.total}", style = MaterialTheme.typography.titleLarge)
            if (pendingBytes > 0) {
                Text(
                    "  ·  ${Formatter.formatShortFileSize(context, pendingBytes)} a liberar",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeleteRed,
                )
            }
        }
    }
}

@Composable
private fun PartialBanner(onPickMore: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
            Text(
                "Acceso limitado: solo ves los archivos que elegiste.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPickMore) { Text("Elegir más") }
        }
    }
}

/** Botón circular con animación de escala al pulsarlo. */
@Composable
private fun RoundButton(
    icon: Int,
    label: String,
    color: Color,
    size: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.85f else 1f, label = "press")
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, color.copy(alpha = if (enabled) 0.9f else 0.3f)),
        shadowElevation = 4.dp,
        interactionSource = interaction,
        modifier = Modifier.size(size).scale(scale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(icon), label,
                tint = color.copy(alpha = if (enabled) 1f else 0.3f),
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

/** Sin archivos por revisar en este modo: resumen de la sesión. */
@Composable
private fun DoneContent(state: UiState, pending: List<PendingEntity>, onReview: () -> Unit, onUndo: () -> Unit) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        if (state.total == 0) {
            Text("No hay archivos en este modo", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Prueba con otro modo arriba o añade fotos y videos a tu galería.",
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return
        }
        Icon(painterResource(R.drawable.ic_check), null, tint = KeepGreen, modifier = Modifier.size(72.dp))
        Text("¡Todo revisado!", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        Text("Conservados en esta sesión: ${state.sessionKept}", style = MaterialTheme.typography.titleMedium)
        Text(
            "Enviados a la papelera: ${state.sessionTrashed} · " +
                Formatter.formatShortFileSize(context, state.sessionTrashedBytes),
            style = MaterialTheme.typography.titleMedium,
        )
        if (pending.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onReview,
                colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
                modifier = Modifier.height(56.dp),
            ) { Text("Revisar y enviar ${pending.size} a la papelera") }
        }
        if (state.canUndo) TextButton(onClick = onUndo) { Text("Deshacer el último") }
    }
}
