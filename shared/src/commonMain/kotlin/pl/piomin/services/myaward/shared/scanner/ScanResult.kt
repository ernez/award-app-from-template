package pl.piomin.services.myaward.shared.scanner

/** What the camera preview delivers. Carries no scanner-library type. */
sealed interface ScanResult {
    /** A code was decoded: [text] is its content, [format] the symbology name (for example `QR_CODE`). */
    data class Decoded(val text: String, val format: String) : ScanResult

    /** The scanner failed; [message] is a diagnostic and never includes decoded content. */
    data class Failed(val message: String) : ScanResult

    /** The camera permission is missing or was refused. */
    data object PermissionDenied : ScanResult
}
