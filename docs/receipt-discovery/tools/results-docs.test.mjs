// Consistency test between the committed corpus, RECEIPT-FORMAT.md, GO-NO-GO.md and the gate report (plan 01-16).
// Run: node --test docs/receipt-discovery/tools/results-docs.test.mjs
// It runs the real gate once for the committed corpus into a temp report (-Dreceipt.corpus.report), so it never
// depends on backend/target/ state or on what another test or `mvnw clean` left there:
//   (cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true)
// It FAILS (never skips) when the corpus is absent or the gate cannot run. No payload text appears in this file.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const REPO = resolve(HERE, '..', '..', '..');
const CORPUS = join(REPO, 'backend', 'src', 'test', 'resources', 'receipt-fixtures');
const FORMAT = join(REPO, 'docs', 'receipt-discovery', 'RECEIPT-FORMAT.md');
const GO_NO_GO = join(REPO, 'docs', 'receipt-discovery', 'GO-NO-GO.md');

function mustRead(path, hint) {
  assert.ok(existsSync(path), `missing ${path}${hint ? `: ${hint}` : ''}`);
  return readFileSync(path, 'utf8');
}

let gateReport;
/** Runs the gate for the committed corpus into a private temp report, once per process. */
function realGateReport() {
  if (gateReport === undefined) {
    const out = join(mkdtempSync(join(tmpdir(), 'rcpt-gate-')), 'receipt-corpus-report.md');
    const slash = (p) => p.replace(/\\/g, '/');
    const r = spawnSync('bash', ['-c',
      `cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true -Dreceipt.corpus.report="${slash(out)}" -Djacoco.skip=true`],
    { cwd: REPO, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024, timeout: 600_000 });
    // The gate test fails on purpose while the corpus is INVALID or NO-GO, so Maven's exit status is not the signal:
    // the report file is. Without a report the run itself failed (compile error, timeout, missing JDK).
    assert.ok(existsSync(out), `the gate run for the committed corpus wrote no report (exit ${r.status}):\n${(r.stdout || '').slice(-3000)}${(r.stderr || '').slice(-1000)}`);
    gateReport = mustRead(out, 'the gate did not write its report');
  }
  return gateReport;
}

function loadAll() {
  const index = JSON.parse(mustRead(join(CORPUS, 'index.json'), 'the corpus is absent'));
  const fixtures = readdirSync(CORPUS).filter((n) => /^rcpt-\d{3}\.json$/.test(n))
    .map((n) => JSON.parse(readFileSync(join(CORPUS, n), 'utf8')));
  return {
    index, fixtures,
    format: mustRead(FORMAT),
    goNoGo: mustRead(GO_NO_GO),
    report: realGateReport(),
  };
}

