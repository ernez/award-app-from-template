package pl.piomin.services.myaward.receipt.fixtures;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The go/no-go figures of the receipt discovery (D-10), computed one way only:
 *
 * <pre>
 * rate = sale receipts that decoded AND are structured AND have a total AND have a unique identifier
 *        / sale receipts sampled
 * </pre>
 *
 * Receipts whose QR did not decode stay in the denominator, so the rate cannot be raised by dropping hard receipts.
 * {@code copy}, {@code proforma}, {@code training} and {@code refund} documents are outside both numerator and
 * denominator and are only counted separately. Run {@link ManifestValidator} first: this class trusts the manifest.
 *
 * @param totalReceipts all manifest entries, whatever their type
 * @param saleSampled   the denominator
 * @param qualifying    the numerator
 * @param vendors       per-vendor rows over sale receipts, including vendors that only have failures
 * @param failures      every sale receipt that does not qualify, with its reason
 * @param excludedByType non-sale entries per receipt type (outside the rate)
 */
record CorpusStats(
        int totalReceipts,
        int saleSampled,
        int qualifying,
        List<VendorRow> vendors,
        List<Failure> failures,
        Map<String, Integer> excludedByType) {

    /** Reason given to a sale receipt that decoded but lacks structure, a total or a unique identifier. */
    static final String INCOMPLETE = "incomplete";

    /** D-10: the line is about 80 percent. A rate below it is a no-go. */
    static final int GO_LINE_PERCENT = 80;

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    record VendorRow(String vendor, int sampled, int qualifying) {
        double rate() {
            return sampled == 0 ? 0.0 : (double) qualifying / sampled;
        }
    }

    record Failure(String id, String vendor, String reason) {
    }

    /** Qualifying over sampled; 0 when no sale receipt was sampled. */
    double rate() {
        return saleSampled == 0 ? 0.0 : (double) qualifying / saleSampled;
    }

    /** Whether the rate reaches {@link #GO_LINE_PERCENT}, in integer arithmetic so 8 of 10 is exactly on the line. */
    boolean meetsLine() {
        return saleSampled > 0 && (long) qualifying * 100 >= (long) GO_LINE_PERCENT * saleSampled;
    }

    static CorpusStats compute(Path corpusDir) {
        JsonNode receipts = readReceipts(corpusDir);
        int total = 0;
        int sales = 0;
        int ok = 0;
        Map<String, int[]> perVendor = new TreeMap<>();
        List<Failure> failures = new ArrayList<>();
        Map<String, Integer> excluded = new TreeMap<>();

        for (JsonNode entry : receipts) {
            total++;
            String id = text(entry, "id");
            String vendor = text(entry, "vendor");
            String type = text(entry, "receiptType");
            if (!FixtureSchema.SALE.equals(type)) {
                excluded.merge(type, 1, Integer::sum);
                continue;
            }
            sales++;
            int[] row = perVendor.computeIfAbsent(vendor, v -> new int[2]);
            row[0]++;
            if (qualifies(entry)) {
                ok++;
                row[1]++;
            } else {
                String reason = flag(entry, "decoded") ? INCOMPLETE : text(entry, "failureReason");
                failures.add(new Failure(id, vendor, reason.isEmpty() ? "unknown" : reason));
            }
        }
        List<VendorRow> rows = perVendor.entrySet().stream()
                .map(e -> new VendorRow(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
        return new CorpusStats(total, sales, ok, rows, List.copyOf(failures), Map.copyOf(excluded));
    }

    /** The one definition of a qualifying receipt: decoded, structured, has a total, has a unique identifier. */
    private static boolean qualifies(JsonNode entry) {
        return flag(entry, "decoded") && flag(entry, "structured") && flag(entry, "hasTotal")
                && flag(entry, "hasUniqueId");
    }

    String toMarkdown() {
        StringBuilder md = new StringBuilder();
        md.append("# Receipt corpus report\n\n");
        md.append("- Receipts in the manifest: ").append(totalReceipts).append('\n');
        md.append("- Sale-type receipts sampled (denominator): ").append(saleSampled).append('\n');
        md.append("- Qualifying sale receipts (numerator): ").append(qualifying).append('\n');
        md.append("- Rate: ").append(percent(rate())).append(" (go line ").append(GO_LINE_PERCENT).append(" %)\n");
        md.append("- Excluded from the rate (not sale type): ");
        if (excludedByType.isEmpty()) {
            md.append("none\n");
        } else {
            md.append(new TreeMap<>(excludedByType).entrySet().stream()
                    .map(e -> e.getKey() + " " + e.getValue()).reduce((a, b) -> a + ", " + b).orElse("")).append('\n');
        }
        md.append("\n## Per vendor (sale receipts)\n\n| Vendor | Sampled | Qualifying | Rate |\n|---|---|---|---|\n");
        for (VendorRow row : vendors) {
            md.append("| ").append(cell(row.vendor())).append(" | ").append(row.sampled()).append(" | ")
                    .append(row.qualifying()).append(" | ").append(percent(row.rate())).append(" |\n");
        }
        md.append("\n## Failures (sale receipts that do not qualify)\n\n");
        if (failures.isEmpty()) {
            md.append("None.\n");
        } else {
            md.append("| Id | Vendor | Reason |\n|---|---|---|\n");
            for (Failure failure : failures) {
                md.append("| ").append(cell(failure.id())).append(" | ").append(cell(failure.vendor()))
                        .append(" | ").append(cell(failure.reason())).append(" |\n");
            }
        }
        return md.toString();
    }

    private static String percent(double rate) {
        return String.format(Locale.ROOT, "%.1f %%", rate * 100);
    }

    private static String cell(String value) {
        return value.replace("|", "\\|");
    }

    private static JsonNode readReceipts(Path corpusDir) {
        Path index = corpusDir.resolve(FixtureSchema.INDEX_FILE);
        try {
            JsonNode receipts = MAPPER.readTree(Files.readString(index)).get("receipts");
            if (receipts == null || !receipts.isArray()) {
                throw new IllegalStateException(index + " has no receipts array; validate the corpus first");
            }
            return receipts;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + index, e);
        }
    }

    private static boolean flag(JsonNode node, String name) {
        JsonNode value = node.get(name);
        return value != null && value.isBoolean() && value.booleanValue();
    }

    private static String text(JsonNode node, String name) {
        JsonNode value = node.get(name);
        return value != null && value.isString() ? value.asString() : "";
    }
}
