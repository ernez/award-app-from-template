package pl.piomin.services.myaward.shopper.scanner

import androidx.compose.runtime.Composable

/**
 * The camera permission as the scanner test screen needs it: whether it is [granted] and a way to
 * [request] it. On iOS the system asks on first use of the camera, so it reports granted.
 */
class CameraPermissionState(
    val granted: Boolean,
    val request: () -> Unit,
)

/** Remembers the camera permission state; re-read when the app returns from the system settings. */
@Composable
expect fun rememberCameraPermission(): CameraPermissionState
