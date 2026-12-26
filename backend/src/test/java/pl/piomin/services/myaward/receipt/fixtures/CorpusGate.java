package pl.piomin.services.myaward.receipt.fixtures;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The opt-in gate over the real receipt corpus (RCPT-08, plan 01-16). It validates first and stops at violations,
 * then checks the corpus is large enough, then computes the go/no-go rate. A {@code NO-GO} is a recordable decision
 * (D-10), not a failure; only {@code INVALID} (violations or a too-small corpus) fails the gate.
 */
final class CorpusGate {

    static final String GO = "GO";
    static final String NO_GO = "NO-GO";
    static final String INVALID = "INVALID";

    private CorpusGate() {
    }

    /**
     * @param violations schema or privacy violations; when present, no rate is computed
     * @param shortfalls the corpus is too small for a decision
     * @param stats      null when the corpus is invalid
     * @param verdict    {@link #GO} (rate at least 80 percent, D-10), {@link #NO_GO}, or {@link #INVALID}
     *                   (violations or a shortfall: the corpus cannot support a decision either way)
     */
    record Result(List<ManifestValidator.Violation> violations, List<String> shortfalls, CorpusStats stats,
                  String verdict) {

        /** True when the corpus is valid and large enough; says nothing about GO or NO-GO. */
        boolean passed() {
            return violations.isEmpty() && shortfalls.isEmpty();
        }

        String toMarkdown() {
            StringBuilder md = new StringBuilder();
            if (stats != null) {
                md.append(stats.toMarkdown()).append('\n');
            } else {
                md.append("# Receipt corpus report\n\n");
            }
            md.append("## Gate\n\n- Verdict: **").append(verdict).append("**");
            if (GO.equals(verdict) || NO_GO.equals(verdict)) {
                md.append(" (go line ").append(CorpusStats.GO_LINE_PERCENT).append(" %, decision to be recorded by the user)");
            }
            md.append('\n');
            for (ManifestValidator.Violation violation : violations) {
                md.append("- Violation: ").append(violation).append('\n');
            }
            for (String shortfall : shortfalls) {
                md.append("- Shortfall: ").append(shortfall).append('\n');
            }
            return md.toString();
        }
    }

    static Result evaluate(Path corpusDir, int minReceipts, int minSales) {
        List<ManifestValidator.Violation> violations = ManifestValidator.validate(corpusDir);
        if (!violations.isEmpty()) {
            return new Result(violations, List.of(), null, INVALID);
        }
        CorpusStats stats = CorpusStats.compute(corpusDir);
        List<String> shortfalls = new ArrayList<>();
        if (stats.totalReceipts() < minReceipts) {
            shortfalls.add("only " + stats.totalReceipts() + " receipts in the manifest, at least " + minReceipts
                    + " required (short by " + (minReceipts - stats.totalReceipts()) + ")");
        }
        if (stats.saleSampled() < minSales) {
            shortfalls.add("only " + stats.saleSampled() + " sale-type receipts, at least " + minSales
                    + " required (short by " + (minSales - stats.saleSampled()) + ")");
        }
        if (!shortfalls.isEmpty()) {
            return new Result(violations, List.copyOf(shortfalls), stats, INVALID);
        }
        return new Result(violations, List.of(), stats, stats.meetsLine() ? GO : NO_GO);
    }
}
