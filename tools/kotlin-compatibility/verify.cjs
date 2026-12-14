'use strict';

// Exercise published artifacts, including KSP and the compiler plugin selected by the consumer's KGP.
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');

const root = path.resolve(__dirname, '../..');
const kvueVersion = process.env.ORG_GRADLE_PROJECT_kvueVersion || fs.readFileSync(path.join(root, 'gradle/kvue.version'), 'utf8').trim();
const repository = path.join(root, '.gradle/kvue-demo-repository');
const fixtures = path.join(root, 'tools/js-components/fixtures');
const expected = new Map([
  ['2.3.21', 'kvue-compiler-plugin-kotlin-2.3.21'],
  ['2.4.0', 'kvue-compiler-plugin-kotlin-2.4.0'],
  ['2.4.10', 'kvue-compiler-plugin-kotlin-2.4.0'],
  ['2.4.20', 'kvue-compiler-plugin'],
  ['2.4.21', 'kvue-compiler-plugin'],
  ['2.5.0', 'kvue-compiler-plugin'],
]);

const mavenThrottle = /Could not (?:GET|HEAD) 'https:\/\/(?:repo\.maven\.apache\.org|maven-central\.storage-download\.googleapis\.com)\/maven2\/[^'\r\n]+'\. Received status code 429\b/;

function waitForMaven(seconds) {
  console.warn('Maven Central returned HTTP 429. Retrying this Gradle invocation in ' + seconds + 's.');
  return delay(seconds * 1000);
}

// Negative compilations intentionally fail. Only retry Gradle's explicit
// Maven Central throttling diagnostic, preserving the last output for assertions.
async function retryMavenDownload(run, wait = waitForMaven) {
  for (const seconds of [20, 60]) {
    const result = run();
    if (result.status !== 1 || !mavenThrottle.test(result.output)) return result;
    await wait(seconds);
  }
  return run();
}

async function verify(version) {
  assert.ok(expected.has(version), 'Unknown Kotlin version: ' + version);
  const cwd = path.join(root, 'build/kotlin-compatibility', version);
  const wrapper = path.join(cwd, 'gradle/wrapper');
  fs.mkdirSync(wrapper, { recursive: true });
  for (const file of ['settings.gradle.kts', 'build.gradle.kts', 'kvue.components.json', 'src', 'negative', 'negative-ksp']) {
    fs.cpSync(path.join(__dirname, file), path.join(cwd, file), { recursive: true });
  }
  for (const file of ['controls.d.ts', 'controls.cjs']) fs.copyFileSync(path.join(fixtures, file), path.join(cwd, file));
  const jar = path.join(wrapper, 'gradle-wrapper.jar');
  fs.copyFileSync(path.join(root, 'gradle/wrapper/gradle-wrapper.jar'), jar);
  const oldGradle = ['2.3.21', '2.4.0', '2.4.10'].includes(version);
  fs.copyFileSync(oldGradle ? path.join(__dirname, 'gradle-9.2.1.properties') :
    path.join(root, 'gradle/wrapper/gradle-wrapper.properties'), path.join(wrapper, 'gradle-wrapper.properties'));

  function runGradle(...tasks) {
    const java = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
    const result = spawnSync(java, ['-classpath', jar, 'org.gradle.wrapper.GradleWrapperMain',
      '--console=plain', '--no-daemon', '--max-workers=2', '-Dorg.gradle.jvmargs=-Xmx1g -XX:MaxMetaspaceSize=768m',
      '-Pkvue.exposeGeneratedSources=false', '-PkvueVersion=' + kvueVersion,
      '-PtestKotlin=' + version, '-PkvueRepo=' + repository, '-PexpectedArtifact=' + expected.get(version), ...tasks],
    { cwd, encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
    if (result.error) throw result.error;
    const output = result.stdout + '\n' + result.stderr;
    return { status: result.status, output };
  }

  const gradle = (...tasks) => retryMavenDownload(() => runGradle(...tasks));
  console.log('Testing Kotlin ' + version);
  const build = await gradle('verifyArtifacts', 'compileProductionExecutableKotlinJs');
  assert.equal(build.status, 0, build.output);
  console.log(build.output.split('\n').find(line => line.startsWith('Kotlin ' + version + ' uses ')));
  const dir = path.join(cwd, 'build/js/packages/kvue-compatibility/kotlin');
  fs.copyFileSync(path.join(fixtures, 'controls.cjs'), path.join(dir, 'controls.cjs'));
  const result = spawnSync(process.execPath, [path.join(dir, 'kvue-compatibility.js')], { cwd, encoding: 'utf8' });
  if (result.error) throw result.error;
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /KVUE consumer passed/);

  // Never accept a compiler crash as a successful negative test.
  const invalid = await gradle('-Pnegative=true', 'compileKotlinJs');
  assert.equal(invalid.status, 1, invalid.output);
  assert.doesNotMatch(invalid.output, /NoSuchMethodError|NoClassDefFoundError|Internal compiler error|IrGenerationExtensionException/i);
  const irMessages = ["Optional prop 'title' has no default value", 'cannot be assigned',
    "'width' requires one of string, number", "'amount' requires one of number", 'Declare slots directly'];
  for (const message of irMessages) {
    assert.ok(invalid.output.split('\n').some(line => line.includes('Invalid.kt:') && line.includes('KVUE:') &&
      line.includes(message)), 'Missing diagnostic: ' + message + '\n' + invalid.output);
  }
  // Invalid declarations stop KSP before IR runs. Verify them in a separate compilation
  // against the same annotated source that the K2 editor tests load.
  const ksp = await gradle('-PnegativeKsp=true', 'kspKotlinJs');
  assert.equal(ksp.status, 1, ksp.output);
  assert.doesNotMatch(ksp.output, /NoSuchMethodError|NoClassDefFoundError|Internal compiler error|Exception in thread|\[ksp\] [\w.]+Exception:/i);
  const fixture = fs.readFileSync(path.join(cwd, 'negative-ksp', 'InvalidComponents.kt'), 'utf8');
  const diagnostics = ksp.output.split('\n').filter(line => line.includes('InvalidComponents.kt:') && line.includes('KVUE:'));
  const expectedErrors = fixture.split(/\r?\n/).flatMap((line, index) =>
    line.includes('// EXPECT ') ? [{ line: index + 1, message: line.split('// EXPECT ')[1] }] : []);
  assert.ok(expectedErrors.length > 0);
  for (const error of expectedErrors) {
    assert.ok(diagnostics.some(line => line.includes('InvalidComponents.kt:' + error.line + ':') &&
      line.includes('KVUE: ' + error.message)), 'Missing KSP diagnostic at ' + error.line + ': ' + error.message + '\n' + ksp.output);
  }
  assert.equal(diagnostics.length, expectedErrors.length, ksp.output);
  console.log('Kotlin ' + version + ' passed production execution, ' + irMessages.length + ' IR and ' + expectedErrors.length + ' KSP diagnostics.');
}

async function main() {
  assert.ok(fs.existsSync(repository), 'Publish KVUE to the local demo repository first.');
  const versions = process.argv.slice(2);
  for (const version of versions.length ? versions : expected.keys()) await verify(version);
}

if (require.main === module) main().catch(error => {
  console.error(error);
  process.exitCode = 1;
});

module.exports = { retryMavenDownload };
