package org.ctc.camera.fragments

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.ExposureState
import androidx.camera.core.ImageCapture
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ctc.camera.BuildConfig
import org.ctc.camera.R
import org.ctc.shared.constants.SystemConstants.COORDINATOR_CAPTURE_TIME_OFFSET
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PhotoCamera(
    cameraViewModel: CameraViewModel,
    onClose: () -> Unit,
    onCameraAvailable: (CameraUiController) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val controller = cameraViewModel.uiController

    val surfaceRequest by cameraViewModel.surfaceRequest.collectAsStateWithLifecycle()
    val exposureState by cameraViewModel.exposureState.collectAsStateWithLifecycle()
    val flashMode by cameraViewModel.flashMode.collectAsStateWithLifecycle()
    val hasFlash by cameraViewModel.hasFlash.collectAsStateWithLifecycle()
    val canSwitchLens by cameraViewModel.canSwitchLens.collectAsStateWithLifecycle()

    var showGridLines by remember { mutableStateOf(false) }
    var showExposure by remember { mutableStateOf(false) }
    var showFlashModes by remember { mutableStateOf(false) }
    var focusedAt by remember { mutableStateOf<Offset?>(null) }
    var countDownState: CountDownState by remember { mutableStateOf(CountDownState.Idle) }
    val isCountingDown = countDownState is CountDownState.Running

    LaunchedEffect(surfaceRequest) {
        if (surfaceRequest != null) onCameraAvailable(controller)
    }

    LaunchedEffect(controller) {
        controller.onStartCountdown = { time, sceneId ->
            countDownState = CountDownState.Running(time, sceneId)
        }
    }

    LaunchedEffect(focusedAt) {
        delay(FOCUS_INDICATOR_MS)
        focusedAt = null
    }

    surfaceRequest?.let { request ->
        val coordinateTransformer = remember { MutableCoordinateTransformer() }

        Scaffold(modifier = Modifier.fillMaxSize()) { paddingValues ->
            ConstraintLayout(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
            ) {
                val (viewFinder, topBar, cancelButton, countDownView, bottomBar, captureButton, cameraSwitcher, flashModeRow) = createRefs()
                val vertical1 = createGuidelineFromStart(0.33f)
                val vertical2 = createGuidelineFromStart(0.66f)
                val horizontal1 = createGuidelineFromTop(0.33f)
                val horizontal2 = createGuidelineFromTop(0.66f)

                val lineModifier = Modifier
                    .alpha(if (showGridLines) 1f else 0f)
                    .background(Color.White.copy(alpha = 0.5f))

                CameraXViewfinder(
                    surfaceRequest = request,
                    coordinateTransformer = coordinateTransformer,
                    modifier = Modifier
                        .padding(paddingValues)
                        .fillMaxSize()
                        .constrainAs(viewFinder) {
                            top.linkTo(parent.top)
                            start.linkTo(parent.start)
                            end.linkTo(parent.end)
                            bottom.linkTo(parent.bottom)
                        }
                        .fillMaxSize()
                        .pointerInput(cameraViewModel) {
                            detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) cameraViewModel.zoomBy(zoom) }
                        }
                        .pointerInput(cameraViewModel, coordinateTransformer) {
                            detectTapGestures { tap ->
                                with(coordinateTransformer) { cameraViewModel.focusOn(tap.transform()) }
                                focusedAt = tap
                            }
                        }
                )

                AnimatedVisibility(
                    visible = !showFlashModes && !isCountingDown,
                    modifier = Modifier
                        .fillMaxWidth()
                        .constrainAs(topBar) {
                            top.linkTo(parent.top)
                            start.linkTo(parent.start)
                            end.linkTo(parent.end)
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        BarButton(Icons.Filled.Close, R.string.close_camera, onClick = onClose)
                        BarButton(
                            if (showGridLines) Icons.Outlined.GridOff else Icons.Outlined.GridOn,
                            if (showGridLines) R.string.grid_lines_hide_description else R.string.show_grid_lines_description
                        ) { showGridLines = !showGridLines }
                        if (hasFlash) {
                            BarButton(flashIcon(flashMode), R.string.change_flash_mode_content_description) { showFlashModes = true }
                        }
                        if (exposureState?.isExposureCompensationSupported == true) {
                            BarButton(Icons.Outlined.Exposure, R.string.change_exposure_compensation) { showExposure = true }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showFlashModes && !isCountingDown,
                    modifier = Modifier.constrainAs(flashModeRow) {
                        top.linkTo(parent.top)
                        start.linkTo(parent.start)
                        end.linkTo(parent.end)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.4f)),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for ((mode, description) in flashModes) {
                            BarButton(
                                flashIcon(mode), description, tint = if (flashMode == mode) Color.Red else Color.White
                            ) {
                                cameraViewModel.setFlashMode(mode)
                                showFlashModes = false
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dimensionResource(R.dimen.transparent_view_height))
                        .constrainAs(bottomBar) {
                            bottom.linkTo(parent.bottom)
                            start.linkTo(parent.start)
                            end.linkTo(parent.end)
                        }
                        .background(Color.Black.copy(alpha = 0.4f))
                )

                AnimatedVisibility(
                    modifier = Modifier.constrainAs(captureButton) {
                        top.linkTo(bottomBar.top)
                        bottom.linkTo(bottomBar.bottom)
                        start.linkTo(bottomBar.start)
                        end.linkTo(bottomBar.end)
                        verticalBias = 0.2f
                    },
                    visible = !isCountingDown
                ) {
                    IconButton(
                        onClick = { controller.requestCapture() },
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.White, CircleShape)
                            .clip(CircleShape)
                    ) {
                        Text(
                            text = "${COORDINATOR_CAPTURE_TIME_OFFSET / 1000}",
                            textAlign = TextAlign.Center,
                            color = Color.Black,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                AnimatedVisibility(
                    modifier = Modifier.constrainAs(cameraSwitcher) {
                        top.linkTo(captureButton.top)
                        bottom.linkTo(captureButton.bottom)
                        end.linkTo(captureButton.start)
                        start.linkTo(parent.start)
                    },
                    visible = canSwitchLens && !isCountingDown
                ) {
                    IconButton(
                        onClick = { scope.launch { cameraViewModel.switchLensFacing(lifecycleOwner) } },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF444444), CircleShape)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cameraswitch,
                            tint = Color.White,
                            contentDescription = stringResource(R.string.switch_camera)
                        )
                    }
                }

                AnimatedVisibility(
                    modifier = Modifier
                        .constrainAs(cancelButton) {
                            bottom.linkTo(bottomBar.top, margin = 16.dp)
                            start.linkTo(bottomBar.start)
                            end.linkTo(bottomBar.end)
                        }
                        .shadow(8.dp, CircleShape),
                    visible = isCountingDown
                ) {
                    IconButton(
                        onClick = { countDownState = CountDownState.Cancelled },
                        modifier = Modifier
                            .size(64.dp)
                            .background(Color.Black, CircleShape)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            tint = Color.White,
                            contentDescription = stringResource(R.string.cancel_countdown)
                        )
                    }
                }

                for (line in listOf(vertical1, vertical2)) {
                    Box(
                        modifier = lineModifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .constrainAs(createRef()) { start.linkTo(line) }
                    )
                }
                for (line in listOf(horizontal1, horizontal2)) {
                    Box(
                        modifier = lineModifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .constrainAs(createRef()) { top.linkTo(line) }
                    )
                }

                LaunchedEffect(countDownState) {
                    when (countDownState) {
                        is CountDownState.Running -> cameraViewModel.prepareCapture()
                        is CountDownState.Cancelled -> cameraViewModel.cancelCapture()
                        else -> {}
                    }
                }
                CountDownTimerUI(
                    modifier = Modifier.constrainAs(countDownView) {
                        top.linkTo(parent.top)
                        bottom.linkTo(parent.bottom)
                        start.linkTo(parent.start)
                        end.linkTo(parent.end)
                    },
                    countDownState = countDownState,
                    leadTimeMs = cameraViewModel.leadTimeMillis,
                    onStateChange = { countDownState = it }
                ) { sceneId, targetTime ->
                    cameraViewModel.captureImage(sceneId, targetTime)
                    countDownState = CountDownState.Idle
                }
            }

            FocusIndicator(focusedAt, Modifier.padding(paddingValues))

            exposureState?.takeIf { showExposure }?.let { exposure ->
                ExposureDialog(exposure, cameraViewModel::setExposureCompensation) { showExposure = false }
            }
        }
    }
}

