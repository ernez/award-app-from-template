// Supply-chain check (review WR-07): the Maven wrapper must verify the distribution it downloads.
// Run: node --test deploy/scripts/
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const properties = readFileSync(resolve(root, 'backend/.mvn/wrapper/maven-wrapper.properties'), 'utf8');

const value = (name) => new RegExp(`^${name}=(.+?)\\s*$`, 'm').exec(properties)?.[1];

test('the wrapper pins the SHA-256 of the Maven distribution it downloads', () => {
  const sum = value('distributionSha256Sum');
  assert.match(sum ?? '', /^[0-9a-f]{64}$/, 'distributionSha256Sum must be a lower-case SHA-256 hex digest');
});

test('the distribution comes from Maven Central over https', () => {
  assert.match(value('distributionUrl') ?? '', /^https:\/\/repo\.maven\.apache\.org\/maven2\/org\/apache\/maven\/apache-maven\/3\.9\.\d+\/apache-maven-3\.9\.\d+-bin\.zip$/);
});

test('mutation: a wrapper file without the checksum line is detected', () => {
  const stripped = properties.replace(/^distributionSha256Sum=.*$/m, '');
  assert.equal(new RegExp('^distributionSha256Sum=(.+?)\\s*$', 'm').exec(stripped), null);
});
