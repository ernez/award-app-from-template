package pl.piomin.services.myaward.receipt.fixtures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Validates a receipt fixture corpus directory against {@code docs/receipt-discovery/FIXTURE-SCHEMA.md}: schema,
 * consistency between the manifest and the fixtures, and the privacy rules of D-09 (no images or documents, no
 * unknown field such as a buyer name, no file outside the allow-list). Every violation names a file and a field.
 *
 * <p>Test code only. The files are read as JSON trees, not bound classes, so unknown fields stay detectable.
 */
final class ManifestValidator {

    /** One rule breach: the file, the field (a path such as {@code receipts[2].decoded}) and a message. */
    record Violation(String file, String field, String message) {
        @Override
        public String toString() {
            return file + " [" + field + "]: " + message;
        }
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Path dir;
    private final List<Violation> violations = new ArrayList<>();
    private final Set<String> presentFixtureFiles = new HashSet<>();

    private ManifestValidator(Path dir) {
        this.dir = dir;
    }

    /** System property that overrides the corpus directory (test runs only). */
    static final String DIR_PROPERTY = "receipt.corpus.dir";
    /** The committed corpus, relative to {@code backend/} (the Surefire working directory). */
    static final String DEFAULT_DIR = "src/test/resources/receipt-fixtures";

    /** The corpus directory under test: {@code -Dreceipt.corpus.dir=...} or the committed default. */
    static Path corpusDir() {
        return Path.of(System.getProperty(DIR_PROPERTY, DEFAULT_DIR));
    }

    static List<Violation> validate(Path corpusDir) {
        ManifestValidator validator = new ManifestValidator(corpusDir);
        validator.run();
        return List.copyOf(validator.violations);
    }

    private void run() {
        if (!Files.isDirectory(dir)) {
            add("(corpus directory)", "path", "corpus directory does not exist: " + dir);
            return;
        }
        scanDirectory();
        Path index = dir.resolve(FixtureSchema.INDEX_FILE);
        if (!Files.isRegularFile(index)) {
            add(FixtureSchema.INDEX_FILE, "file", "index.json is missing");
            return;
        }
        JsonNode root = read(FixtureSchema.INDEX_FILE);
        if (root != null) {
            validateManifest(root);
        }
    }

    // ---------------------------------------------------------------- directory

    /** D-09: only index.json, README.md and rcpt-NNN.json may exist, and never an image or a PDF. */
    private void scanDirectory() {
        List<Path> entries;
        try (Stream<Path> stream = Files.list(dir)) {
            entries = stream.sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        } catch (IOException e) {
            add("(corpus directory)", "path", "cannot list the directory: " + e.getMessage());
            return;
        }
        for (Path entry : entries) {
            String name = entry.getFileName().toString();
            if (Files.isDirectory(entry)) {
                add(name, "file", "subdirectories are not allowed in the corpus directory");
            } else if (FixtureSchema.FORBIDDEN_EXTENSIONS.contains(FixtureSchema.extensionOf(name))) {
                add(name, "file", "images and PDFs must never be committed (D-09)");
            } else if (!FixtureSchema.isAllowedFileName(name)) {
                add(name, "file", "not on the corpus file-name allow-list (index.json, README.md, rcpt-NNN.json)");
            } else if (FixtureSchema.FIXTURE_FILE.matcher(name).matches()) {
                presentFixtureFiles.add(name);
            }
        }
    }

    // ---------------------------------------------------------------- manifest

    private void validateManifest(JsonNode root) {
        String file = FixtureSchema.INDEX_FILE;
        if (!root.isObject()) {
            add(file, "$", "must be a JSON object");
            return;
        }
        unknownFields(file, "", root, FixtureSchema.MANIFEST_FIELDS);

        JsonNode version = root.get("schemaVersion");
        if (version == null) {
            add(file, "schemaVersion", "is required");
        } else if (!version.isIntegralNumber() || version.intValue() != FixtureSchema.SCHEMA_VERSION) {
            add(file, "schemaVersion", "must be the integer " + FixtureSchema.SCHEMA_VERSION);
        }

        validatePilot(root.get("pilot"));

        JsonNode receipts = root.get("receipts");
        if (receipts == null) {
            add(file, "receipts", "is required");
            return;
        }
        if (!receipts.isArray()) {
            add(file, "receipts", "must be an array");
            return;
        }
        validateEntries(receipts);
    }

