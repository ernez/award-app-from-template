// Tests for workflow-policy.mjs: one compliant workflow passes, and one mutation per rule fails (plan 01-12).
// Run: node --test ".github/scripts/*.test.mjs"   (the glob form: the directory form fails on Node 22)

import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

import { checkDirectory, checkWorkflowText } from './workflow-policy.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const SCRIPT = join(here, 'workflow-policy.mjs');
const SHA = '3d3c42e5aac5ba805825da76410c181273ba90b1';
const DIGEST = 'a'.repeat(64);

const COMPLIANT = `name: sample
on:
  push:
    branches: [master]
    paths:
      - 'web/**'
  pull_request:
    paths:
      - 'web/**'
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: sample-\${{ github.ref }}
  cancel-in-progress: true

jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@${SHA} # v7.0.1
        with:
          persist-credentials: false
      - uses: ./.github/local-action
      - name: Run the secret scan script
        run: node deploy/scripts/check-no-secrets.mjs
      - name: Build
        run: |
          docker build -f web/Dockerfile .
`;

function rules(text) {
  return checkWorkflowText(text, 'sample.yml').map((f) => f.rule);
}

test('a compliant workflow has no findings', () => {
  assert.deepEqual(checkWorkflowText(COMPLIANT, 'sample.yml'), []);
});

test('a script file name that contains the word secrets is not a secrets expression', () => {
  assert.ok(COMPLIANT.includes('check-no-secrets'));
  assert.ok(!rules(COMPLIANT).includes('secrets-expression'));
});

test('a docker reference pinned by digest and a local action are accepted', () => {
  const text = COMPLIANT.replace(
    '      - uses: ./.github/local-action',
    `      - uses: docker://rhysd/actionlint:1.7.12@sha256:${DIGEST} # 1.7.12`,
  );
  assert.deepEqual(rules(text), []);
});

test('rule unpinned-action: a tag instead of a commit SHA fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace(`@${SHA} # v7.0.1`, '@v7 # v7')), ['unpinned-action']);
});

test('rule unpinned-action: a short SHA fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace(SHA, SHA.slice(0, 7))), ['unpinned-action']);
});

test('rule unpinned-action: a docker reference without a digest fails', () => {
  const text = COMPLIANT.replace(
    '      - uses: ./.github/local-action',
    '      - uses: docker://rhysd/actionlint:1.7.12 # 1.7.12',
  );
  assert.deepEqual(rules(text), ['unpinned-action']);
});

test('rule missing-version-comment: a SHA without a version comment fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace(' # v7.0.1', '')), ['missing-version-comment']);
});

test('rule permissions-missing: no top-level permissions block fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace('permissions:\n  contents: read\n', '')), ['permissions-missing']);
});

test('rule permissions-missing: a block without contents read fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace('contents: read', 'actions: read')), ['permissions-missing']);
});

test('rule permissions-write: a write permission at the top level fails', () => {
  const text = COMPLIANT.replace('  contents: read\n', '  contents: read\n  pull-requests: write\n');
  assert.deepEqual(rules(text), ['permissions-write']);
});

test('rule permissions-write: a job level write permission fails', () => {
  const text = COMPLIANT.replace(
    '    timeout-minutes: 10\n',
    '    timeout-minutes: 10\n    permissions:\n      packages: write\n',
  );
  assert.deepEqual(rules(text), ['permissions-write']);
});

test('rule pull-request-target: the trigger fails', () => {
  const text = COMPLIANT.replace('  workflow_dispatch:\n', '  pull_request_target:\n    paths:\n      - "x"\n  workflow_dispatch:\n');
  assert.deepEqual(rules(text), ['pull-request-target']);
});

test('rule secrets-expression: an expression that reads a secret fails', () => {
  const text = COMPLIANT.replace('node deploy/scripts/check-no-secrets.mjs', 'echo "${{ secrets.TOKEN }}"');
  assert.deepEqual(rules(text), ['secrets-expression']);
});

test('rule secrets-expression: the index form fails too', () => {
  const text = COMPLIANT.replace('node deploy/scripts/check-no-secrets.mjs', "echo ${{ secrets['TOKEN'] }}");
  assert.deepEqual(rules(text), ['secrets-expression']);
});

test('rule checkout-credentials: a checkout without persist-credentials false fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace('persist-credentials: false', 'fetch-depth: 1')), ['checkout-credentials']);
});

test('rule checkout-credentials: persist-credentials true fails', () => {
  assert.deepEqual(rules(COMPLIANT.replace('persist-credentials: false', 'persist-credentials: true')), [
    'checkout-credentials',
  ]);
});

test('rule paths-filter: a push trigger without paths fails', () => {
  const text = COMPLIANT.replace("    branches: [master]\n    paths:\n      - 'web/**'\n  pull_request:", '    branches: [master]\n  pull_request:');
  assert.deepEqual(rules(text), ['paths-filter']);
});

test('rule paths-filter: a pull_request trigger without paths fails', () => {
  const text = COMPLIANT.replace("  pull_request:\n    paths:\n      - 'web/**'\n", '  pull_request:\n');
  assert.deepEqual(rules(text), ['paths-filter']);
});

test('rule paths-filter: paths-ignore is not a paths filter', () => {
  const text = COMPLIANT.replace("  pull_request:\n    paths:\n", '  pull_request:\n    paths-ignore:\n');
  assert.deepEqual(rules(text), ['paths-filter']);
});

test('rule paths-filter: the inline trigger form fails', () => {
  const text = COMPLIANT.replace(/on:\n {2}push:[\s\S]*?workflow_dispatch:\n/, 'on: [push, pull_request]\n');
  assert.ok(rules(text).includes('paths-filter'));
});

test('rule publish-command: docker push fails', () => {
  assert.deepEqual(rules(COMPLIANT + '      - run: docker push example/image:1\n'), ['publish-command']);
});

test('rule publish-command: docker login fails', () => {
  assert.deepEqual(rules(COMPLIANT + '      - run: docker login -u someone\n'), ['publish-command']);
});

test('rule publish-command: kubectl fails', () => {
  assert.deepEqual(rules(COMPLIANT + '      - run: kubectl apply -f x.yaml\n'), ['publish-command']);
});

test('a forbidden word in a comment is not a violation', () => {
  assert.deepEqual(rules(COMPLIANT + '      # never use pull_request_target or docker push here\n'), []);
});

test('the CLI exits 0 for a compliant directory and 1 with file, line and rule for a violation', () => {
  const dir = mkdtempSync(join(tmpdir(), 'wfpolicy-'));
  try {
    writeFileSync(join(dir, 'good.yml'), COMPLIANT);
    const ok = spawnSync(process.execPath, [SCRIPT, dir], { encoding: 'utf8' });
    assert.equal(ok.status, 0, ok.stderr);

    writeFileSync(join(dir, 'bad.yml'), COMPLIANT.replace(`@${SHA} # v7.0.1`, '@v7 # v7'));
    const bad = spawnSync(process.execPath, [SCRIPT, dir], { encoding: 'utf8' });
    assert.equal(bad.status, 1);
    assert.match(bad.stderr, /bad\.yml:\d+ {2}unpinned-action/);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('an empty directory is a failure, not a pass', () => {
  const dir = mkdtempSync(join(tmpdir(), 'wfpolicy-empty-'));
  try {
    assert.equal(checkDirectory(dir)[0].rule, 'no-workflows');
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('every workflow of this repository complies', () => {
  const dir = resolve(here, '..', 'workflows');
  assert.deepEqual(checkDirectory(dir), []);
});
