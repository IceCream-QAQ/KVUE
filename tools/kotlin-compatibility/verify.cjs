'use strict';

// Exercise published artifacts, including KSP and the compiler plugin selected by the consumer's KGP.
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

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

function verify(version) {
  assert.ok(expected.has(version), 'Unknown Kotlin version: ' + version);
  const cwd = path.join(root, 'build/kotlin-compatibility', version);
  const wrapper = path.join(cwd, 'gradle/wrapper');
  fs.mkdirSync(wrapper, { recursive: true });
  for (const file of ['settings.gradle.kts', 'build.gradle.kts', 'kvue.components.json', 'src', 'negative']) {
    fs.cpSync(path.join(__dirname, file), path.join(cwd, file), { recursive: true });
  }
  for (const file of ['controls.d.ts', 'controls.cjs']) fs.copyFileSync(path.join(fixtures, file), path.join(cwd, file));
  const jar = path.join(wrapper, 'gradle-wrapper.jar');
  fs.copyFileSync(path.join(root, 'gradle/wrapper/gradle-wrapper.jar'), jar);
  const oldGradle = ['2.3.21', '2.4.0', '2.4.10'].includes(version);
  fs.copyFileSync(oldGradle ? path.join(__dirname, 'gradle-9.2.1.properties') :
    path.join(root, 'gradle/wrapper/gradle-wrapper.properties'), path.join(wrapper, 'gradle-wrapper.properties'));

  function gradle(...tasks) {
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

  console.log('Testing Kotlin ' + version);
  const build = gradle('verifyArtifacts', 'compileProductionExecutableKotlinJs');
  assert.equal(build.status, 0, build.output);
  console.log(build.output.split('\n').find(line => line.startsWith('Kotlin ' + version + ' uses ')));
  const dir = path.join(cwd, 'build/js/packages/kvue-compatibility/kotlin');
  fs.copyFileSync(path.join(fixtures, 'controls.cjs'), path.join(dir, 'controls.cjs'));
  const result = spawnSync(process.execPath, [path.join(dir, 'kvue-compatibility.js')], { cwd, encoding: 'utf8' });
  if (result.error) throw result.error;
  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /KVUE consumer passed/);

  // Never accept a compiler crash as a successful negative test.
  const invalid = gradle('-Pnegative=true', 'compileKotlinJs');
  assert.equal(invalid.status, 1, invalid.output);
  assert.doesNotMatch(invalid.output, /NoSuchMethodError|NoClassDefFoundError|Internal compiler error|IrGenerationExtensionException/i);
  for (const message of ["Optional prop 'title' has no default value", 'cannot be assigned',
    "'width' requires one of string, number", 'Declare slots directly']) {
    assert.ok(invalid.output.split('\n').some(line => line.includes('Invalid.kt:') && line.includes('KVUE:') &&
      line.includes(message)), 'Missing diagnostic: ' + message + '\n' + invalid.output);
  }
  console.log('Kotlin ' + version + ' passed production execution and all four diagnostics.');
}

assert.ok(fs.existsSync(repository), 'Publish KVUE to the local demo repository first.');
const versions = process.argv.slice(2);
for (const version of versions.length ? versions : expected.keys()) verify(version);