private const val FOCUS_INDICATOR_MS = 1_000L

private val flashModes = listOfNotNull(
    ImageCapture.FLASH_MODE_OFF to R.string.turn_off_flash_description,
    (ImageCapture.FLASH_MODE_AUTO to R.string.turn_flash_on_auto_description).takeUnless { BuildConfig.CAPTURE_FROM_STREAM },
    ImageCapture.FLASH_MODE_ON to R.string.turn_flash_on_description
)

private fun flashIcon(mode: Int): ImageVector = when (mode) {
    ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
    ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
    else -> Icons.Filled.FlashOff
}

@Composable
private fun BarButton(icon: ImageVector, description: Int, tint: Color = Color.White, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(imageVector = icon, tint = tint, contentDescription = stringResource(description))
    }
}

@Composable
private fun FocusIndicator(focusedAt: Offset?, modifier: Modifier) {
    var position by remember { mutableStateOf(Offset.Zero) }
    if (focusedAt != null) position = focusedAt
    AnimatedVisibility(
        visible = focusedAt != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .offset { position.round() }
            .offset((-24).dp, (-24).dp)
    ) {
        Spacer(
            modifier = Modifier
                .border(2.dp, Color.White, CircleShape)
                .size(48.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExposureDialog(exposure: ExposureState, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    val range = exposure.exposureCompensationRange
    var index by remember(exposure) { mutableFloatStateOf(exposure.exposureCompensationIndex.toFloat()) }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.onBackground)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.exposure, index.roundToInt()),
                style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Slider(
                valueRange = range.lower.toFloat()..range.upper.toFloat(),
                value = index,
                onValueChange = {
                    index = it
                    onChange(it.roundToInt())
                },
                steps = (range.upper - range.lower - 1).coerceAtLeast(0)
            )
        }
    }
}
