package pl.piomin.services.myaward.receipt.fixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.node.ObjectNode;

/** Validation of the receipt fixture schema and privacy rules (D-09). Synthetic corpora only; no Spring, no Docker. */
class ReceiptFixtureManifestTest {

    private static final String INDEX = "index.json";

    @TempDir
    Path dir;

    // ------------------------------------------------------------------ positive

    @Test
    @DisplayName("a corpus of three decoded and one undecodable sale receipt validates and scores 3 of 4")
    void validCorpus_validatesAndScoresThreeOfFour() {
        SyntheticCorpus.valid(dir).write();

        List<ManifestValidator.Violation> violations = ManifestValidator.validate(dir);
        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(violations).isEmpty();
        assertThat(stats.saleSampled()).isEqualTo(4);
        assertThat(stats.qualifying()).isEqualTo(3);
        assertThat(stats.rate()).isEqualTo(0.75);
    }

    @Test
    @DisplayName("the Markdown report names the failed receipt and its reason")
    void report_namesFailureAndReason() {
        SyntheticCorpus.valid(dir).write();

        String report = CorpusStats.compute(dir).toMarkdown();

        assertThat(report)
                .contains("rcpt-004")
                .contains("undecodable")
                .contains("VendorA")
                .contains("75.0 %");
    }

    @Test
    @DisplayName("a corpus of undecodable receipts only validates: failures are legitimate data")
    void onlyUndecodableReceipts_validate() {
        SyntheticCorpus.in(dir)
                .undecoded("rcpt-001", "VendorA", "sale", "qr-absent")
                .undecoded("rcpt-002", "VendorB", "sale", "undecodable")
                .undecoded("rcpt-003", "VendorB", "copy", "url-only")
                .write();

        assertThat(ManifestValidator.validate(dir)).isEmpty();
    }

    @Test
    @DisplayName("README.md next to the corpus is allowed")
    void readmeIsAllowed() {
        SyntheticCorpus.valid(dir).stray("README.md", "notice").write();

        assertThat(ManifestValidator.validate(dir)).isEmpty();
    }

    @Test
    @DisplayName("an empty receipts array is valid (the gate, not the validator, demands a minimum size)")
    void emptyReceiptsArray_validates() {
        SyntheticCorpus.in(dir).write();

        assertThat(ManifestValidator.validate(dir)).isEmpty();
    }

    @Test
    @DisplayName("a directory without index.json is reported as missing index.json")
    void missingIndex_isReported() {
        assertThat(ManifestValidator.validate(dir))
                .anySatisfy(v -> {
                    assertThat(v.file()).isEqualTo(INDEX);
                    assertThat(v.message()).contains("index.json is missing");
                });
    }

