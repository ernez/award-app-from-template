#!/usr/bin/env node
// Static policy check for GitHub Actions workflows (plan 01-12, threats T-01-47, T-01-48, T-01-SC).
//
// Usage: node .github/scripts/workflow-policy.mjs [workflows-dir]   (default: .github/workflows)
// Exit 0 when every *.yml / *.yaml file complies, exit 1 listing "file:line  rule  message" otherwise.
//
// Rules (each has a mutation test in workflow-policy.test.mjs):
//   unpinned-action     a non-local `uses:` must be owner/repo@<40 hex commit SHA>; docker:// needs @sha256:<64 hex>
//   missing-version-comment  a pinned `uses:` line must carry a trailing "# vX.Y.Z" comment naming the version
//   permissions-missing there must be a column-0 `permissions:` block that contains `contents: read`
//   permissions-write   no `write` permission anywhere (top level or job level), no write-all
//   pull-request-target the pull_request_target trigger is forbidden
//   secrets-expression  no expression may read a secret (the opening of an expression followed by secrets.)
//   checkout-credentials  every actions/checkout step needs `persist-credentials: false`
//   paths-filter        `push` and `pull_request` triggers must have a `paths:` filter
//   publish-command     no docker push, docker login or kubectl command (D-14: build only, nothing is published)
//
// Node built-ins only: the workflow files are read line by line, which is enough for the restricted shape these
// workflows use (block style, two-space indent). actionlint (run separately) validates the real YAML grammar.

import { readdirSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SHA_REF = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+(\/[A-Za-z0-9_./-]+)?@[0-9a-f]{40}$/;
const DOCKER_DIGEST_REF = /^docker:\/\/\S+@sha256:[0-9a-f]{64}$/;

/** Removes a trailing YAML comment (a # at the start or preceded by whitespace, outside quotes). */
function stripComment(line) {
  let quote = null;
  for (let i = 0; i < line.length; i += 1) {
    const ch = line[i];
    if (quote) {
      if (ch === quote) quote = null;
    } else if (ch === '"' || ch === "'") {
      quote = ch;
    } else if (ch === '#' && (i === 0 || /\s/.test(line[i - 1]))) {
      return line.slice(0, i);
    }
  }
  return line;
}

function indentOf(line) {
  return line.length - line.trimStart().length;
}

/**
 * @param {string} text workflow file content
 * @param {string} file name used in the findings
 * @returns {{file: string, line: number, rule: string, message: string}[]}
 */
export function checkWorkflowText(text, file) {
  const findings = [];
  const add = (line, rule, message) => findings.push({ file, line, rule, message });
  const rawLines = text.split(/\r?\n/);
  const lines = rawLines.map(stripComment);

  // ---- permissions -------------------------------------------------------------------------------------------
  const permIndex = lines.findIndex((l) => /^permissions:/.test(l));
  if (permIndex < 0) {
    add(1, 'permissions-missing', 'no top-level `permissions:` block (declare `permissions:` with `contents: read`)');
  } else {
    const inline = lines[permIndex].replace(/^permissions:/, '').trim();
    let hasContentsRead = inline === '' ? false : /contents\s*:\s*read/.test(inline);
    if (inline === 'write-all' || inline === 'read-all') {
      add(permIndex + 1, 'permissions-missing', `top-level permissions must list \`contents: read\`, not ${inline}`);
    }
    for (let i = permIndex + 1; i < lines.length; i += 1) {
      if (lines[i].trim() === '') continue;
      if (indentOf(lines[i]) === 0) break;
      if (/^\s+contents\s*:\s*read\s*$/.test(lines[i])) hasContentsRead = true;
    }
    if (!hasContentsRead) {
      add(permIndex + 1, 'permissions-missing', 'the top-level `permissions:` block must contain `contents: read`');
    }
  }
  lines.forEach((l, i) => {
    if (/(^|\s)[A-Za-z-]+\s*:\s*write(\s|$)/.test(l) || /:\s*write-all\s*$/.test(l)) {
      add(i + 1, 'permissions-write', `write permission is not allowed: ${l.trim()}`);
    }
  });

  // ---- single-line rules -------------------------------------------------------------------------------------
  lines.forEach((l, i) => {
    const n = i + 1;
    if (/pull_request_target/.test(l)) {
      add(n, 'pull-request-target', 'pull_request_target runs untrusted code with a privileged token');
    }
    if (/\$\{\{[^}]*\bsecrets\s*[.[]/.test(l) || /\$\{\{[^}]*toJSON\(\s*secrets\s*\)/.test(l)) {
      add(n, 'secrets-expression', 'a workflow expression reads a secret (Phase 1 CI uses no secrets)');
    }
    if (/\bdocker\s+(push|login)\b/.test(l) || /\bkubectl\b/.test(l)) {
      add(n, 'publish-command', `no push, login or cluster command allowed: ${l.trim()}`);
    }

    const uses = /^\s*(?:-\s+)?uses:\s*(\S+)/.exec(l);
    if (uses) {
      const ref = uses[1].replace(/^['"]|['"]$/g, '');
      if (ref.startsWith('./')) return; // local action or reusable workflow of this repository
      if (ref.startsWith('docker://')) {
        if (!DOCKER_DIGEST_REF.test(ref)) {
          add(n, 'unpinned-action', `docker reference must be pinned by @sha256:<digest>: ${ref}`);
        }
      } else if (!SHA_REF.test(ref)) {
        add(n, 'unpinned-action', `action must be pinned to a full 40-character commit SHA: ${ref}`);
      }
      if (!/#\s*v?\d+(\.\d+)*\S*/.test(rawLines[i])) {
        add(n, 'missing-version-comment', `pinned reference needs a trailing "# vX.Y.Z" version comment: ${ref}`);
      }
    }
  });

  // ---- checkout hardening: every actions/checkout step needs persist-credentials: false -----------------------
  lines.forEach((l, i) => {
    const m = /^(\s*)-\s+uses:\s*actions\/checkout@/.exec(l);
    if (!m) return;
    const stepIndent = m[1].length;
    let ok = false;
    for (let j = i + 1; j < lines.length; j += 1) {
      if (lines[j].trim() === '') continue;
      const ind = indentOf(lines[j]);
      if (ind <= stepIndent) break; // next step or a shallower key
      if (/^\s*persist-credentials:\s*false\s*$/.test(lines[j])) ok = true;
    }
    if (!ok) add(i + 1, 'checkout-credentials', 'actions/checkout needs `persist-credentials: false`');
  });

  // ---- paths filter on push and pull_request -----------------------------------------------------------------
  const onIndex = lines.findIndex((l) => /^("on"|'on'|on):/.test(l));
  if (onIndex < 0) {
    add(1, 'paths-filter', 'no `on:` trigger block found');
  } else {
    const inline = lines[onIndex].replace(/^("on"|'on'|on):/, '').trim();
    if (inline !== '') {
      if (/\b(push|pull_request)\b/.test(inline)) {
        add(onIndex + 1, 'paths-filter', 'push and pull_request triggers must use the block form with a `paths:` filter');
      }
    } else {
      const children = [];
      let blockIndent = null;
      for (let i = onIndex + 1; i < lines.length; i += 1) {
        if (lines[i].trim() === '') continue;
        const ind = indentOf(lines[i]);
        if (ind === 0) break;
        if (blockIndent === null) blockIndent = ind;
        if (ind === blockIndent) children.push(i);
      }
      children.forEach((start, idx) => {
        const name = /^\s*([A-Za-z_]+):/.exec(lines[start]);
        if (!name || (name[1] !== 'push' && name[1] !== 'pull_request')) return;
        const end = idx + 1 < children.length ? children[idx + 1] : lines.length;
        let hasPaths = false;
        for (let j = start + 1; j < end; j += 1) {
          if (lines[j].trim() === '') continue;
          if (indentOf(lines[j]) === 0) break;
          if (/^\s*paths:/.test(lines[j])) hasPaths = true;
        }
        if (!hasPaths) add(start + 1, 'paths-filter', `the ${name[1]} trigger has no \`paths:\` filter`);
      });
      const names = children.map((c) => /^\s*([A-Za-z_]+):?/.exec(lines[c])?.[1]);
      if (!names.includes('push') && !names.includes('pull_request')) {
        add(onIndex + 1, 'paths-filter', 'workflow has neither a push nor a pull_request trigger');
      }
    }
  }

  return findings.sort((a, b) => a.line - b.line || a.rule.localeCompare(b.rule));
}

/** Checks every *.yml and *.yaml file of a directory. */
export function checkDirectory(dir) {
  const files = readdirSync(dir)
    .filter((f) => /\.ya?ml$/.test(f))
    .sort();
  if (files.length === 0) {
    return [{ file: dir, line: 0, rule: 'no-workflows', message: 'no workflow files found' }];
  }
  return files.flatMap((f) => checkWorkflowText(readFileSync(join(dir, f), 'utf8'), join(dir, f).replaceAll('\\', '/')));
}

function main() {
  const dir = resolve(process.argv[2] ?? '.github/workflows');
  const findings = checkDirectory(dir);
  if (findings.length > 0) {
    for (const f of findings) console.error(`${f.file}:${f.line}  ${f.rule}  ${f.message}`);
    console.error(`workflow policy: ${findings.length} violation(s)`);
    process.exit(1);
  }
  const count = readdirSync(dir).filter((f) => /\.ya?ml$/.test(f)).length;
  console.log(`workflow policy: ${count} workflow file(s) comply`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main();
}
