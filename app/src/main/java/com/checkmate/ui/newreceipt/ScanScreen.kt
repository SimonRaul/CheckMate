package com.checkmate.ui.newreceipt

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.checkmate.ui.theme.rememberReducedMotion
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.LocalActivity
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import androidx.compose.ui.res.stringResource
import com.checkmate.R
import com.checkmate.domain.model.ScanError

/** Screen 2: camera preview, gallery import, or manual entry. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: NewReceiptViewModel,
    onClose: () -> Unit,
    onOpenReview: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbar = remember { SnackbarHostState() }

    HandleFlowEvents(viewModel, FlowScreen.Scan) { event ->
        when (event) {
            NewReceiptEvent.OpenReview -> onOpenReview()
            is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
            else -> Unit
        }
    }

    fun cameraGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var hasCamera by remember { mutableStateOf(cameraGranted()) }
    // FIX-8: after a denial the system may refuse to ask again; then only Settings can grant it.
    val activity = LocalActivity.current
    var cameraBlocked by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        cameraBlocked = !granted &&
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
    }
    LaunchedEffect(Unit) { if (!hasCamera && !cameraBlocked) permissionLauncher.launch(Manifest.permission.CAMERA) }
    // Coming back from Settings: pick up a permission granted there.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!hasCamera && cameraGranted()) {
            hasCamera = true
            cameraBlocked = false
        }
    }
    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.scan(it) }
    }

    val controller = remember {
        LifecycleCameraController(context).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
    }
    LaunchedEffect(hasCamera) { if (hasCamera) controller.bindToLifecycle(lifecycleOwner) }

    val processing = state.scan == ScanState.Processing

    // FIX-3: ✕ or system Back with items/mates entered asks before throwing them away.
    var confirmDiscard by remember { mutableStateOf(false) }
    fun requestClose() {
        if (state.hasUnsavedWork) confirmDiscard = true else onClose()
    }
    BackHandler(enabled = state.hasUnsavedWork) { confirmDiscard = true }
    // FIX-1: Back while Gemini is reading cancels the scan (registered last, so it wins).
    BackHandler(enabled = processing) { viewModel.cancelScan() }
    if (confirmDiscard) {
        DiscardCheckDialog(
            onDiscard = {
                confirmDiscard = false
                viewModel.discard()
                onClose()
            },
            onKeepEditing = { confirmDiscard = false },
        )
    }
    val canScan = state.aiConfigured && !processing

    // UI-6: a short white flash over the preview plus a haptic tick when the shutter fires.
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }

    fun capture() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        if (!reducedMotion) {
            scope.launch {
                flash.snapTo(0.85f)
                flash.animateTo(0f, tween(durationMillis = 220))
            }
        }
        val file = viewModel.newCaptureFile()
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = viewModel.scanCapture(file)
                override fun onError(exception: ImageCaptureException) = viewModel.onCaptureFailed(exception.message)
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_scan_bill)) },
                navigationIcon = { IconButton(onClick = ::requestClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(Color.Black)) {
            if (hasCamera) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            this.controller = controller
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(if (cameraBlocked) R.string.scan_camera_blocked else R.string.scan_camera_needed),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    if (cameraBlocked) {
                        Button(onClick = ::openAppSettings) { Text(stringResource(R.string.scan_action_open_settings)) }
                    } else {
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.scan_action_allow_camera)) }
                    }
                }
            }

            // Top hint / missing key banner
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp)) {
                if (!state.aiConfigured) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = null)
                            Text(stringResource(ScanError.MISSING_API_KEY.messageRes))
                        }
                    }
                } else if (hasCamera) {
                    Text(
                        stringResource(R.string.scan_hint_frame),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                            .background(Color.Black.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Bottom controls
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = canScan,
                    modifier = Modifier.size(56.dp),
                ) { Icon(Icons.Filled.PhotoLibrary, contentDescription = stringResource(R.string.scan_cd_pick_from_gallery)) }

                FilledIconButton(
                    onClick = ::capture,
                    enabled = canScan && hasCamera,
                    modifier = Modifier.size(80.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Icon(Icons.Filled.CameraAlt, contentDescription = stringResource(R.string.scan_cd_take_photo), modifier = Modifier.size(36.dp)) }

                FilledTonalIconButton(
                    onClick = viewModel::startManual,
                    enabled = !processing,
                    modifier = Modifier.size(56.dp),
                ) { Icon(Icons.Filled.Keyboard, contentDescription = stringResource(R.string.action_enter_manually)) }
            }

            if (flash.value > 0f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash.value }.background(Color.White))
            }

            if (processing) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(color = Color.White)
                        Text(stringResource(R.string.scan_reading), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        // FIX-1: a slow model can take a while; let people give up.
                        OutlinedButton(
                            onClick = viewModel::cancelScan,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            }
        }
    }

    val failed = state.scan as? ScanState.Failed
    if (failed != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissScanError,
            icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
            title = { Text(stringResource(R.string.scan_error_title)) },
            text = { Text(stringResource(failed.error.messageRes)) },
            // FIX-2: every action does what it says. "Try again" re-sends the same photo and is
            // hidden when a retry can't help (missing/invalid key, not a receipt, bad image).
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (failed.canRetry) TextButton(onClick = viewModel::retryScan) { Text(stringResource(R.string.action_try_again)) }
                    TextButton(onClick = {
                        viewModel.dismissScanError()
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(stringResource(R.string.scan_action_choose_another_photo)) }
                    TextButton(onClick = viewModel::startManual) { Text(stringResource(R.string.action_enter_manually)) }
                }
            },
        )
    }
}
