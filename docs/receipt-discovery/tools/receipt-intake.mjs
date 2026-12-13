#!/usr/bin/env node
// Receipt intake: turns a JSON Lines intake file (kept OUTSIDE the repository) into the index.json manifest and
// rcpt-NNN.json fixtures defined by docs/receipt-discovery/FIXTURE-SCHEMA.md (plan 01-14, D-08 to D-11).
//
// Privacy rules enforced here (D-09, T-01-56 to T-01-59): the tool refuses an intake path inside the repository,
// drops the intake-only fields (shop, notes), rejects image-like payloads and possible card numbers, rejects the
// same payload on two lines, and never prints a payload. Error messages name the line and the field only.
// Plain Node, built-in modules only.

import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, readdirSync, realpathSync, unlinkSync, writeFileSync } from 'node:fs';
import { basename, isAbsolute, join, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

export const RECEIPT_TYPES = ['sale', 'copy', 'proforma', 'training', 'refund'];
export const FAILURE_REASONS = ['qr-absent', 'undecodable', 'url-only', 'opaque-token', 'other'];
export const PAPER_KINDS = ['thermal', 'plain', 'electronic'];
export const JURISDICTIONS = ['FBiH', 'RS', 'BD', 'other'];
export const MAX_PAYLOAD = 4096;

const INTAKE_FIELDS = [
  'vendor', 'deviceModel', 'softwareVersion', 'receiptType', 'paper', 'capturedAt', 'decoded', 'payloadRaw',
  'redactions', 'decoder', 'decodedOnFirstTry', 'failureReason', 'structured', 'hasTotal', 'hasUniqueId',
  'total', 'issuerId', 'shop', 'notes',
];
const FLAGS = ['structured', 'hasTotal', 'hasUniqueId'];
const IMAGE_PREFIXES = ['iVBORw0KGgo', '/9j/', 'R0lGOD', 'UklGR', '\u0089PNG', 'ÿØÿ'];

/** Splits the text into lines and parses each non-blank one. A syntax error reports the line number only. */
export function parseIntake(text) {
  const entries = [];
  const errors = [];
  const lines = text.replace(/^﻿/, '').split(/\r?\n/);
  lines.forEach((raw, i) => {
    if (raw.trim() === '') return;
    const line = i + 1;
    let data;
    try {
      data = JSON.parse(raw);
    } catch {
      errors.push(`line ${line}: not valid JSON`);
      return;
    }
    if (data === null || typeof data !== 'object' || Array.isArray(data)) {
      errors.push(`line ${line}: must be a JSON object`);
      return;
    }
    entries.push({ line, data });
  });
  return { entries, errors };
}

function safeName(name) {
  return /^[A-Za-z0-9_]{1,40}$/.test(name) ? name : '(unprintable field name)';
}

function isCalendarDate(value) {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const d = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === value;
}

function luhnValid(digits) {
  let sum = 0;
  let double = false;
  for (let i = digits.length - 1; i >= 0; i--) {
    let n = digits.charCodeAt(i) - 48;
    if (double) {
      n *= 2;
      if (n > 9) n -= 9;
    }
    sum += n;
    double = !double;
  }
  return sum % 10 === 0;
}

function hasCardNumberLikeRun(payload) {
  for (const run of payload.match(/\d{16,}/g) ?? []) {
    for (let i = 0; i + 16 <= run.length; i++) {
      if (luhnValid(run.slice(i, i + 16))) return true;
    }
  }
  return false;
}

const isNonBlankString = (v) => typeof v === 'string' && v.trim() !== '';
const isBoolOrNull = (v) => v === null || v === undefined || typeof v === 'boolean';
const isStringOrNull = (v) => v === null || v === undefined || typeof v === 'string';

/** Returns an array of error strings; each names the line and the field and never contains payload text. */
export function validateIntake(entries, { allowUnjudged = false } = {}) {
  const errors = [];
  const firstLineOfPayload = new Map();
  for (const { line, data } of entries) {
    const err = (field, message) => errors.push(`line ${line}, field ${field}: ${message}`);
    for (const name of Object.keys(data)) {
      if (!INTAKE_FIELDS.includes(name)) err(safeName(name), 'unknown field');
    }
    if (!isNonBlankString(data.vendor)) err('vendor', 'is required and must be a non-blank string');
    if (!isNonBlankString(data.deviceModel)) err('deviceModel', 'is required and must be a non-blank string');
    if (!isStringOrNull(data.softwareVersion)) err('softwareVersion', 'must be a string or null');
    if (!RECEIPT_TYPES.includes(data.receiptType)) err('receiptType', `must be one of ${RECEIPT_TYPES.join(', ')}`);
    if (!PAPER_KINDS.includes(data.paper)) err('paper', `must be one of ${PAPER_KINDS.join(', ')}`);
    if (!isCalendarDate(data.capturedAt)) err('capturedAt', 'must be a calendar date, YYYY-MM-DD');
    if (typeof data.decoded !== 'boolean') {
      err('decoded', 'is required and must be a boolean');
      continue;
    }
    if (!isStringOrNull(data.total)) err('total', 'must be a string or null (a total is never a number)');
    if (!isStringOrNull(data.issuerId)) err('issuerId', 'must be a string or null');
    for (const flag of FLAGS) {
      if (!isBoolOrNull(data[flag])) err(flag, 'must be a boolean or null');
    }
    if (data.decoded) {
      validateDecoded(data, err, allowUnjudged);
      if (typeof data.payloadRaw === 'string') {
        const earlier = firstLineOfPayload.get(data.payloadRaw);
        if (earlier !== undefined) {
          err('payloadRaw', `identical to the payload on line ${earlier} (the same receipt scanned twice)`);
        } else {
          firstLineOfPayload.set(data.payloadRaw, line);
        }
      }
    } else {
      validateUndecoded(data, err);
    }
  }
  return errors;
}

function validateDecoded(data, err, allowUnjudged) {
  const p = data.payloadRaw;
  if (typeof p !== 'string' || p === '') {
    err('payloadRaw', 'is required for a decoded receipt and must be a non-empty string');
  } else {
    if (p.length > MAX_PAYLOAD) err('payloadRaw', `is longer than ${MAX_PAYLOAD} characters`);
    if (p.includes('\u0000')) err('payloadRaw', 'contains a NUL character');
    if (IMAGE_PREFIXES.some((prefix) => p.startsWith(prefix)) || p.toLowerCase().includes('data:image')) {
      err('payloadRaw', 'looks like image data; images are never accepted (D-09)');
    }
    if (hasCardNumberLikeRun(p)) {
      err('payloadRaw', 'holds a 16-digit run that passes the Luhn check (possible card number); redact it with X and list it in redactions');
    }
  }
  if (!Array.isArray(data.redactions) || !data.redactions.every((r) => typeof r === 'string')) {
    err('redactions', 'is required for a decoded receipt and must be an array of strings');
  }
  if (!isNonBlankString(data.decoder)) err('decoder', 'is required for a decoded receipt');
  if (typeof data.decodedOnFirstTry !== 'boolean') err('decodedOnFirstTry', 'is required for a decoded receipt and must be a boolean');
  if (data.failureReason !== null && data.failureReason !== undefined) {
    err('failureReason', 'must be null for a decoded receipt');
  }
  if (!allowUnjudged) {
    for (const flag of FLAGS) {
      if (typeof data[flag] !== 'boolean') err(flag, 'must be true or false for a decoded receipt (use --allow-unjudged before judging)');
    }
  }
}

function validateUndecoded(data, err) {
  if (!FAILURE_REASONS.includes(data.failureReason)) {
    err('failureReason', `is required for an undecoded receipt and must be one of ${FAILURE_REASONS.join(', ')}`);
  }
  if (data.payloadRaw !== undefined && data.payloadRaw !== null) {
    err('payloadRaw', 'must not be supplied for an undecoded receipt (the payload of a failure is not kept)');
  }
  for (const flag of FLAGS) {
    if (data[flag] !== null && data[flag] !== undefined) err(flag, 'must be null for an undecoded receipt');
  }
  if (data.total !== null && data.total !== undefined) err('total', 'must be null for an undecoded receipt');
  if (data.issuerId !== null && data.issuerId !== undefined) err('issuerId', 'must be null for an undecoded receipt');
}

/** True when some decoded line still has a null judgement field (such a corpus would fail the validator). */
export function hasUnjudged(entries) {
  return entries.some(({ data }) => data.decoded === true && FLAGS.some((f) => typeof data[f] !== 'boolean'));
}

const pad3 = (n) => String(n).padStart(3, '0');

/** Builds the manifest object and the fixture objects with a fixed key order (byte-identical reruns). */
export function buildCorpus(entries, { company, jurisdiction }) {
  const receipts = [];
  const fixtures = [];
  entries.forEach(({ data }, i) => {
    const id = `rcpt-${pad3(i + 1)}`;
    if (data.decoded) {
      const file = `${id}.json`;
      receipts.push({
        id, vendor: data.vendor, receiptType: data.receiptType, decoded: true, file, failureReason: null,
        structured: data.structured, hasTotal: data.hasTotal, hasUniqueId: data.hasUniqueId,
      });
      fixtures.push({
        name: file,
        content: {
          id,
          payloadRaw: data.payloadRaw,
          redactions: data.redactions,
          capturedAt: data.capturedAt,
          vendor: data.vendor,
          deviceModel: data.deviceModel,
          softwareVersion: data.softwareVersion ?? null,
          receiptType: data.receiptType,
          paper: data.paper,
          scanner: { decoder: data.decoder, decodedOnFirstTry: data.decodedOnFirstTry },
          expect: {
            structured: data.structured, hasTotal: data.hasTotal, hasUniqueId: data.hasUniqueId,
            total: data.total ?? null, issuerId: data.issuerId ?? null,
          },
        },
      });
    } else {
      receipts.push({
        id, vendor: data.vendor, receiptType: data.receiptType, decoded: false, file: null,
        failureReason: data.failureReason, structured: null, hasTotal: null, hasUniqueId: null,
      });
    }
  });
  return { index: { schemaVersion: 1, pilot: { company, jurisdiction }, receipts }, fixtures };
}

const json = (value) => `${JSON.stringify(value, null, 2)}\n`;

/** Resolves symlinks where the path exists so that a link into the repository cannot hide the intake. */
function canonical(path) {
  const abs = resolve(path);
  try {
    return realpathSync.native(abs);
  } catch {
    return abs;
  }
}

export function isInsideRepo(path, repoRoot) {
  let target = canonical(path);
  let root = canonical(repoRoot);
  if (process.platform === 'win32') {
    target = target.toLowerCase();
    root = root.toLowerCase();
  }
  const rel = relative(root, target);
  return rel === '' || (rel !== '..' && !rel.startsWith(`..${sep}`) && !isAbsolute(rel));
}

/** Counts only; never a payload. */
export function summarize(entries) {
  const count = { total: entries.length, sale: 0, decoded: 0, undecodedByReason: {}, perVendor: {} };
  for (const { data } of entries) {
    if (data.receiptType === 'sale') count.sale++;
    if (data.decoded === true) count.decoded++;
    else if (typeof data.failureReason === 'string') {
      count.undecodedByReason[data.failureReason] = (count.undecodedByReason[data.failureReason] ?? 0) + 1;
    }
    const v = typeof data.vendor === 'string' ? data.vendor : '(none)';
    count.perVendor[v] = (count.perVendor[v] ?? 0) + 1;
  }
  return count;
}

function parseArgs(argv) {
  const opts = { check: false, allowUnjudged: false, replace: false };
  const valued = { '--intake': 'intake', '--out': 'out', '--company': 'company', '--jurisdiction': 'jurisdiction', '--repo-root': 'repoRoot' };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--check') opts.check = true;
    else if (a === '--allow-unjudged') opts.allowUnjudged = true;
    else if (a === '--replace') opts.replace = true;
    else if (valued[a]) {
      if (i + 1 >= argv.length) throw new Error(`${a} needs a value`);
      opts[valued[a]] = argv[++i];
    } else throw new Error(`unknown option ${safeName(a.replace(/^--/, ''))}`);
  }
  return opts;
}