/** The text of a level-2 section (from its heading to the next level-2 heading). */
export function section(markdown, heading) {
  const lines = markdown.split(/\r?\n/);
  const start = lines.findIndex((l) => l.trim() === `## ${heading}`);
  if (start < 0) return null;
  let end = lines.length;
  for (let i = start + 1; i < lines.length; i++) {
    if (/^## /.test(lines[i])) { end = i; break; }
  }
  return lines.slice(start + 1, end).join('\n');
}

const num = (text, re) => {
  const m = text.match(re);
  return m ? m[1] : null;
};

/** Returns a list of problems; empty means consistent. */
export function checkDocs({ index, fixtures, format, goNoGo, report }) {
  const problems = [];
  const receipts = index.receipts;

  // (a) every vendor has a ### heading under ## Per vendor in RECEIPT-FORMAT.md
  const perVendor = section(format, 'Per vendor');
  if (perVendor === null) problems.push('RECEIPT-FORMAT.md has no "## Per vendor" section');
  const vendorHeadings = new Set((perVendor ?? '').split(/\r?\n/).filter((l) => l.startsWith('### ')).map((l) => l.slice(4).trim()));
  for (const vendor of new Set(receipts.map((r) => r.vendor))) {
    if (!vendorHeadings.has(vendor)) problems.push(`vendor without a section in RECEIPT-FORMAT.md: ${vendor}`);
  }

  // (b) every failure reason in the manifest, and every non-qualifying sale id, appears under ## Failures
  const failures = section(goNoGo, 'Failures');
  if (failures === null) problems.push('GO-NO-GO.md has no "## Failures" section');
  for (const reason of new Set(receipts.map((r) => r.failureReason).filter(Boolean))) {
    if (!(failures ?? '').includes(reason)) problems.push(`failure reason missing from GO-NO-GO.md: ${reason}`);
  }
  for (const r of receipts) {
    const qualifies = r.decoded && r.structured && r.hasTotal && r.hasUniqueId;
    if (r.receiptType === 'sale' && !qualifies && !(failures ?? '').includes(r.id)) {
      problems.push(`non-qualifying sale ${r.id} missing from the Failures section of GO-NO-GO.md`);
    }
  }

  // (c0) the report must be for the committed corpus (the intake tool's synthetic end-to-end run writes the same file)
  if (!/Corpus directory: .*receipt-fixtures\s/.test(report)) {
    problems.push('the gate report is not for the committed corpus (rerun the gate without -Dreceipt.corpus.dir)');
  }

  // (c) figures and verdict equal the gate report
  const computation = section(goNoGo, 'Computation') ?? '';
  const pairs = [
    ['denominator', /Denominator: (\d+)/, /\(denominator\): (\d+)/],
    ['qualifying', /Qualifying: (\d+)/, /\(numerator\): (\d+)/],
    ['rate', /Rate: ([\d.]+) %/, /Rate: ([\d.]+) %/],
  ];
  for (const [name, docRe, reportRe] of pairs) {
    const inDoc = num(computation, docRe);
    const inReport = num(report, reportRe);
    if (inReport === null) problems.push(`the gate report has no ${name}`);
    else if (inDoc !== inReport) problems.push(`${name} differs: GO-NO-GO.md ${inDoc} vs gate report ${inReport}`);
  }
  const verdictInDoc = num(section(goNoGo, 'Verdict') ?? '', /^Verdict: ([A-Z-]+)\s*$/m);
  const verdictInReport = num(report, /Verdict: \*\*([A-Z-]+)\*\*/);
  if (verdictInReport === null) problems.push('the gate report has no verdict');
  else if (verdictInDoc !== verdictInReport) problems.push(`verdict differs: GO-NO-GO.md ${verdictInDoc} vs gate report ${verdictInReport}`);

  // (d) the Decision section is present
  if (section(goNoGo, 'Decision') === null) problems.push('GO-NO-GO.md has no "## Decision" section');

  // (e) no payload in the documents: no whole payload, and no run of more than 80 characters of one
  for (const f of fixtures) {
    const p = f.payloadRaw;
    for (const [name, doc] of [['RECEIPT-FORMAT.md', format], ['GO-NO-GO.md', goNoGo]]) {
      if (doc.includes(p)) problems.push(`${name} contains the full payload of ${f.id}`);
      for (let i = 0; i + 81 <= p.length; i += 1) {
        if (doc.includes(p.slice(i, i + 81))) {
          problems.push(`${name} contains more than 80 characters of the payload of ${f.id}`);
          break;
        }
      }
    }
  }
  return problems;
}

describe('documents match the corpus and the gate report', () => {
  const all = loadAll();

  test('the documents are consistent', () => {
    assert.deepEqual(checkDocs(all), []);
  });

  test('the corpus is not empty and the Decision section is present', () => {
    assert.ok(all.index.receipts.length > 0);
    assert.ok(section(all.goNoGo, 'Decision') !== null);
  });
});

describe('mutations are detected', () => {
  const all = loadAll();
  const expectProblem = (mutated, pattern) => {
    const problems = checkDocs(mutated);
    assert.ok(problems.some((p) => pattern.test(p)), `expected a problem matching ${pattern}, got ${JSON.stringify(problems)}`);
  };

  test('a vendor heading removed from the format document', () => {
    const vendor = all.index.receipts[0].vendor;
    expectProblem({ ...all, format: all.format.replace(`### ${vendor}`, '### something else') }, /vendor without a section/);
  });

  test('a gate report for another corpus directory', () => {
    expectProblem({ ...all, report: all.report.replace(/Corpus directory: .*/, 'Corpus directory: /tmp/rcpt-intake-e2e/corpus') }, /not for the committed corpus/);
  });

  test('a different rate', () => {
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(/Rate: [\d.]+ %/, 'Rate: 99.9 %') }, /rate differs/);
  });

  test('a different denominator and qualifying count', () => {
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(/Denominator: \d+/, 'Denominator: 999') }, /denominator differs/);
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(/Qualifying: \d+/, 'Qualifying: 999') }, /qualifying differs/);
  });

  test('a different verdict', () => {
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(/^Verdict: [A-Z-]+\s*$/m, 'Verdict: GO') }, /verdict differs/);
  });

  test('a pasted payload', () => {
    const pasted = all.fixtures[0].payloadRaw;
    expectProblem({ ...all, format: `${all.format}\n\n${pasted}\n` }, /full payload/);
  });

  test('more than 80 characters of a long payload', () => {
    const long = all.fixtures.find((f) => f.payloadRaw.length > 120);
    assert.ok(long, 'the corpus needs a payload longer than 120 characters for this case');
    expectProblem({ ...all, goNoGo: `${all.goNoGo}\n\n${long.payloadRaw.slice(10, 100)}\n` }, /more than 80 characters/);
  });

  test('a non-qualifying sale left out of the Failures section', () => {
    const failing = all.index.receipts.find((r) => r.receiptType === 'sale' && !(r.decoded && r.structured && r.hasTotal && r.hasUniqueId));
    assert.ok(failing, 'the corpus needs a non-qualifying sale for this case');
    const failures = section(all.goNoGo, 'Failures');
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(failures, failures.split(failing.id).join('(id removed)')) }, /missing from the Failures/);
  });

  test('a failure reason missing from the record', () => {
    const mutated = {
      ...all,
      index: { ...all.index, receipts: [...all.index.receipts, { id: 'rcpt-999', vendor: all.index.receipts[0].vendor, receiptType: 'copy', decoded: false, file: null, failureReason: 'qr-absent', structured: null, hasTotal: null, hasUniqueId: null }] },
    };
    expectProblem(mutated, /failure reason missing/);
  });

  test('a missing Decision section', () => {
    expectProblem({ ...all, goNoGo: all.goNoGo.replace(/^## Decision$/m, '## Something') }, /no "## Decision"/);
  });
});