    private void validatePilot(JsonNode pilot) {
        String file = FixtureSchema.INDEX_FILE;
        if (pilot == null) {
            add(file, "pilot", "is required");
            return;
        }
        if (!pilot.isObject()) {
            add(file, "pilot", "must be an object");
            return;
        }
        unknownFields(file, "pilot", pilot, FixtureSchema.PILOT_FIELDS);
        requireNonBlankString(file, "pilot.company", pilot.get("company"));
        requireOneOf(file, "pilot.jurisdiction", pilot.get("jurisdiction"), FixtureSchema.JURISDICTIONS);
    }

    private void validateEntries(JsonNode receipts) {
        Set<String> ids = new HashSet<>();
        Map<String, Integer> filesListed = new HashMap<>();
        for (int i = 0; i < receipts.size(); i++) {
            JsonNode entry = receipts.get(i);
            String path = "receipts[" + i + "]";
            if (!entry.isObject()) {
                add(FixtureSchema.INDEX_FILE, path, "must be an object");
                continue;
            }
            boolean fileUsable = validateEntry(entry, path, ids, filesListed);
            if (fileUsable) {
                validateFixture(entry.get("file").asString(), entry);
            }
        }
        for (String present : presentFixtureFiles.stream().sorted().toList()) {
            if (!filesListed.containsKey(present)) {
                add(present, "manifest", "fixture file is not listed in index.json");
            }
        }
    }

    /** Validates one manifest entry. Returns true when it names a fixture file that exists and may be cross-checked. */
    private boolean validateEntry(JsonNode entry, String path, Set<String> ids, Map<String, Integer> filesListed) {
        String file = FixtureSchema.INDEX_FILE;
        unknownFields(file, path, entry, FixtureSchema.ENTRY_FIELDS);
        for (String required : FixtureSchema.ENTRY_FIELDS) {
            if (!entry.has(required)) {
                add(file, path + "." + required, "is required");
            }
        }

        JsonNode id = entry.get("id");
        if (id != null) {
            if (!id.isString() || !FixtureSchema.ID.matcher(id.asString()).matches()) {
                add(file, path + ".id", "must match rcpt-NNN (three digits)");
            } else if (!ids.add(id.asString())) {
                add(file, path + ".id", "duplicate id " + id.asString());
            }
        }
        if (entry.get("vendor") != null) {
            requireNonBlankString(file, path + ".vendor", entry.get("vendor"));
        }
        if (entry.get("receiptType") != null) {
            requireOneOf(file, path + ".receiptType", entry.get("receiptType"), FixtureSchema.RECEIPT_TYPES);
        }

        JsonNode failureReason = entry.get("failureReason");
        if (failureReason != null && !failureReason.isNull()) {
            requireOneOf(file, path + ".failureReason", failureReason, FixtureSchema.FAILURE_REASONS);
        }
        JsonNode fileNode = entry.get("file");
        boolean fileNameOk = false;
        if (fileNode != null && !fileNode.isNull()) {
            if (!fileNode.isString() || !FixtureSchema.FIXTURE_FILE.matcher(fileNode.asString()).matches()) {
                add(file, path + ".file", "must be a fixture file name such as rcpt-017.json, or null");
            } else {
                fileNameOk = true;
            }
        }
        for (String flag : FixtureSchema.FLAGS) {
            JsonNode value = entry.get(flag);
            if (value != null && !value.isNull() && !value.isBoolean()) {
                add(file, path + "." + flag, "must be a boolean or null");
            }
        }

        JsonNode decoded = entry.get("decoded");
        if (decoded != null && !decoded.isBoolean()) {
            add(file, path + ".decoded", "must be a boolean");
        } else if (decoded != null) {
            validateConsistency(entry, path, decoded.booleanValue());
        }

        boolean exists = false;
        if (fileNameOk) {
            String fileName = fileNode.asString();
            Integer earlier = filesListed.putIfAbsent(fileName, 0);
            if (earlier != null) {
                add(file, path + ".file", fileName + " is referenced by more than one entry");
            } else if (!Files.isRegularFile(dir.resolve(fileName))) {
                add(file, path + ".file", fileName + " is listed but does not exist");
            } else {
                exists = true;
            }
        }
        return exists && decoded != null && decoded.isBoolean() && decoded.booleanValue();
    }

