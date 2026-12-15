// Policy test for the web image build arguments (PR 3 review, finding 5): VITE_OIDC_AUTHORITY and VITE_OIDC_CLIENT_ID are
// baked into the public bundle, so a silently defaulted value sends every user to the wrong identity provider and cannot be
// told apart from a correct build. The three files below must agree: web/Dockerfile has no default and fails the build when
// either value is empty or missing, deploy/docker-compose.yml requires both, .github/workflows/images.yml passes both.
// Text based on purpose (no YAML dependency), like compose-policy.test.mjs.
// Run: node --test "deploy/scripts/*.test.mjs"
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const read = (relative) => readFileSync(resolve(root, relative), 'utf8');
const ARGS = ['VITE_OIDC_AUTHORITY', 'VITE_OIDC_CLIENT_ID'];

const linesOf = (text) => text.split(/\r?\n/);

/** Problems of a Dockerfile text: a default on an ARG, a missing ARG, or a missing guard before the generate/build step. */
export function dockerfileProblems(text) {
  const problems = [];
  const lines = linesOf(text);
  for (const name of ARGS) {
    const declared = lines.filter((l) => new RegExp(`^ARG\\s+${name}(=|\\s|$)`).test(l));
    if (declared.length !== 1) {
      problems.push(`${name}: expected exactly one ARG line, found ${declared.length}`);
    } else if (declared[0].includes('=')) {
      problems.push(`${name}: the ARG has a default value (${declared[0].trim()})`);
    }
  }
  // Join continuation lines so a guard split over several lines is one instruction.
  const instructions = [];
  let current = '';
  for (const line of lines) {
    if (current === '' && (line.trim() === '' || line.trim().startsWith('#'))) continue;
    current += line.replace(/\\\s*$/, ' ');
    if (!/\\\s*$/.test(line)) {
      instructions.push(current);
      current = '';
    }
  }
  const buildAt = instructions.findIndex((i) => /^RUN\s.*\bnpm run build\b/.test(i));
  if (buildAt < 0) problems.push('no RUN step with `npm run build` found');
  for (const name of ARGS) {
    const guardAt = instructions.findIndex((i) => new RegExp(`^RUN\\s.*\\$\\{${name}:\\?[^}]+\\}`).test(i));
    if (guardAt < 0) problems.push(`${name}: no RUN guard of the form \${${name}:?message}`);
    else if (buildAt >= 0 && guardAt >= buildAt) problems.push(`${name}: the guard must run before the build step`);
  }
  return problems;
}

/** Problems of the compose text: the web build args must use the required form `${NAME:?message}` and no fallback. */
export function composeProblems(text) {
  const problems = [];
  const lines = linesOf(text);
  for (const name of ARGS) {
    const found = lines.filter((l) => new RegExp(`^\\s*${name}:\\s`).test(l));
    if (found.length === 0) problems.push(`${name}: not passed as a build argument`);
    for (const line of found) {
      const value = line.split(':').slice(1).join(':').trim();
      if (new RegExp(`\\$\\{${name}:-`).test(value) || new RegExp(`\\$\\{${name}-`).test(value)) {
        problems.push(`${name}: has a fallback default (${value})`);
      } else if (!new RegExp(`^\\$\\{${name}:\\?[^}]+\\}$`).test(value)) {
        problems.push(`${name}: must use the required form \${${name}:?message}, found ${value}`);
      }
    }
  }
  return problems;
}

