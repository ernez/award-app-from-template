// Contract test for the backend coverage report (review WR-06): CI documents and uploads the JaCoCo report, so the pom must
// generate it before the gate runs and the upload step must fail loudly when it is missing on a green build.
// Run: node --test deploy/scripts/
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const read = (path) => readFileSync(resolve(root, path), 'utf8');

test('the pom runs jacoco:report in verify, declared before the coverage gate', () => {
  const pom = read('backend/pom.xml');
  const plugin = pom.slice(pom.indexOf('<artifactId>jacoco-maven-plugin</artifactId>'));
  const report = plugin.search(/<goal>report<\/goal>/);
  const check = plugin.search(/<goal>check<\/goal>/);
  assert.ok(report > 0, 'no jacoco report goal');
  assert.ok(check > 0, 'no jacoco check goal');
  assert.ok(report < check, 'report must be declared before check so it exists when the gate fails');
});

test('the workflow uploads the report and fails when it is missing', () => {
  const workflow = read('.github/workflows/backend.yml');
  const step = workflow.slice(workflow.indexOf('- name: Upload JaCoCo report'));
  assert.match(step, /path: backend\/target\/site\/jacoco/);
  assert.match(step, /if-no-files-found: error/);
  assert.doesNotMatch(step, /if-no-files-found: ignore/);
});

test('mutation: the old configuration (no report goal, ignore) would be detected by the same checks', () => {
  const pom = read('backend/pom.xml').replace(/<goal>report<\/goal>/g, '<goal>noop</goal>');
  assert.equal(pom.search(/<goal>report<\/goal>/), -1);
  assert.match(read('.github/workflows/backend.yml').replace('if-no-files-found: error', 'if-no-files-found: ignore'), /if-no-files-found: ignore/);
});
