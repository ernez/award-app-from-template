package pl.piomin.services.myaward.receipt.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Opt-in gate over the real receipt corpus, run by plan 01-16 to obtain the go/no-go figures (RCPT-08, D-10):
 * {@code (cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true)}.
 *
 * <p>Without the property the test is reported as skipped, never as passed (T-01-33). It fails only when the corpus
 * is invalid or too small; a NO-GO is a recordable result and does not fail it.
 */
class ReceiptCorpusGateTest {

    static final int MIN_RECEIPTS = 30;
    static final int MIN_SALES = 20;
    static final Path DEFAULT_REPORT = Path.of("target", "receipt-corpus-report.md");

    /** The report path: {@code -Dreceipt.corpus.report=...} lets a caller keep the default report untouched. */
    static Path reportPath() {
        String configured = System.getProperty("receipt.corpus.report");
        return configured == null || configured.isBlank() ? DEFAULT_REPORT : Path.of(configured);
    }

    @Test
    @EnabledIfSystemProperty(named = "receipt.corpus.gate", matches = "true")
    @DisplayName("the real corpus is valid, large enough, and the go/no-go report is written")
    void realCorpus_gateEvaluatesAndWritesReport() throws IOException {
        Path corpusDir = ManifestValidator.corpusDir();

        CorpusGate.Result result = CorpusGate.evaluate(corpusDir, MIN_RECEIPTS, MIN_SALES);

        String report = "Corpus directory: " + corpusDir.toAbsolutePath() + "\n\n" + result.toMarkdown();
        System.out.println(report);
        Path reportFile = reportPath().toAbsolutePath();
        Files.createDirectories(reportFile.getParent());
        Files.writeString(reportFile, report, StandardCharsets.UTF_8);

        assertThat(result.passed()).as("the corpus must be valid and large enough:%n%s", report).isTrue();
    }
}