    @Test
    @DisplayName("a directory that does not exist is a violation, not an exception")
    void missingDirectory_isReported() {
        List<ManifestValidator.Violation> violations = ManifestValidator.validate(dir.resolve("nope"));

        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).message()).contains("does not exist");
    }

    // ------------------------------------------------------------------ negative matrix

    /** One mutation of the valid corpus and the file and field the violation must name. */
    private record Case(String name, Consumer<SyntheticCorpus> mutation, String file, String field) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static Arguments c(String name, Consumer<SyntheticCorpus> mutation, String file, String field) {
        return Arguments.of(new Case(name, mutation, file, field));
    }

    static Stream<Arguments> negativeCases() {
        return Stream.of(
                // privacy and file-name allow-list (T-01-31)
                c("stray .png image", s -> s.stray("receipt-photo.png", "x"), "receipt-photo.png", "file"),
                c("stray .PDF document (upper case)", s -> s.stray("scan.PDF", "x"), "scan.PDF", "file"),
                c("image named like a fixture", s -> s.stray("rcpt-009.jpg", "x"), "rcpt-009.jpg", "file"),
                c("stray file off the allow-list", s -> s.stray("notes.txt", "x"), "notes.txt", "file"),
                c("subdirectory", s -> s.subdirectory("raw"), "raw", "file"),
                c("unknown fixture field buyerName",
                        s -> s.mutateFixture("rcpt-001", f -> f.put("buyerName", "Somebody")),
                        "rcpt-001.json", "buyerName"),
                c("unknown nested scanner field",
                        s -> s.mutateFixture("rcpt-001", f -> ((ObjectNode) f.get("scanner")).put("operator", "x")),
                        "rcpt-001.json", "scanner.operator"),
                c("unknown nested expect field",
                        s -> s.mutateFixture("rcpt-001", f -> ((ObjectNode) f.get("expect")).put("buyerId", "x")),
                        "rcpt-001.json", "expect.buyerId"),
                c("unknown manifest-entry field", s -> s.mutateEntry(0, e -> e.put("buyerName", "x")),
                        INDEX, "receipts[0].buyerName"),
                c("unknown top-level manifest field", s -> s.mutateManifest(m -> m.put("extra", 1)),
                        INDEX, "extra"),
                c("unknown pilot field", s -> s.mutateManifest(m -> ((ObjectNode) m.get("pilot")).put("owner", "x")),
                        INDEX, "pilot.owner"),

                // manifest and files agree
                c("fixture file not listed in the manifest", s -> s.unlistedFixture("rcpt-009.json"),
                        "rcpt-009.json", "manifest"),
                c("manifest entry whose file is missing", s -> s.dropFixtureFile("rcpt-002"),
                        INDEX, "receipts[1].file"),
                c("two entries naming the same file", s -> s.mutateEntry(1, e -> e.put("file", "rcpt-001.json")),
                        INDEX, "receipts[1].file"),
                c("file value with a path separator", s -> s.mutateEntry(0, e -> e.put("file", "../rcpt-001.json")),
                        INDEX, "receipts[0].file"),
                c("duplicate id", s -> s.mutateEntry(1, e -> e.put("id", "rcpt-001")), INDEX, "receipts[1].id"),
                c("id not matching rcpt-NNN", s -> s.mutateEntry(0, e -> e.put("id", "receipt-1")),
                        INDEX, "receipts[0].id"),
                c("fixture id differs from the manifest id",
                        s -> s.mutateFixture("rcpt-001", f -> f.put("id", "rcpt-777")), "rcpt-001.json", "id"),
                c("fixture receiptType differs from the manifest",
                        s -> s.mutateFixture("rcpt-001", f -> f.put("receiptType", "copy")),
                        "rcpt-001.json", "receiptType"),
                c("fixture vendor differs from the manifest",
                        s -> s.mutateFixture("rcpt-001", f -> f.put("vendor", "OtherVendor")),
                        "rcpt-001.json", "vendor"),
                c("fixture expect flag differs from the manifest",
                        s -> s.mutateFixture("rcpt-001", f -> ((ObjectNode) f.get("expect")).put("hasTotal", false)),
                        "rcpt-001.json", "expect.hasTotal"),

                // decoded / failure consistency
                c("decoded true with a null file", s -> s.mutateEntry(0, e -> e.putNull("file")),
                        INDEX, "receipts[0].file"),
                c("decoded true with a failureReason",
                        s -> s.mutateEntry(0, e -> e.put("failureReason", "undecodable")),
                        INDEX, "receipts[0].failureReason"),
                c("decoded true with a null flag", s -> s.mutateEntry(0, e -> e.putNull("hasTotal")),
                        INDEX, "receipts[0].hasTotal"),
                c("decoded false with a file", s -> s.mutateEntry(3, e -> e.put("file", "rcpt-004.json")),
                        INDEX, "receipts[3].file"),
                c("decoded false with a null failureReason", s -> s.mutateEntry(3, e -> e.putNull("failureReason")),
                        INDEX, "receipts[3].failureReason"),
                c("decoded false with a failureReason outside the set",
                        s -> s.mutateEntry(3, e -> e.put("failureReason", "blurry")),
                        INDEX, "receipts[3].failureReason"),
                c("decoded false with a non-null flag", s -> s.mutateEntry(3, e -> e.put("structured", true)),
                        INDEX, "receipts[3].structured"),
                c("decoded not a boolean", s -> s.mutateEntry(0, e -> e.put("decoded", "yes")),
                        INDEX, "receipts[0].decoded"),
                c("missing vendor on an undecoded entry", s -> s.mutateEntry(3, e -> e.remove("vendor")),
                        INDEX, "receipts[3].vendor"),
                c("blank vendor", s -> s.mutateEntry(0, e -> e.put("vendor", " ")), INDEX, "receipts[0].vendor"),
                c("receiptType outside the set", s -> s.mutateEntry(0, e -> e.put("receiptType", "gift")),
                        INDEX, "receipts[0].receiptType"),

                // fixture content
                c("empty payloadRaw", s -> s.mutateFixture("rcpt-001", f -> f.put("payloadRaw", "")),
                        "rcpt-001.json", "payloadRaw"),
                c("capturedAt not an ISO date", s -> s.mutateFixture("rcpt-001", f -> f.put("capturedAt", "10.12.2026")),
                        "rcpt-001.json", "capturedAt"),
                c("capturedAt impossible date", s -> s.mutateFixture("rcpt-001", f -> f.put("capturedAt", "2026-02-30")),
                        "rcpt-001.json", "capturedAt"),
                c("unknown paper kind", s -> s.mutateFixture("rcpt-001", f -> f.put("paper", "papyrus")),
                        "rcpt-001.json", "paper"),
                c("blank scanner.decoder",
                        s -> s.mutateFixture("rcpt-001", f -> ((ObjectNode) f.get("scanner")).put("decoder", "")),
                        "rcpt-001.json", "scanner.decoder"),
                c("blank deviceModel", s -> s.mutateFixture("rcpt-001", f -> f.put("deviceModel", "")),
                        "rcpt-001.json", "deviceModel"),
                c("redactions not an array", s -> s.mutateFixture("rcpt-001", f -> f.put("redactions", "buyer tax id")),
                        "rcpt-001.json", "redactions"),
                c("redactions with a non-string element",
                        s -> s.mutateFixture("rcpt-001", f -> ((tools.jackson.databind.node.ArrayNode) f.get("redactions")).add(7)),
                        "rcpt-001.json", "redactions[1]"),
                c("expect.total a number instead of a string",
                        s -> s.mutateFixture("rcpt-001", f -> ((ObjectNode) f.get("expect")).put("total", 12.5)),
                        "rcpt-001.json", "expect.total"),
                c("missing fixture field deviceModel", s -> s.mutateFixture("rcpt-001", f -> f.remove("deviceModel")),
                        "rcpt-001.json", "deviceModel"),

                // manifest header
                c("manifest without schemaVersion", s -> s.mutateManifest(m -> m.remove("schemaVersion")),
                        INDEX, "schemaVersion"),
                c("schemaVersion 2", s -> s.mutateManifest(m -> m.put("schemaVersion", 2)), INDEX, "schemaVersion"),
                c("jurisdiction outside the set",
                        s -> s.mutateManifest(m -> ((ObjectNode) m.get("pilot")).put("jurisdiction", "Mars")),
                        INDEX, "pilot.jurisdiction"),
                c("blank pilot company",
                        s -> s.mutateManifest(m -> ((ObjectNode) m.get("pilot")).put("company", " ")),
                        INDEX, "pilot.company"),
                c("manifest without receipts", s -> s.mutateManifest(m -> m.remove("receipts")), INDEX, "receipts"),

                // unparseable files
                c("malformed JSON fixture", s -> s.overwriteRaw("rcpt-002.json", "{ not json"),
                        "rcpt-002.json", "$"),
                c("malformed JSON manifest", s -> s.overwriteRaw(INDEX, "[[["), INDEX, "$"),
                c("empty fixture file", s -> s.overwriteRaw("rcpt-003.json", ""), "rcpt-003.json", "$"));
    }

    @ParameterizedTest(name = "[{index}] rejects: {0}")
    @MethodSource("negativeCases")
    void invalidCorpus_isRejectedWithFileAndField(Case invalid) {
        SyntheticCorpus corpus = SyntheticCorpus.valid(dir);
        invalid.mutation().accept(corpus);
        corpus.write();

        List<ManifestValidator.Violation> violations = ManifestValidator.validate(dir);

        assertThat(violations)
                .as("violations for '%s'", invalid.name())
                .anySatisfy(v -> {
                    assertThat(v.file()).isEqualTo(invalid.file());
                    assertThat(v.field()).isEqualTo(invalid.field());
                    assertThat(v.message()).isNotBlank();
                });
    }

    @Test
    @DisplayName("an untouched valid corpus yields none of the matrix violations (the matrix is not vacuous)")
    void negativeMatrix_baselineIsValid() {
        SyntheticCorpus.valid(dir).write();

        assertThat(ManifestValidator.validate(dir)).isEmpty();
    }

    // ------------------------------------------------------------------ real corpus

    @Test
    @DisplayName("the committed corpus under src/test/resources/receipt-fixtures validates")
    void realCorpus_validates() {
        Path realDir = ManifestValidator.corpusDir();
        assumeTrue(Files.exists(realDir.resolve(INDEX)), "no real corpus committed yet");

        assertThat(ManifestValidator.validate(realDir)).isEmpty();
    }
}