function repoRootFromGit() {
  const out = execFileSync('git', ['rev-parse', '--show-toplevel'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] });
  return out.trim();
}

export function main(argv, io = { out: (s) => process.stdout.write(`${s}\n`), err: (s) => process.stderr.write(`${s}\n`) }) {
  let opts;
  try {
    opts = parseArgs(argv);
  } catch (e) {
    io.err(`receipt-intake: ${e.message}`);
    return 2;
  }
  if (!opts.intake) {
    io.err('receipt-intake: --intake <path> is required');
    return 2;
  }
  let repoRoot;
  try {
    repoRoot = opts.repoRoot ?? repoRootFromGit();
  } catch {
    io.err('receipt-intake: cannot determine the repository root (git rev-parse failed); pass --repo-root');
    return 2;
  }
  // D-09: refuse before the file is even read.
  if (isInsideRepo(opts.intake, repoRoot)) {
    io.err('receipt-intake: the intake file is inside the repository; keep it outside so it can never be committed (D-09)');
    return 1;
  }
  let text;
  try {
    text = readFileSync(opts.intake, 'utf8');
  } catch {
    io.err('receipt-intake: the intake file cannot be read');
    return 1;
  }
  const parsed = parseIntake(text);
  const errors = [...parsed.errors, ...validateIntake(parsed.entries, { allowUnjudged: opts.allowUnjudged })];
  if (parsed.entries.length === 0 && errors.length === 0) errors.push('the intake file holds no receipt lines');
  if (errors.length > 0) {
    for (const e of errors) io.err(`rejected: ${e}`);
    io.err(`receipt-intake: ${errors.length} problem(s); nothing written`);
    return 1;
  }
  const count = summarize(parsed.entries);
  const lines = [
    `receipts: ${count.total}`, `sale: ${count.sale}`, `decoded: ${count.decoded}`,
    `undecoded: ${count.total - count.decoded}`,
    ...Object.entries(count.undecodedByReason).sort().map(([k, v]) => `  undecoded ${k}: ${v}`),
    ...Object.entries(count.perVendor).sort().map(([k, v]) => `  vendor ${k}: ${v}`),
  ];
  if (opts.check) {
    io.out(['check passed, nothing written', ...lines].join('\n'));
    return 0;
  }
  if (!opts.company || !JURISDICTIONS.includes(opts.jurisdiction)) {
    io.err(`receipt-intake: writing needs --company <alias> and --jurisdiction <${JURISDICTIONS.join('|')}>`);
    return 2;
  }
  if (hasUnjudged(parsed.entries)) {
    io.err('receipt-intake: a decoded line still has null structured/hasTotal/hasUniqueId; judge the payloads before writing a corpus');
    return 1;
  }
  const outDir = resolve(opts.out ?? join(repoRoot, 'backend', 'src', 'test', 'resources', 'receipt-fixtures'));
  const existing = existsSync(outDir) ? readdirSync(outDir).filter((n) => /^rcpt-\d{3}\.json$/.test(n) || n === 'index.json') : [];
  if (existing.length > 0 && !opts.replace) {
    io.err('receipt-intake: the output directory already holds a corpus; pass --replace to overwrite it');
    return 1;
  }
  const corpus = buildCorpus(parsed.entries, { company: opts.company, jurisdiction: opts.jurisdiction });
  mkdirSync(outDir, { recursive: true });
  for (const name of existing) unlinkSync(join(outDir, name));
  writeFileSync(join(outDir, 'index.json'), json(corpus.index));
  for (const f of corpus.fixtures) writeFileSync(join(outDir, f.name), json(f.content));
  io.out([`written to ${basename(outDir)}: index.json and ${corpus.fixtures.length} fixture file(s)`, ...lines,
    `ids: ${corpus.index.receipts.map((r) => r.id).join(', ')}`].join('\n'));
  return 0;
}

if (process.argv[1] && resolve(process.argv[1]) === resolve(fileURLToPath(import.meta.url))) {
  process.exitCode = main(process.argv.slice(2));
}
