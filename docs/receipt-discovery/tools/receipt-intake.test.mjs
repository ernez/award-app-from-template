// Tests for receipt-intake.mjs (plan 01-14). Every payload here is FICTIONAL; no real receipt data appears.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, unlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { after, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { buildCorpus, isInsideRepo, main, parseIntake, validateIntake } from './receipt-intake.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));
const REPO = resolve(HERE, '..', '..', '..');
const TOOL = join(HERE, 'receipt-intake.mjs');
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
function errorsOf(rows, opts) {
  const parsed = parseIntake(jsonl(rows));
  return [...parsed.errors, ...validateIntake(parsed.entries, opts)];
}
function writeIntake(rows) {
  const dir = tmp('intake');
  const file = join(dir, 'intake.jsonl');
  writeFileSync(file, jsonl(rows));
  return file;
}
function snapshot(dir) {
  return Object.fromEntries(readdirSync(dir).sort().map((n) => [n, readFileSync(join(dir, n), 'utf8')]));
}

describe('positive', () => {
  const rows = [decoded(1), decoded(2, { receiptType: 'copy' }), undecoded('url-only')];

  test('a valid intake yields the exact manifest and fixtures', () => {
    const intake = writeIntake(rows);
    const out = join(tmp('out'), 'corpus');
    const r = run(['--intake', intake, '--out', out, '--company', 'Example Co', '--jurisdiction', 'other', '--repo-root', tmp('root')]);
    assert.equal(r.code, 0, r.err);
    const index = JSON.parse(readFileSync(join(out, 'index.json'), 'utf8'));
    assert.deepEqual(index, {
      schemaVersion: 1,
      pilot: { company: 'Example Co', jurisdiction: 'other' },
      receipts: [
        { id: 'rcpt-001', vendor: 'FictionalVendorA', receiptType: 'sale', decoded: true, file: 'rcpt-001.json', failureReason: null, structured: true, hasTotal: true, hasUniqueId: true },
        { id: 'rcpt-002', vendor: 'FictionalVendorA', receiptType: 'copy', decoded: true, file: 'rcpt-002.json', failureReason: null, structured: true, hasTotal: true, hasUniqueId: true },
        { id: 'rcpt-003', vendor: 'FictionalVendorB', receiptType: 'sale', decoded: false, file: null, failureReason: 'url-only', structured: null, hasTotal: null, hasUniqueId: null },
      ],
    });
    assert.deepEqual(JSON.parse(readFileSync(join(out, 'rcpt-001.json'), 'utf8')), {
      id: 'rcpt-001', payloadRaw: 'FICTIONAL;no=000001;total=12.50', redactions: [], capturedAt: '2026-12-10',
      vendor: 'FictionalVendorA', deviceModel: 'FV-1', softwareVersion: null, receiptType: 'sale', paper: 'thermal',
      scanner: { decoder: 'FictionalDecoder 1.0', decodedOnFirstTry: true },
      expect: { structured: true, hasTotal: true, hasUniqueId: true, total: '12.50', issuerId: null },
    });
    assert.deepEqual(readdirSync(out).sort(), ['index.json', 'rcpt-001.json', 'rcpt-002.json']);
    assert.ok(readFileSync(join(out, 'index.json'), 'utf8').endsWith('}\n'), 'trailing newline');
  });

  test('a second run produces identical bytes', () => {
    const intake = writeIntake(rows);
    const base = ['--intake', intake, '--company', 'Example Co', '--jurisdiction', 'other', '--repo-root', tmp('root')];
    const a = join(tmp('a'), 'corpus');
    const b = join(tmp('b'), 'corpus');
    assert.equal(run([...base, '--out', a]).code, 0);
    assert.equal(run([...base, '--out', b]).code, 0);
    assert.deepEqual(snapshot(a), snapshot(b));
    assert.equal(run([...base, '--out', a, '--replace']).code, 0);
    assert.deepEqual(snapshot(a), snapshot(b));
  });

  test('--check writes nothing and prints counts only', () => {
    const intake = writeIntake(rows);
    const out = join(tmp('chk'), 'corpus');
    const r = run(['--check', '--intake', intake, '--out', out, '--repo-root', tmp('root')]);
    assert.equal(r.code, 0, r.err);
    assert.equal(existsSync(out), false);
    assert.match(r.out, /receipts: 3/);
    assert.match(r.out, /sale: 2/);
    assert.match(r.out, /undecoded url-only: 1/);
    assert.doesNotMatch(r.out, /FICTIONAL;no=/);
  });

  test('intake-only fields never appear in the output', () => {
    const { index, fixtures } = buildCorpus(parseIntake(jsonl(rows)).entries, { company: 'c', jurisdiction: 'other' });
    const text = JSON.stringify(index) + fixtures.map((f) => JSON.stringify(f.content)).join('');
    assert.doesNotMatch(text, /private shop|private note|"shop"|"notes"/);
  });

  test('--allow-unjudged accepts null judgement fields in check mode but writing is refused', () => {
    const unjudged = decoded(1, { structured: null, hasTotal: null, hasUniqueId: null, total: null });
    const intake = writeIntake([unjudged]);
    assert.notEqual(errorsOf([unjudged]).length, 0, 'strict mode rejects it');
    assert.deepEqual(errorsOf([unjudged], { allowUnjudged: true }), []);
    const root = tmp('root');
    assert.equal(run(['--check', '--allow-unjudged', '--intake', intake, '--repo-root', root]).code, 0);
    const w = run(['--allow-unjudged', '--intake', intake, '--out', join(tmp('o'), 'c'), '--company', 'c', '--jurisdiction', 'other', '--repo-root', root]);
    assert.equal(w.code, 1);
    assert.match(w.err, /judge the payloads/);
  });
});

