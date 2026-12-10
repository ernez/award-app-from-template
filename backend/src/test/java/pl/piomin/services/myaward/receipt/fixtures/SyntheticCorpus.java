package pl.piomin.services.myaward.receipt.fixtures;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Builds a fictional receipt corpus in a temporary directory, as JSON trees that a test can mutate before
 * {@link #write()}. All payloads are invented text ({@code FICTIONAL-SYNTHETIC...}), never a real receipt.
 */
final class SyntheticCorpus {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Path dir;
    private final ObjectNode manifest = MAPPER.createObjectNode();
    private final ArrayNode receipts = MAPPER.createArrayNode();
    private final Map<String, ObjectNode> fixtures = new LinkedHashMap<>();
    private final List<Runnable> afterWrite = new ArrayList<>();

    private SyntheticCorpus(Path dir) {
        this.dir = dir;
        manifest.put("schemaVersion", FixtureSchema.SCHEMA_VERSION);
        manifest.putObject("pilot").put("company", "Synthetic Shop d.o.o.").put("jurisdiction", "other");
        manifest.set("receipts", receipts);
    }

    /** An empty corpus (manifest only) in {@code dir}. */
    static SyntheticCorpus in(Path dir) {
        return new SyntheticCorpus(dir);
    }

    /** Three decoded sale receipts and one undecodable sale receipt, all from one vendor. A valid corpus. */
    static SyntheticCorpus valid(Path dir) {
        return in(dir)
                .decoded("rcpt-001", "VendorA", "sale")
                .decoded("rcpt-002", "VendorA", "sale")
                .decoded("rcpt-003", "VendorA", "sale")
                .undecoded("rcpt-004", "VendorA", "sale", "undecodable");
    }

    /** A decoded receipt with structured, total and identifier all present. */
    SyntheticCorpus decoded(String id, String vendor, String receiptType) {
        return decoded(id, vendor, receiptType, true, true, true);
    }

    SyntheticCorpus decoded(String id, String vendor, String receiptType,
                            boolean structured, boolean hasTotal, boolean hasUniqueId) {
        String file = id + ".json";
        ObjectNode entry = receipts.addObject();
        entry.put("id", id).put("vendor", vendor).put("receiptType", receiptType).put("decoded", true);
        entry.put("file", file).putNull("failureReason");
        entry.put("structured", structured).put("hasTotal", hasTotal).put("hasUniqueId", hasUniqueId);

        ObjectNode fixture = MAPPER.createObjectNode();
        fixture.put("id", id);
        fixture.put("payloadRaw", "FICTIONAL-SYNTHETIC;issuer=0000000000000;no=" + id + ";total=12.50;buyer=XXXXXXXXXX");
        fixture.putArray("redactions").add("buyer tax id");
        fixture.put("capturedAt", "2026-12-10");
        fixture.put("vendor", vendor).put("deviceModel", "SYN-100").putNull("softwareVersion");
        fixture.put("receiptType", receiptType).put("paper", "thermal");
        fixture.putObject("scanner").put("decoder", "KScan 0.10.0 android").put("decodedOnFirstTry", true);
        fixture.putObject("expect").put("structured", structured).put("hasTotal", hasTotal)
                .put("hasUniqueId", hasUniqueId).put("total", "12.50").put("issuerId", "0000000000000");
        fixtures.put(file, fixture);
        return this;
    }

    /** A receipt whose QR did not decode: stays in the manifest as a failure, with no file and no flags. */
    SyntheticCorpus undecoded(String id, String vendor, String receiptType, String failureReason) {
        ObjectNode entry = receipts.addObject();
        entry.put("id", id).put("vendor", vendor).put("receiptType", receiptType).put("decoded", false);
        entry.putNull("file").put("failureReason", failureReason);
        entry.putNull("structured").putNull("hasTotal").putNull("hasUniqueId");
        return this;
    }

    // ------------------------------------------------------------ mutations (before write)

    SyntheticCorpus mutateManifest(Consumer<ObjectNode> mutation) {
        mutation.accept(manifest);
        return this;
    }

    SyntheticCorpus mutateEntry(int index, Consumer<ObjectNode> mutation) {
        mutation.accept((ObjectNode) receipts.get(index));
        return this;
    }

    SyntheticCorpus mutateFixture(String id, Consumer<ObjectNode> mutation) {
        mutation.accept(fixtures.get(id + ".json"));
        return this;
    }

    /** Drops a fixture file from the corpus without touching the manifest (a listed but missing file). */
    SyntheticCorpus dropFixtureFile(String id) {
        fixtures.remove(id + ".json");
        return this;
    }

    /** Writes an extra file after the corpus; the content is a stray, never a valid fixture. */
    SyntheticCorpus stray(String name, String content) {
        afterWrite.add(() -> writeText(dir.resolve(name), content));
        return this;
    }

    /** Writes a fixture-named file that the manifest does not list (a valid-looking fixture copy of rcpt-001). */
    SyntheticCorpus unlistedFixture(String name) {
        afterWrite.add(() -> writeJson(dir.resolve(name), fixtures.get("rcpt-001.json")));
        return this;
    }

    /** Replaces the text of a written file, for example with malformed JSON. */
    SyntheticCorpus overwriteRaw(String name, String content) {
        afterWrite.add(() -> writeText(dir.resolve(name), content));
        return this;
    }

    SyntheticCorpus subdirectory(String name) {
        afterWrite.add(() -> {
            try {
                Files.createDirectories(dir.resolve(name));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return this;
    }

    /** Writes index.json and every fixture, then the stray files. Returns the directory. */
    Path write() {
        writeJson(dir.resolve(FixtureSchema.INDEX_FILE), manifest);
        fixtures.forEach((file, fixture) -> writeJson(dir.resolve(file), fixture));
        afterWrite.forEach(Runnable::run);
        return dir;
    }

    /** The receipt entries as written, for assertions. */
    JsonNode manifestTree() {
        return manifest;
    }

    private static void writeJson(Path file, JsonNode node) {
        writeText(file, MAPPER.writeValueAsString(node));
    }

    private static void writeText(Path file, String content) {
        try {
            Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
