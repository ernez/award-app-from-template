// Policy test for deploy/docker-compose.yml (review WR-04): the local stack runs start-dev Keycloak with public default
// credentials, so every published port must be bound to the loopback interface. Text-based on purpose (no YAML dependency).
// Run: node --test deploy/scripts/
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const composePath = resolve(dirname(fileURLToPath(import.meta.url)), '../docker-compose.yml');

/** Every entry of every `ports:` list, with its quotes removed. */
export function publishedPorts(text) {
  const lines = text.split(/\r?\n/);
  const found = [];
  for (let i = 0; i < lines.length; i++) {
    const header = /^(\s*)ports:\s*$/.exec(lines[i]);
    if (!header) continue;
    for (let j = i + 1; j < lines.length; j++) {
      const item = /^\s*-\s*(.+?)\s*$/.exec(lines[j]);
      if (!item || lines[j].search(/\S/) <= header[1].length) break;
      found.push(item[1].replace(/^["']|["']$/g, ''));
    }
  }
  return found;
}

const loopbackOnly = (port) => /^127\.0\.0\.1:\d+:\d+(\/\w+)?$/.test(port);

test('the compose file publishes ports, and every one is bound to 127.0.0.1', () => {
  const ports = publishedPorts(readFileSync(composePath, 'utf8'));
  assert.ok(ports.length >= 5, `expected the five published ports, found ${JSON.stringify(ports)}`);
  const open = ports.filter((p) => !loopbackOnly(p));
  assert.deepEqual(open, [], `ports reachable from the network: ${open.join(', ')}`);
});

test('mutation: a port without a host address, with 0.0.0.0 or with a bare container port is detected', () => {
  for (const bad of ['5432:5432', '0.0.0.0:8080:8080', '8081', ':8081:8081']) {
    const text = `services:\n  x:\n    ports:\n      - "${bad}"\n`;
    assert.deepEqual(publishedPorts(text).filter((p) => !loopbackOnly(p)), [bad], bad);
  }
  assert.deepEqual(publishedPorts('services:\n  x:\n    ports:\n      - "127.0.0.1:8081:8081"\n').filter((p) => !loopbackOnly(p)), []);
});
