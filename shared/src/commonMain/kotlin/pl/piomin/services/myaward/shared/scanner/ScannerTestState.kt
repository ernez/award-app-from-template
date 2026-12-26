package pl.piomin.services.myaward.shared.scanner

import kotlin.time.Instant

/** Message keys of the scanner test screen; the screen maps each to a localized string. */
enum class ScannerMessage {
    /** The scanner reported a failure; the diagnostic text is never shown or kept. */
    SCAN_FAILED,
}

/**
 * What the throwaway scanner test screen shows (D-03). It holds at most one payload, the last one:
 * a receipt payload may contain buyer data, so no history is kept and [toString] never prints it.
 */
sealed interface ScannerTestState {
    /** The camera permission has not been reported yet. */
    data object Idle : ScannerTestState

    /** The camera permission is missing; the screen explains why it is needed. */
    data object NeedsPermission : ScannerTestState

    /** The preview is showing and nothing was decoded yet; [error] is set after a scanner failure. */
    data class Scanning(val error: ScannerMessage? = null) : ScannerTestState

    /**
     * The last decoded code: [payload] as read, its [format], and [count], the number of accepted
     * scans since the last clear (a repeat of the same payload inside the suppression window is not
     * counted). [seenAt] is when the payload was last seen and drives the suppression window.
     */
    class Result(
        val payload: String,
        val format: String,
        val count: Int,
        val seenAt: Instant,
        val error: ScannerMessage? = null,
    ) : ScannerTestState {
        override fun equals(other: Any?): Boolean =
            other is Result &&
                payload == other.payload &&
                format == other.format &&
                count == other.count &&
                seenAt == other.seenAt &&
                error == other.error

        override fun hashCode(): Int = listOf(payload, format, count, seenAt, error).hashCode()

        // The payload may contain buyer data: it is deliberately absent from every textual form.
        override fun toString(): String = "Result(format=$format, count=$count, error=$error, payload=<redacted>)"
    }
}
