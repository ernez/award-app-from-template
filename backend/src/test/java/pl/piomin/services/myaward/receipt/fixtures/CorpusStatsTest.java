package pl.piomin.services.myaward.receipt.fixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The go/no-go arithmetic (D-10) and the corpus gate, over generated synthetic corpora. */
class CorpusStatsTest {

    @TempDir
    Path dir;

    private int next = 1;

    private String id() {
        return String.format("rcpt-%03d", next++);
    }

    /** A corpus of sale receipts: {@code qualifying} complete ones and {@code failing} undecodable ones. */
    private SyntheticCorpus sales(int qualifying, int failing) {
        SyntheticCorpus corpus = SyntheticCorpus.in(dir);
        for (int i = 0; i < qualifying; i++) {
            corpus.decoded(id(), "VendorA", "sale");
        }
        for (int i = 0; i < failing; i++) {
            corpus.undecoded(id(), "VendorA", "sale", "undecodable");
        }
        return corpus;
    }

    // ------------------------------------------------------------------ rate arithmetic

    @Test
    @DisplayName("10 of 10 sale receipts qualifying gives rate 1.0")
    void tenOfTen_rateOne() {
        sales(10, 0).write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.rate()).isEqualTo(1.0);
        assertThat(stats.failures()).isEmpty();
    }

    @Test
    @DisplayName("8 of 10 gives exactly 0.8 and sits on the go line")
    void eightOfTen_exactlyOnTheLine() {
        sales(8, 2).write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.rate()).isEqualTo(0.8);
        assertThat(stats.meetsLine()).isTrue();
        assertThat(CorpusGate.evaluate(dir, 1, 1).verdict()).isEqualTo(CorpusGate.GO);
    }

    @Test
    @DisplayName("7 of 10 gives 0.7, below the line")
    void sevenOfTen_belowTheLine() {
        sales(7, 3).write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.rate()).isEqualTo(0.7);
        assertThat(stats.meetsLine()).isFalse();
    }

    @Test
    @DisplayName("a decoded sale receipt without a total does not qualify and is listed as incomplete")
    void decodedWithoutTotal_isIncomplete() {
        sales(3, 0).decoded(id(), "VendorA", "sale", true, false, true).write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.saleSampled()).isEqualTo(4);
        assertThat(stats.qualifying()).isEqualTo(3);
        assertThat(stats.failures()).singleElement().satisfies(f -> {
            assertThat(f.id()).isEqualTo("rcpt-004");
            assertThat(f.reason()).isEqualTo(CorpusStats.INCOMPLETE);
        });
    }

    @Test
    @DisplayName("decoded without structure or without a unique id does not qualify either")
    void decodedWithoutStructureOrId_isIncomplete() {
        sales(0, 0)
                .decoded(id(), "VendorA", "sale", false, true, true)
                .decoded(id(), "VendorA", "sale", true, true, false)
                .write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.qualifying()).isZero();
        assertThat(stats.failures()).hasSize(2).allSatisfy(f -> assertThat(f.reason()).isEqualTo("incomplete"));
    }

    @Test
    @DisplayName("copy, proforma, training and refund receipts are outside numerator and denominator, even undecoded")
    void nonSaleTypes_areExcluded() {
        sales(4, 1)
                .decoded(id(), "VendorA", "copy")
                .undecoded(id(), "VendorA", "proforma", "qr-absent")
                .undecoded(id(), "VendorA", "training", "undecodable")
                .undecoded(id(), "VendorA", "refund", "other")
                .write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.totalReceipts()).isEqualTo(9);
        assertThat(stats.saleSampled()).isEqualTo(5);
        assertThat(stats.qualifying()).isEqualTo(4);
        assertThat(stats.rate()).isEqualTo(0.8);
        assertThat(stats.excludedByType()).containsOnlyKeys("copy", "proforma", "training", "refund");
        assertThat(stats.failures()).singleElement().satisfies(f -> assertThat(f.reason()).isEqualTo("undecodable"));
    }

    @Test
    @DisplayName("zero sale receipts gives rate 0 and denominator 0 without a division error, and is never a GO")
    void zeroSales_rateZero() {
        SyntheticCorpus.in(dir).decoded(id(), "VendorA", "copy").write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.saleSampled()).isZero();
        assertThat(stats.rate()).isZero();
        assertThat(stats.meetsLine()).isFalse();
        assertThat(stats.toMarkdown()).contains("0.0 %");
    }

    @Test
    @DisplayName("a vendor whose receipts all failed still has a row, and vendors are reported separately")
    void perVendorRows_includeAllFailedVendor() {
        SyntheticCorpus.in(dir)
                .decoded(id(), "VendorA", "sale")
                .decoded(id(), "VendorA", "sale")
                .undecoded(id(), "VendorB", "sale", "opaque-token")
                .undecoded(id(), "VendorB", "sale", "url-only")
                .write();

        CorpusStats stats = CorpusStats.compute(dir);

        assertThat(stats.vendors()).hasSize(2);
        assertThat(stats.vendors().get(0)).isEqualTo(new CorpusStats.VendorRow("VendorA", 2, 2));
        assertThat(stats.vendors().get(1)).isEqualTo(new CorpusStats.VendorRow("VendorB", 2, 0));
        assertThat(stats.vendors().get(1).rate()).isZero();
        assertThat(stats.failures()).extracting(CorpusStats.Failure::reason).containsExactly("opaque-token", "url-only");
        assertThat(stats.toMarkdown()).contains("VendorB").contains("opaque-token").contains("url-only");
    }

    @Test
    @DisplayName("scoring a directory without index.json is an error, not a silent zero")
    void computeWithoutIndex_throws() {
        assertThatThrownBy(() -> CorpusStats.compute(dir)).isInstanceOf(java.io.UncheckedIOException.class);
    }

    // ------------------------------------------------------------------ gate

    @Test
    @DisplayName("fewer than 30 receipts fails the gate with the shortfall named")
    void gate_tooFewReceipts_fails() {
        sales(24, 1).write();

        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(result.passed()).isFalse();
        assertThat(result.verdict()).isEqualTo(CorpusGate.INVALID);
        assertThat(result.shortfalls()).singleElement().satisfies(s -> assertThat(s)
                .contains("only 25 receipts").contains("at least 30").contains("short by 5"));
    }

    @Test
    @DisplayName("30 receipts with fewer than 20 sales fails the gate")
    void gate_tooFewSales_fails() {
        SyntheticCorpus corpus = sales(12, 3);
        for (int i = 0; i < 15; i++) {
            corpus.decoded(id(), "VendorA", "copy");
        }
        corpus.write();

        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(CorpusStats.compute(dir).totalReceipts()).isEqualTo(30);
        assertThat(result.passed()).isFalse();
        assertThat(result.shortfalls()).singleElement().satisfies(s -> assertThat(s)
                .contains("only 15 sale-type receipts").contains("at least 20"));
    }

    @Test
    @DisplayName("an invalid corpus fails with its violations before any rate is computed")
    void gate_invalidCorpus_failsWithViolationsAndNoRate() {
        sales(25, 5).mutateFixture("rcpt-001", f -> f.put("buyerName", "Somebody")).write();

        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(result.passed()).isFalse();
        assertThat(result.verdict()).isEqualTo(CorpusGate.INVALID);
        assertThat(result.stats()).isNull();
        assertThat(result.violations()).anySatisfy(v -> {
            assertThat(v.file()).isEqualTo("rcpt-001.json");
            assertThat(v.field()).isEqualTo("buyerName");
        });
        assertThat(result.toMarkdown()).contains("rcpt-001.json").contains("buyerName");
    }

    @Test
    @DisplayName("a missing index.json fails the gate: it is not vacuously green")
    void gate_missingIndex_fails() {
        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(result.passed()).isFalse();
        assertThat(result.violations()).anySatisfy(v -> assertThat(v.message()).contains("index.json is missing"));
    }

    @Test
    @DisplayName("30 receipts with 24 qualifying of 25 sales passes the gate and reports GO")
    void gate_twentyFourOfTwentyFive_isGo() {
        SyntheticCorpus corpus = sales(24, 1);
        for (int i = 0; i < 5; i++) {
            corpus.decoded(id(), "VendorA", "copy");
        }
        corpus.write();

        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(result.passed()).isTrue();
        assertThat(result.verdict()).isEqualTo(CorpusGate.GO);
        assertThat(result.stats().saleSampled()).isEqualTo(25);
        assertThat(result.stats().qualifying()).isEqualTo(24);
        assertThat(result.toMarkdown()).contains("GO").contains("96.0 %");
    }

    @Test
    @DisplayName("18 qualifying of 25 sales passes the gate and reports NO-GO: a recordable result, not a failure")
    void gate_eighteenOfTwentyFive_isNoGoButPasses() {
        SyntheticCorpus corpus = sales(18, 7);
        for (int i = 0; i < 5; i++) {
            corpus.decoded(id(), "VendorA", "copy");
        }
        corpus.write();

        CorpusGate.Result result = CorpusGate.evaluate(dir, 30, 20);

        assertThat(result.passed()).isTrue();
        assertThat(result.verdict()).isEqualTo(CorpusGate.NO_GO);
        assertThat(result.toMarkdown()).contains("NO-GO").contains("72.0 %").contains("undecodable");
    }

    @Test
    @DisplayName("exactly 79 of 100 is NO-GO and 80 of 100 is GO (integer arithmetic on the line)")
    void gate_boundaryIsExact() {
        sales(79, 21).write();
        assertThat(CorpusGate.evaluate(dir, 1, 1).verdict()).isEqualTo(CorpusGate.NO_GO);

        deleteAll();
        next = 1;
        sales(80, 20).write();
        assertThat(CorpusGate.evaluate(dir, 1, 1).verdict()).isEqualTo(CorpusGate.GO);
    }

    private void deleteAll() {
        try (var files = Files.list(dir)) {
            files.forEach(p -> p.toFile().delete());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