/** Problems of the images workflow text: the web image build must pass both arguments with a non-empty value. */
export function workflowProblems(text) {
  const lines = linesOf(text);
  const start = lines.findIndex((l) => /docker build -f web\/Dockerfile/.test(l) && !/^\s*#/.test(l));
  if (start < 0) return ['no `docker build -f web/Dockerfile` step found'];
  // The step runs until the next step or a blank line.
  let end = start + 1;
  while (end < lines.length && lines[end].trim() !== '' && !/^\s*-\s+name:/.test(lines[end])) end += 1;
  const command = lines.slice(start, end).join(' ');
  const problems = [];
  for (const name of ARGS) {
    if (!new RegExp(`--build-arg\\s+${name}=\\S+`).test(command)) {
      problems.push(`${name}: the web image build does not pass --build-arg ${name}=<value>`);
    }
  }
  return problems;
}

const GOOD_DOCKERFILE = [
  'FROM node AS build',
  'ARG VITE_OIDC_AUTHORITY',
  'ARG VITE_OIDC_CLIENT_ID',
  'ENV VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY \\',
  '    VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID',
  'RUN : "${VITE_OIDC_AUTHORITY:?required}" \\',
  ' && : "${VITE_OIDC_CLIENT_ID:?required}"',
  'RUN npm run generate && npm run build',
  '',
].join('\n');

const GOOD_COMPOSE = [
  'services:',
  '  web:',
  '    build:',
  '      args:',
  '        VITE_OIDC_AUTHORITY: ${VITE_OIDC_AUTHORITY:?set VITE_OIDC_AUTHORITY}',
  '        VITE_OIDC_CLIENT_ID: ${VITE_OIDC_CLIENT_ID:?set VITE_OIDC_CLIENT_ID}',
  '',
].join('\n');

const GOOD_WORKFLOW = [
  'jobs:',
  '  images:',
  '    steps:',
  '      - name: Build the web image',
  '        run: >-',
  '          docker build -f web/Dockerfile -t myaward-web:ci',
  '          --build-arg VITE_OIDC_AUTHORITY=http://localhost:8080/realms/myaward',
  '          --build-arg VITE_OIDC_CLIENT_ID=myaward-ui',
  '          .',
  '',
].join('\n');

// ---- the real files ----

test('web/Dockerfile has no default for either argument and fails the build when one is empty or missing', () => {
  assert.deepEqual(dockerfileProblems(read('web/Dockerfile')), []);
});

test('web/Dockerfile names no host', () => {
  assert.doesNotMatch(read('web/Dockerfile'), /localhost|127\.0\.0\.1/);
});

test('deploy/docker-compose.yml requires both arguments for the web build, with no fallback', () => {
  assert.deepEqual(composeProblems(read('deploy/docker-compose.yml')), []);
});

test('.github/workflows/images.yml passes both arguments explicitly to the web image build', () => {
  assert.deepEqual(workflowProblems(read('.github/workflows/images.yml')), []);
});

// ---- the checks themselves (each mutation must be detected, the good samples must pass) ----

test('the compliant samples pass', () => {
  assert.deepEqual(dockerfileProblems(GOOD_DOCKERFILE), []);
  assert.deepEqual(composeProblems(GOOD_COMPOSE), []);
  assert.deepEqual(workflowProblems(GOOD_WORKFLOW), []);
});

test('mutation: a Dockerfile ARG with a default is detected', () => {
  const bad = GOOD_DOCKERFILE.replace('ARG VITE_OIDC_AUTHORITY\n', 'ARG VITE_OIDC_AUTHORITY=http://example.invalid/realms/x\n');
  assert.match(dockerfileProblems(bad).join('\n'), /VITE_OIDC_AUTHORITY: the ARG has a default value/);
  const bad2 = GOOD_DOCKERFILE.replace('ARG VITE_OIDC_CLIENT_ID\n', 'ARG VITE_OIDC_CLIENT_ID=myaward-ui\n');
  assert.match(dockerfileProblems(bad2).join('\n'), /VITE_OIDC_CLIENT_ID: the ARG has a default value/);
});

test('mutation: a Dockerfile without the guard, or with the guard after the build, is detected', () => {
  const noGuard = GOOD_DOCKERFILE.replace(/RUN : [^\n]*\\\n[^\n]*\n/, '');
  const problems = dockerfileProblems(noGuard).join('\n');
  assert.match(problems, /VITE_OIDC_AUTHORITY: no RUN guard/);
  assert.match(problems, /VITE_OIDC_CLIENT_ID: no RUN guard/);

  const late = [
    'ARG VITE_OIDC_AUTHORITY',
    'ARG VITE_OIDC_CLIENT_ID',
    'RUN npm run generate && npm run build',
    'RUN : "${VITE_OIDC_AUTHORITY:?required}" && : "${VITE_OIDC_CLIENT_ID:?required}"',
  ].join('\n');
  assert.match(dockerfileProblems(late).join('\n'), /the guard must run before the build step/);
});

test('mutation: a guard that only tests one of the two arguments is detected', () => {
  const half = GOOD_DOCKERFILE.replace(' && : "${VITE_OIDC_CLIENT_ID:?required}"\n', '\n');
  assert.deepEqual(
    dockerfileProblems(half).filter((p) => p.startsWith('VITE_OIDC_CLIENT_ID')),
    ['VITE_OIDC_CLIENT_ID: no RUN guard of the form ${VITE_OIDC_CLIENT_ID:?message}'],
  );
});

test('mutation: a missing ARG line is detected', () => {
  const bad = GOOD_DOCKERFILE.replace('ARG VITE_OIDC_CLIENT_ID\n', '');
  assert.match(dockerfileProblems(bad).join('\n'), /VITE_OIDC_CLIENT_ID: expected exactly one ARG line, found 0/);
});

test('mutation: a compose fallback default or a plain value is detected', () => {
  const fallback = GOOD_COMPOSE.replace('${VITE_OIDC_AUTHORITY:?set VITE_OIDC_AUTHORITY}', '${VITE_OIDC_AUTHORITY:-http://localhost:8080/realms/myaward}');
  assert.match(composeProblems(fallback).join('\n'), /VITE_OIDC_AUTHORITY: has a fallback default/);
  const plain = GOOD_COMPOSE.replace('${VITE_OIDC_CLIENT_ID:?set VITE_OIDC_CLIENT_ID}', 'myaward-ui');
  assert.match(composeProblems(plain).join('\n'), /VITE_OIDC_CLIENT_ID: must use the required form/);
  const missing = GOOD_COMPOSE.replace(/ {8}VITE_OIDC_CLIENT_ID:[^\n]*\n/, '');
  assert.match(composeProblems(missing).join('\n'), /VITE_OIDC_CLIENT_ID: not passed as a build argument/);
});

test('mutation: a workflow web build without one of the arguments, or with an empty value, is detected', () => {
  const noClient = GOOD_WORKFLOW.replace('          --build-arg VITE_OIDC_CLIENT_ID=myaward-ui\n', '');
  assert.deepEqual(workflowProblems(noClient), ['VITE_OIDC_CLIENT_ID: the web image build does not pass --build-arg VITE_OIDC_CLIENT_ID=<value>']);
  const noAuthority = GOOD_WORKFLOW.replace('          --build-arg VITE_OIDC_AUTHORITY=http://localhost:8080/realms/myaward\n', '');
  assert.match(workflowProblems(noAuthority).join('\n'), /VITE_OIDC_AUTHORITY/);
  const empty = GOOD_WORKFLOW.replace('VITE_OIDC_CLIENT_ID=myaward-ui', 'VITE_OIDC_CLIENT_ID= ');
  assert.match(workflowProblems(empty).join('\n'), /VITE_OIDC_CLIENT_ID/);
  assert.deepEqual(workflowProblems('jobs: {}\n'), ['no `docker build -f web/Dockerfile` step found']);
});
