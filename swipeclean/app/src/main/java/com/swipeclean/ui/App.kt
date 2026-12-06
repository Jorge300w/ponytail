package com.swipeclean.ui

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.swipeclean.util.Access
import com.swipeclean.util.mediaAccess
import com.swipeclean.util.mediaPermissions

/** Raíz de la UI: permisos, navegación simple por estado, papelera y mensajes. */
@Composable
fun App(vm: SwipeViewModel, access: Access, refreshAccess: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var asked by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        asked = true
        refreshAccess()
        // Con acceso parcial la selección pudo cambiar aunque el nivel sea el mismo.
        vm.onAccess(context.mediaAccess(), force = true)
    }
    val requestAccess = { permissionLauncher.launch(mediaPermissions()) }

    LaunchedEffect(access) { vm.onAccess(access) }

    // Papelera: una solicitud del sistema por lote. Se recuerda qué lote se lanzó para no
    // repetir el diálogo si la Activity se recrea (p. ej. al girar) mientras está abierto.
    var launchedBatch by rememberSaveable { mutableStateOf<String?>(null) }
    val trashLauncher = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        launchedBatch = null
        vm.onTrashResult(it.resultCode == Activity.RESULT_OK)
    }
    val batch = state.trashBatch
    LaunchedEffect(batch) {
        val key = batch?.joinToString { it.id.toString() } ?: return@LaunchedEffect
        if (launchedBatch == key) return@LaunchedEffect
        runCatching { MediaStore.createTrashRequest(context.contentResolver, batch.map { it.uri }, true) }
            .onSuccess {
                launchedBatch = key
                trashLauncher.launch(IntentSenderRequest.Builder(it.intentSender).build())
            }
            .onFailure { vm.onTrashResult(false) } // los archivos siguen pendientes
    }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    var showReview by rememberSaveable { mutableStateOf(false) }
    BackHandler(showReview) { showReview = false }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val mod = Modifier.padding(bottom = padding.calculateBottomPadding())
        when {
            access == Access.NONE -> PermissionScreen(asked, requestAccess)
            showReview -> ReviewScreen(
                pending = pending,
                busy = batch != null,
                onUnmark = vm::unmarkPending,
                onSend = vm::startTrash,
                onBack = { showReview = false },
            )
            else -> SwipeScreen(
                vm = vm,
                state = state,
                pending = pending,
                partial = access == Access.PARTIAL,
                onPickMore = requestAccess,
                onReview = { showReview = true },
                modifier = mod,
            )
        }
    }

    if (state.leftoverPending > 0 && access != Access.NONE) {
        AlertDialog(
            onDismissRequest = vm::leftoverShown,
            title = { Text("Tienes archivos pendientes") },
            text = { Text("Quedaron ${state.leftoverPending} archivos marcados para eliminar la última vez. Aún no se han enviado a la papelera.") },
            confirmButton = {
                TextButton(onClick = { vm.leftoverShown(); showReview = true }) { Text("Revisar") }
            },
            dismissButton = { TextButton(onClick = vm::leftoverShown) { Text("Más tarde") } },
        )
    }
}
