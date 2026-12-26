// End-to-end test for receipt-intake.mjs (plan 01-14), split out of receipt-intake.test.mjs. Every payload here is FICTIONAL.
// It runs Maven (./mvnw, the ReceiptCorpusGateTest) twice, so it needs JDK 21 and the Maven distribution. CI (tooling.yml) does
// NOT run this file, exactly like results-docs.test.mjs: the tooling job installs only Node. Run it locally:
//   node --test docs/receipt-discovery/tools/receipt-intake.e2e.test.mjs
// Do not run it at the same time as results-docs.test.mjs or another Maven build in backend/ (shared backend/target).
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, unlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { after, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { main } from './receipt-intake.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));
const REPO = resolve(HERE, '..', '..', '..');
const scratch = [];

function tmp(name) {
  const dir = mkdtempSync(join(tmpdir(), `rcpt-intake-${name}-`));
  scratch.push(dir);
  return dir;
}
after(() => scratch.forEach((d) => rmSync(d, { recursive: true, force: true })));

const decoded = (n, extra = {}) => ({
  vendor: 'FictionalVendorA', deviceModel: 'FV-1', softwareVersion: null, receiptType: 'sale', paper: 'thermal',
  capturedAt: '2026-12-10', decoded: true, payloadRaw: `FICTIONAL;no=${String(n).padStart(6, '0')};total=12.50`,
  redactions: [], decoder: 'FictionalDecoder 1.0', decodedOnFirstTry: true, failureReason: null,
  structured: true, hasTotal: true, hasUniqueId: true, total: '12.50', issuerId: null, shop: 'private shop', notes: 'private note',
  ...extra,
});
const undecoded = (reason = 'undecodable', extra = {}) => ({
  vendor: 'FictionalVendorB', deviceModel: 'FV-2', receiptType: 'sale', paper: 'plain', capturedAt: '2026-12-10',
  decoded: false, failureReason: reason, ...extra,
});
const jsonl = (rows) => rows.map((r) => JSON.stringify(r)).join('\n') + '\n';

function run(args) {
  const out = [];
  const err = [];
  const code = main(args, { out: (s) => out.push(s), err: (s) => err.push(s) });
  return { code, out: out.join('\n'), err: err.join('\n') };
}
function writeIntake(rows) {
  const dir = tmp('intake');
  const file = join(dir, 'intake.jsonl');
  writeFileSync(file, jsonl(rows));
  return file;
}

describe('end to end: synthetic intake, ingest, validator and gate (Maven)', () => {
  test('30 synthetic lines score GO; a deleted fixture fails the validator naming the file', { timeout: 900_000 }, () => {
    const rows = [];
    for (let i = 1; i <= 25; i++) rows.push(decoded(i, { vendor: i % 2 ? 'FictionalVendorA' : 'FictionalVendorC' }));
    rows.push(undecoded('undecodable'), undecoded('url-only'), undecoded('opaque-token'));
    rows.push(decoded(26, { receiptType: 'copy' }), decoded(27, { receiptType: 'copy' }));
    assert.equal(rows.length, 30);
    const intake = writeIntake(rows);
    const corpus = join(tmp('e2e'), 'corpus');
    const r = run(['--intake', intake, '--out', corpus, '--company', 'Synthetic Co', '--jurisdiction', 'other', '--repo-root', REPO]);
    assert.equal(r.code, 0, r.err);

    const slash = (p) => p.replace(/\\/g, '/');
    // the synthetic report goes to a temp path: the default backend/target report belongs to the committed corpus
    const reportFile = join(tmp('e2e-report'), 'receipt-corpus-report.md');
    const mvn = () => spawnSync('bash', ['-c',
      `cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true -Dreceipt.corpus.dir="${slash(corpus)}" -Dreceipt.corpus.report="${slash(reportFile)}" -Djacoco.skip=true`],
    { cwd: REPO, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });

    const first = mvn();
    assert.equal(first.status, 0, first.stdout.slice(-3000) + first.stderr.slice(-1000));
    const report = readFileSync(reportFile, 'utf8');
    assert.match(report, /Verdict: \*\*GO\*\*/);

    unlinkSync(join(corpus, 'rcpt-005.json'));
    const second = mvn();
    assert.notEqual(second.status, 0, 'a corpus with a missing fixture must fail the gate');
    assert.match(second.stdout, /rcpt-005\.json/);
  });
});
