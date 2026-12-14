'use strict';

const assert = require('node:assert/strict');
const test = require('node:test');
const { retryMavenDownload } = require('./verify.cjs');

const failure = (method, status) => ({
  status: 1,
  output: "Could not " + method + " 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/example.pom'. Received status code " + status + " from server",
});

test('GET and HEAD throttling preserve the final compiler diagnostic', async () => {
  const waits = [];
  const diagnostic = { status: 1, output: "Invalid.kt:1: KVUE: Required prop 'value' needs a value or a binding." };
  const results = [failure('GET', 429), failure('HEAD', 429), diagnostic];
  const result = await retryMavenDownload(() => results.shift(), seconds => waits.push(seconds));
  assert.deepEqual(waits, [20, 60]);
  assert.equal(result, diagnostic);
});

test('a successful second attempt on the CI mirror ends the retry loop', async () => {
  const ok = { status: 0, output: 'BUILD SUCCESSFUL' };
  const mirror = failure('GET', 429);
  mirror.output = mirror.output.replace('repo.maven.apache.org', 'maven-central.storage-download.googleapis.com');
  const results = [mirror, ok];
  assert.equal(await retryMavenDownload(() => results.shift(), () => {}), ok);
});

test('persistent throttling still fails after three attempts', async () => {
  let calls = 0;
  const result = await retryMavenDownload(() => { calls++; return failure('GET', 429); }, () => {});
  assert.equal(calls, 3);
  assert.equal(result.status, 1);
});

test('success, ordinary diagnostics and other repository failures are never retried', async () => {
  for (const result of [
    { status: 0, output: 'BUILD SUCCESSFUL' },
    { status: 1, output: 'Invalid.kt:429: KVUE: Illegal value' },
    { status: 1, output: 'Internal compiler error' },
    failure('GET', 404),
    { status: 1, output: failure('GET', 429).output.replace('repo.maven.apache.org', 'other.example') },
  ]) {
    assert.equal(await retryMavenDownload(() => result, () => assert.fail('unexpected retry')), result);
  }
});