    /** Consistency rules 1 and 2 of the schema document. */
    private void validateConsistency(JsonNode entry, String path, boolean decoded) {
        String file = FixtureSchema.INDEX_FILE;
        boolean hasFile = isPresent(entry.get("file"));
        boolean hasReason = isPresent(entry.get("failureReason"));
        if (decoded) {
            if (!hasFile) {
                add(file, path + ".file", "decoded true requires a file");
            }
            if (hasReason) {
                add(file, path + ".failureReason", "decoded true requires failureReason null");
            }
            for (String flag : FixtureSchema.FLAGS) {
                if (entry.has(flag) && !isPresent(entry.get(flag))) {
                    add(file, path + "." + flag, "decoded true requires a non-null " + flag);
                }
            }
        } else {
            if (hasFile) {
                add(file, path + ".file", "decoded false requires file null");
            }
            if (!hasReason && entry.has("failureReason")) {
                add(file, path + ".failureReason", "decoded false requires a failureReason");
            }
            for (String flag : FixtureSchema.FLAGS) {
                if (isPresent(entry.get(flag))) {
                    add(file, path + "." + flag, "decoded false requires " + flag + " null");
                }
            }
        }
    }

    // ---------------------------------------------------------------- fixture

    private void validateFixture(String fileName, JsonNode entry) {
        JsonNode fixture = read(fileName);
        if (fixture == null) {
            return;
        }
        if (!fixture.isObject()) {
            add(fileName, "$", "must be a JSON object");
            return;
        }
        unknownFields(fileName, "", fixture, FixtureSchema.FIXTURE_FIELDS);
        for (String required : FixtureSchema.FIXTURE_FIELDS) {
            if (!fixture.has(required)) {
                add(fileName, required, "is required");
            }
        }

        JsonNode id = fixture.get("id");
        if (id != null && !(id.isString() && id.asString().equals(textOf(entry.get("id"))))) {
            add(fileName, "id", "must equal the manifest id " + textOf(entry.get("id")));
        }
        JsonNode payload = fixture.get("payloadRaw");
        if (payload != null && !(payload.isString() && !payload.asString().isBlank())) {
            add(fileName, "payloadRaw", "must be a non-empty string");
        }
        validateRedactions(fileName, fixture.get("redactions"));
        validateCapturedAt(fileName, fixture.get("capturedAt"));

        JsonNode vendor = fixture.get("vendor");
        if (vendor != null) {
            requireNonBlankString(fileName, "vendor", vendor);
            if (vendor.isString() && !vendor.asString().equals(textOf(entry.get("vendor")))) {
                add(fileName, "vendor", "must equal the manifest vendor " + textOf(entry.get("vendor")));
            }
        }
        if (fixture.get("deviceModel") != null) {
            requireNonBlankString(fileName, "deviceModel", fixture.get("deviceModel"));
        }
        JsonNode softwareVersion = fixture.get("softwareVersion");
        if (softwareVersion != null && !softwareVersion.isNull() && !softwareVersion.isString()) {
            add(fileName, "softwareVersion", "must be a string or null");
        }
        JsonNode type = fixture.get("receiptType");
        if (type != null) {
            requireOneOf(fileName, "receiptType", type, FixtureSchema.RECEIPT_TYPES);
            if (type.isString() && !type.asString().equals(textOf(entry.get("receiptType")))) {
                add(fileName, "receiptType", "must equal the manifest receiptType " + textOf(entry.get("receiptType")));
            }
        }
        if (fixture.get("paper") != null) {
            requireOneOf(fileName, "paper", fixture.get("paper"), FixtureSchema.PAPER_KINDS);
        }
        validateScanner(fileName, fixture.get("scanner"));
        validateExpect(fileName, fixture.get("expect"), entry);
    }

    private void validateRedactions(String fileName, JsonNode redactions) {
        if (redactions == null) {
            return;
        }
        if (!redactions.isArray()) {
            add(fileName, "redactions", "must be an array of strings");
            return;
        }
        for (int i = 0; i < redactions.size(); i++) {
            if (!redactions.get(i).isString()) {
                add(fileName, "redactions[" + i + "]", "must be a string");
            }
        }
    }

