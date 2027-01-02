package org.ctc.camera.fragments

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.ctc.camera.R

@Composable
fun CameraScreen(
    onClose: () -> Unit,
    onCameraAvailable: (CameraUiController) -> Unit
) {
    val viewModel: CameraViewModel = viewModel()
    val lifecycleOwner = LocalLifecycleOwner.current
    val startError by viewModel.startError.collectAsStateWithLifecycle()

    LaunchedEffect(lifecycleOwner) { viewModel.start(lifecycleOwner) }

    startError?.let { error ->
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.camera_not_available)) },
            text = { Text(error) },
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.ok)) } }
        )
        return
    }
    PhotoCamera(viewModel, onClose, onCameraAvailable)
}
