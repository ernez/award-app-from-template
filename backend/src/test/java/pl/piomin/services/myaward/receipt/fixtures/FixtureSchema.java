package pl.piomin.services.myaward.receipt.fixtures;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Constants of the receipt fixture schema, implemented from {@code docs/receipt-discovery/FIXTURE-SCHEMA.md}
 * (schemaVersion 1). That document is authoritative: change it first, bump the version, then change this class.
 */
final class FixtureSchema {

    static final int SCHEMA_VERSION = 1;

    static final String INDEX_FILE = "index.json";
    static final String README_FILE = "README.md";

    /** {@code rcpt-} plus three digits. */
    static final Pattern ID = Pattern.compile("rcpt-\\d{3}");
    /** A fixture file name; also the only shape a manifest {@code file} value may take (no path separators). */
    static final Pattern FIXTURE_FILE = Pattern.compile("rcpt-\\d{3}\\.json");
    /** ISO date, {@code YYYY-MM-DD}, checked again with {@link java.time.LocalDate#parse}. */
    static final Pattern ISO_DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    static final String SALE = "sale";
    static final Set<String> RECEIPT_TYPES = Set.of(SALE, "copy", "proforma", "training", "refund");
    static final Set<String> FAILURE_REASONS = Set.of("qr-absent", "undecodable", "url-only", "opaque-token", "other");
    static final Set<String> PAPER_KINDS = Set.of("thermal", "plain", "electronic");
    static final Set<String> JURISDICTIONS = Set.of("FBiH", "RS", "BD", "other");

    /** D-09: no receipt image, photo, scan or PDF may be committed. Compared in lower case. */
    static final Set<String> FORBIDDEN_EXTENSIONS =
            Set.of("png", "jpg", "jpeg", "gif", "webp", "heic", "bmp", "tif", "tiff", "pdf");

    static final Set<String> MANIFEST_FIELDS = Set.of("schemaVersion", "pilot", "receipts");
    static final Set<String> PILOT_FIELDS = Set.of("company", "jurisdiction");
    static final Set<String> ENTRY_FIELDS = Set.of(
            "id", "vendor", "receiptType", "decoded", "file", "failureReason", "structured", "hasTotal", "hasUniqueId");
    static final Set<String> FIXTURE_FIELDS = Set.of(
            "id", "payloadRaw", "redactions", "capturedAt", "vendor", "deviceModel", "softwareVersion",
            "receiptType", "paper", "scanner", "expect");
    static final Set<String> SCANNER_FIELDS = Set.of("decoder", "decodedOnFirstTry");
    static final Set<String> EXPECT_FIELDS =
            Set.of("structured", "hasTotal", "hasUniqueId", "total", "issuerId");

    /** The three boolean quality flags shared by a manifest entry and a fixture's {@code expect} object. */
    static final String[] FLAGS = {"structured", "hasTotal", "hasUniqueId"};

    private FixtureSchema() {
    }

    /** True for {@code index.json}, {@code README.md} and {@code rcpt-NNN.json}. */
    static boolean isAllowedFileName(String name) {
        return INDEX_FILE.equals(name) || README_FILE.equals(name) || FIXTURE_FILE.matcher(name).matches();
    }

    /** The lower-case extension of a file name, or an empty string when there is none. */
    static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }
}