    private void validateCapturedAt(String fileName, JsonNode capturedAt) {
        if (capturedAt == null) {
            return;
        }
        boolean ok = capturedAt.isString() && FixtureSchema.ISO_DATE.matcher(capturedAt.asString()).matches();
        if (ok) {
            try {
                LocalDate.parse(capturedAt.asString());
            } catch (DateTimeException e) {
                ok = false;
            }
        }
        if (!ok) {
            add(fileName, "capturedAt", "must be an ISO date, YYYY-MM-DD");
        }
    }

    private void validateScanner(String fileName, JsonNode scanner) {
        if (scanner == null) {
            return;
        }
        if (!scanner.isObject()) {
            add(fileName, "scanner", "must be an object");
            return;
        }
        unknownFields(fileName, "scanner", scanner, FixtureSchema.SCANNER_FIELDS);
        requireNonBlankString(fileName, "scanner.decoder", scanner.get("decoder"));
        JsonNode first = scanner.get("decodedOnFirstTry");
        if (first == null) {
            add(fileName, "scanner.decodedOnFirstTry", "is required");
        } else if (!first.isBoolean()) {
            add(fileName, "scanner.decodedOnFirstTry", "must be a boolean");
        }
    }

    private void validateExpect(String fileName, JsonNode expect, JsonNode entry) {
        if (expect == null) {
            return;
        }
        if (!expect.isObject()) {
            add(fileName, "expect", "must be an object");
            return;
        }
        unknownFields(fileName, "expect", expect, FixtureSchema.EXPECT_FIELDS);
        for (String required : FixtureSchema.EXPECT_FIELDS) {
            if (!expect.has(required)) {
                add(fileName, "expect." + required, "is required");
            }
        }
        for (String flag : FixtureSchema.FLAGS) {
            JsonNode value = expect.get(flag);
            if (value == null) {
                continue;
            }
            if (!value.isBoolean()) {
                add(fileName, "expect." + flag, "must be a boolean");
            } else {
                JsonNode manifestValue = entry.get(flag);
                if (manifestValue != null && manifestValue.isBoolean()
                        && manifestValue.booleanValue() != value.booleanValue()) {
                    add(fileName, "expect." + flag, "must equal the manifest value " + manifestValue.booleanValue());
                }
            }
        }
        for (String nullableString : new String[] {"total", "issuerId"}) {
            JsonNode value = expect.get(nullableString);
            if (value != null && !value.isNull() && !value.isString()) {
                add(fileName, "expect." + nullableString, "must be a string or null (a total is never a number)");
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode read(String fileName) {
        try {
            JsonNode node = MAPPER.readTree(Files.readString(dir.resolve(fileName)));
            if (node == null || node.isMissingNode()) {
                add(fileName, "$", "malformed JSON: the file is empty");
                return null;
            }
            return node;
        } catch (JacksonException | IOException e) {
            add(fileName, "$", "malformed JSON or unreadable file: " + firstLine(e.getMessage()));
            return null;
        }
    }

    private void unknownFields(String file, String prefix, JsonNode object, Set<String> allowed) {
        for (String name : object.propertyNames()) {
            if (!allowed.contains(name)) {
                add(file, prefix.isEmpty() ? name : prefix + "." + name,
                        "unknown field (the schema is closed; no buyer data or extras allowed)");
            }
        }
    }

    /** Reports "is required" for an absent value, and a type error for a value that is not a non-blank string. */
    private void requireNonBlankString(String file, String field, JsonNode value) {
        if (value == null) {
            add(file, field, "is required");
        } else if (!value.isString() || value.asString().isBlank()) {
            add(file, field, "must be a non-blank string");
        }
    }

    private void requireOneOf(String file, String field, JsonNode value, Set<String> allowed) {
        if (value == null) {
            add(file, field, "is required");
        } else if (!value.isString() || !allowed.contains(value.asString())) {
            add(file, field, "must be one of " + allowed.stream().sorted().toList());
        }
    }

    private static boolean isPresent(JsonNode node) {
        return node != null && !node.isNull();
    }

    private static String textOf(JsonNode node) {
        return node != null && node.isString() ? node.asString() : "";
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "";
        }
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline);
    }

    private void add(String file, String field, String message) {
        violations.add(new Violation(file, field, message));
    }
}
