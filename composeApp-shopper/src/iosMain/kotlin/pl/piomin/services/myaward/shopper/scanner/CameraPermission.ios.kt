package pl.piomin.services.myaward.shopper.scanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * iOS shows its own camera prompt the first time the camera starts (the Xcode host needs an
 * `NSCameraUsageDescription` entry), so the permission is reported as granted and requesting is a no-op.
 * Not built or run on the Windows machine.
 */
@Composable
actual fun rememberCameraPermission(): CameraPermissionState = remember { CameraPermissionState(granted = true, request = {}) }
