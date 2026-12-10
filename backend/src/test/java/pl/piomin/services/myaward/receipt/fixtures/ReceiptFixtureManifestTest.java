package pl.piomin.services.myaward.receipt.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Validation of the receipt fixture schema and privacy rules (D-09). Synthetic corpora only; no Spring, no Docker. */
class ReceiptFixtureManifestTest {

    @TempDir
    Path dir;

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
}
