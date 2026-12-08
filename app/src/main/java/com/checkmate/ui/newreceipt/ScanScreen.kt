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

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                NewReceiptEvent.OpenReview -> onOpenReview()
                is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
                is NewReceiptEvent.Saved, is NewReceiptEvent.FriendSaved -> Unit
            }
        }
    }

    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    LaunchedEffect(Unit) { if (!hasCamera) permissionLauncher.launch(Manifest.permission.CAMERA) }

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

    fun capture() {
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
                title = { Text("Scan bill") },
                navigationIcon = { IconButton(onClick = ::requestClose) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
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
                        "CheckMate needs the camera to photograph receipts. You can also pick a photo or type the bill in.",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                }
            }

            // Top hint / missing key banner
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp)) {
                if (!state.aiConfigured) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = null)
                            Text(com.checkmate.domain.model.ScanError.MISSING_API_KEY.userMessage)
                        }
                    }
                } else if (hasCamera) {
                    Text(
                        "Fit the whole receipt in the frame, in good light",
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
                ) { Icon(Icons.Filled.PhotoLibrary, contentDescription = "Pick from gallery") }

                FilledIconButton(
                    onClick = ::capture,
                    enabled = canScan && hasCamera,
                    modifier = Modifier.size(80.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Icon(Icons.Filled.CameraAlt, contentDescription = "Take photo", modifier = Modifier.size(36.dp)) }

                FilledTonalIconButton(
                    onClick = viewModel::startManual,
                    enabled = !processing,
                    modifier = Modifier.size(56.dp),
                ) { Icon(Icons.Filled.Keyboard, contentDescription = "Enter manually") }
            }

            if (processing) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(color = Color.White)
                        Text("Reading your receipt…", color = Color.White, style = MaterialTheme.typography.titleMedium)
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
            title = { Text("Couldn't read the receipt") },
            text = { Text(failed.error.userMessage) },
            confirmButton = { TextButton(onClick = viewModel::startManual) { Text("Enter manually") } },
            dismissButton = { TextButton(onClick = viewModel::dismissScanError) { Text("Try again") } },
        )
    }
}