describe('negative: one test per rule, with the line and field named', () => {
  const only = (rows, opts) => {
    const errors = errorsOf(rows, opts);
    assert.ok(errors.length > 0, 'expected a rejection');
    return errors.join('\n');
  };

  test('unknown receipt type', () => assert.match(only([decoded(1, { receiptType: 'invoice' })]), /line 1, field receiptType/));
  test('unknown paper kind', () => assert.match(only([decoded(1, { paper: 'glossy' })]), /line 1, field paper/));
  test('capturedAt that is not a calendar date', () => assert.match(only([decoded(1, { capturedAt: '2026-02-30' })]), /field capturedAt/));
  test('missing vendor or device model', () => {
    const { vendor, ...noVendor } = decoded(1);
    const { deviceModel, ...noModel } = decoded(2);
    const text = only([noVendor, noModel]);
    assert.match(text, /line 1, field vendor/);
    assert.match(text, /line 2, field deviceModel/);
  });
  test('decoded receipt without a payload', () => {
    const { payloadRaw, ...rest } = decoded(1);
    assert.match(only([rest]), /line 1, field payloadRaw: is required/);
  });
  test('decoded receipt without decoder information', () => {
    const { decoder, decodedOnFirstTry, ...rest } = decoded(1);
    const text = only([rest]);
    assert.match(text, /field decoder/);
    assert.match(text, /field decodedOnFirstTry/);
  });
  test('undecoded receipt without a failure reason, or with an invalid one', () => {
    assert.match(only([undecoded(null)]), /field failureReason/);
    assert.match(only([undecoded('blurry')]), /field failureReason/);
  });
  test('undecoded receipt that supplies a payload', () => assert.match(only([undecoded('other', { payloadRaw: 'FICTIONAL' })]), /field payloadRaw: must not be supplied/));
  test('payload that looks like image data', () => {
    assert.match(only([decoded(1, { payloadRaw: 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB' })]), /looks like image data/);
    assert.match(only([decoded(1, { payloadRaw: 'x data:image/png;base64,AAAA' })]), /looks like image data/);
    assert.match(only([decoded(1, { payloadRaw: '/9j/4AAQSkZJRg' })]), /looks like image data/);
  });
  test('payload longer than 4096 characters', () => assert.match(only([decoded(1, { payloadRaw: 'A'.repeat(4097) })]), /longer than 4096/));
  test('payload containing a NUL character', () => assert.match(only([decoded(1, { payloadRaw: 'AB\u0000CD' })]), /NUL/));
  test('payload holding a Luhn-valid 16-digit run, but not a non-Luhn one', () => {
    assert.match(only([decoded(1, { payloadRaw: 'FICTIONAL;ref=4111111111111111;total=1.00' })]), /Luhn/);
    assert.deepEqual(errorsOf([decoded(1, { payloadRaw: 'FICTIONAL;ref=4111111111111112;total=1.00' })]), []);
  });
  test('identical payload on two lines', () => {
    const text = only([decoded(1), decoded(1)]);
    assert.match(text, /line 2, field payloadRaw: identical to the payload on line 1/);
  });
  test('unknown field, and an attempt to supply an id (collisions cannot occur: ids are assigned)', () => {
    assert.match(only([decoded(1, { buyerName: 'x' })]), /field buyerName: unknown field/);
    assert.match(only([decoded(1, { id: 'rcpt-001' })]), /field id: unknown field/);
  });
  test('malformed JSON reports the line number only', () => {
    const parsed = parseIntake('{"a":1}\n{sentinel-looking-text\n');
    assert.deepEqual(parsed.errors, ['line 2: not valid JSON']);
  });
  test('judgement flags must be boolean when decoded, and null when undecoded', () => {
    assert.match(only([decoded(1, { hasTotal: 'yes' })]), /field hasTotal/);
    assert.match(only([undecoded('other', { structured: true })]), /field structured: must be null/);
  });
  test('total must be a string, never a number', () => assert.match(only([decoded(1, { total: 12.5 })]), /field total/));

  test('intake inside the repository is refused before the file is parsed', () => {
    const root = tmp('fakerepo');
    const inside = join(root, 'docs');
    mkdirSync(inside);
    const file = join(inside, 'intake.jsonl');
    writeFileSync(file, 'this is not even json\n');
    assert.equal(isInsideRepo(file, root), true);
    assert.equal(isInsideRepo(join(tmp('elsewhere'), 'x.jsonl'), root), false);
    const r = run(['--check', '--intake', file, '--repo-root', root]);
    assert.equal(r.code, 1);
    assert.match(r.err, /inside the repository/);
    assert.doesNotMatch(r.err, /not valid JSON/, 'refused before parsing');
  });

  test('the real repository root also refuses a repository file (CLI exit code)', () => {
    const r = spawnSync(process.execPath, [TOOL, '--check', '--intake', join(HERE, '..', 'INTAKE-FORMAT.md')], { cwd: REPO, encoding: 'utf8' });
    assert.notEqual(r.status, 0);
    assert.match(r.stderr, /inside the repository/);
  });

  test('existing corpus without --replace is refused and left untouched', () => {
    const intake = writeIntake([decoded(1)]);
    const out = join(tmp('exist'), 'corpus');
    const base = ['--intake', intake, '--out', out, '--company', 'c', '--jurisdiction', 'other', '--repo-root', tmp('root')];
    assert.equal(run(base).code, 0);
    const before = snapshot(out);
    const second = run(base);
    assert.equal(second.code, 1);
    assert.match(second.err, /--replace/);
    assert.deepEqual(snapshot(out), before);
  });

  test('error messages and output never contain the payload text', () => {
    const sentinel = 'FICTIONAL-SENTINEL-PAYLOAD-7741';
    const rows = [decoded(1, { payloadRaw: `${sentinel};ref=4111111111111111`, receiptType: 'bogus' }), decoded(2, { payloadRaw: sentinel })];
    const intake = writeIntake(rows);
    const r = run(['--check', '--intake', intake, '--repo-root', tmp('root')]);
    assert.equal(r.code, 1);
    assert.doesNotMatch(r.err + r.out, new RegExp(sentinel));
    const ok = run(['--check', '--intake', writeIntake([decoded(3, { payloadRaw: sentinel })]), '--repo-root', tmp('root')]);
    assert.equal(ok.code, 0);
    assert.doesNotMatch(ok.out + ok.err, new RegExp(sentinel));
  });

  test('the tool source never logs a payload variable', () => {
    const source = readFileSync(TOOL, 'utf8');
    assert.doesNotMatch(source, /console\.log/);
    assert.doesNotMatch(source, /(io\.(out|err)|process\.std(out|err)\.write)\([^)]*(payloadRaw|\.data\b)/);
  });
});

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
