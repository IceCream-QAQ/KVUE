'use strict';

const { test, before } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const { analyze, generate } = require('./generate.cjs');

const nodeModules = path.resolve(process.env.KVUE_NODE_MODULES || path.join(__dirname, '../../build/js/node_modules'));
const configDirectory = path.join(__dirname, 'fixtures');
const configuration = JSON.parse(fs.readFileSync(path.join(configDirectory, 'components.json'), 'utf8'));
let report;
before(() => { report = analyze(configuration, nodeModules, configDirectory); });
const component = name => report.components.find(value => value.name === name);

test('extracts named slots from intersected component constructors and emits their schema', () => {
  assert.deepEqual(component('ForeignCounter').slots, ['default', 'header', 'item']);
  const directory = fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'kvue-slot-schema-'));
  try {
    generate(configuration, nodeModules, directory, configDirectory);
    const schema = fs.readFileSync(path.join(directory, 'kotlin/com/IceCreamQAQ/KVUE/importer/fixtures/foreign/ForeignCounter.kt'), 'utf8');
    assert.ok(schema.includes('@SlotNames("default", "header", "item")'));
    assert.ok(schema.includes('@Slot("item")'));
    assert.ok(schema.includes('val index: Double'));
    assert.ok(schema.includes('val selected: Boolean?'));
    assert.ok(!schema.includes('@SlotNames("$stable"'));
  } finally {
    assert.equal(path.dirname(path.resolve(directory)), path.resolve(require('node:os').tmpdir()));
    assert.ok(path.basename(directory).startsWith('kvue-slot-schema-'));
    fs.rmSync(directory, { recursive: true, force: true });
  }
});

test('slot receivers preserve primitive, optional, record and callback fields', () => {
  const slots = component('ForeignCounter').scopedSlots;
  assert.deepEqual(slots.find(slot => slot.name === 'default').properties, [
    { name: 'count', memberName: 'count', kotlin: 'Double' },
  ]);
  const fields = slots.find(slot => slot.name === 'item').properties;
  assert.equal(fields.find(field => field.name === 'row').kotlin, 'ForeignCounterRow');
  assert.equal(component('ForeignCounter').records[0].fields[0].kotlin, 'String');
  assert.equal(fields.find(field => field.name === 'format').kotlin, '(String) -> String');
  assert.equal(fields.find(field => field.name === 'data-id').memberName, 'dataId');
  assert.equal(slots.some(slot => slot.name === 'header'), false);
});

test('extracts exposed instance methods from declarations and source without inventing functional instances', () => {
  const input = component('ElInput');
  assert.equal(input.methods.find(method => method.name === 'focus').returns, 'Unit');
  assert.ok(!input.methods.some(method => method.name === 'onChange' || method.name === 'onUpdate:modelValue'));
  assert.equal(input.methods.find(method => method.name === 'clear').parameters[0].optional, true);
  assert.equal(component('ForeignCounter').methods.find(method => method.name === 'reset').parameters[0].kotlin, 'Double?');
  assert.equal(component('ForeignCounter').methods.find(method => method.name === 'arity').variadic, true);
  assert.equal(component('SourceCounter').methods.find(method => method.name === 'reset').returns, 'Double');
  assert.deepEqual(component('SourceArray').methods.map(method => method.name), ['labelWith']);
  assert.deepEqual(component('SourceFunctional').methods, []);
  assert.deepEqual(component('ForeignFunctional').methods, []);
});

test('generic Element Plus SFC declarations expose their real scoped slot props', () => {
  assert.equal(component('ElTable').kind, 'stateful');
  const column = component('ElTableColumn');
  assert.equal(column.kind, 'stateful');
  assert.deepEqual(column.slots, ['default', 'expand', 'filter-icon', 'header']);
  assert.deepEqual(column.scopedSlots.find(slot => slot.name === 'default').properties, [
    { name: '$index', memberName: 'index', kotlin: 'Double' },
    { name: 'column', memberName: 'column', kotlin: 'dynamic' },
    { name: 'row', memberName: 'row', kotlin: 'dynamic' },
  ]);
});

test('JavaScript functional component JSDoc supplies typed slot receiver fields', () => {
  assert.deepEqual(component('SourceFunctional').scopedSlots, [{
    name: 'item', properties: [
      { name: 'count', memberName: 'count', kotlin: 'Double?' },
      { name: 'label', memberName: 'label', kotlin: 'String' },
    ],
  }]);
});

test('source exposure respects closed APIs and reports conditional or unknown interfaces', () => {
  const result = analyze({ libraries: [{ module: './expose-contracts.mjs', source: 'expose-contracts.mjs',
    package: 'fixtures.exposed', exports: '*' }] }, nodeModules, configDirectory);
  for (const name of ['Closed', 'Conditional', 'Unknown']) {
    const entry = result.components.find(component => component.name === name);
    assert.deepEqual(entry.methods, []);
    assert.deepEqual(entry.exposedProperties, []);
  }
  const echo = result.components.find(component => component.name === 'Returned').methods[0];
  assert.equal(echo.name, 'echo');
  assert.equal(echo.parameters[0].kotlin, 'String');
  assert.equal(echo.returns, 'String');
  assert.ok(result.diagnostics.some(value => value.reason.includes('Conditional or repeated expose')));
  assert.ok(result.diagnostics.some(value => value.reason.includes('full expose() object')));
});

function assertNavigation(component, filename, text) {
  const target = component.navigation;
  assert.ok(target, component.name);
  assert.ok(path.isAbsolute(target.file));
  assert.ok(target.file.endsWith('/' + filename), target.file);
  const line = fs.readFileSync(target.file, 'utf8').split(/\r\n|\n|\r/)[target.line - 1];
  assert.equal(line.slice(target.column - 1, target.column - 1 + target.length), text);
  assert.equal(target.text, text);
}

test('component navigation resolves declaration aliases and default re-exports', () => {
  const library = { module: './navigation-entry.mjs', declarations: 'navigation-entry.d.ts',
    package: 'fixtures.navigation', exports: { RenamedWidget: 'KotlinWidget', DefaultWidget: 'KotlinDefault' } };
  const result = analyze({ libraries: [library] }, nodeModules, configDirectory);
  assert.deepEqual(result.components.map(value => value.name), ['KotlinWidget', 'KotlinDefault']);
  for (const value of result.components) {
    assertNavigation(value, 'navigation-component.d.ts', 'ActualWidget');
    assert.equal(value.moduleSource, path.join(configDirectory, 'navigation-entry.mjs').replaceAll('\\', '/'));
  }
});

test('component navigation falls back to JS definitions and CommonJS exports', () => {
  const library = { module: './navigation-entry.mjs', source: 'navigation-entry.mjs',
    package: 'fixtures.navigation', exports: '*' };
  const result = analyze({ libraries: [library] }, nodeModules, configDirectory);
  for (const value of result.components) assertNavigation(value, 'navigation-component.mjs', 'ActualWidget');
  assertNavigation(component('SourceCommonJs'), 'source-commonjs.cjs', 'module');
  assertNavigation(component('ForeignCommonJs'), 'foreign-commonjs.d.ts', 'component');
});

test('real Element Plus navigation points to the exported component declaration', () => {
  assertNavigation(component('ElButton'), 'index.d.ts', 'ElButton');
  assert.ok(component('ElButton').navigation.file.includes('/components/button/'));
  assertNavigation(component('ElInput'), 'index.d.ts', 'ElInput');
  assert.ok(component('ElInput').moduleSource.endsWith('/element-plus/lib/index.js'));
});

test('navigation coordinates use UTF-16 columns and survive CRLF line endings', () => {
  const root = path.join(__dirname, 'build/navigation-tests');
  fs.mkdirSync(root, { recursive: true });
  const directory = fs.mkdtempSync(path.join(root, 'crlf-'));
  const file = path.join(directory, 'widget.d.ts');
  const line = '/*😀*/ export declare const ActualWidget: { render(): unknown };';
  fs.writeFileSync(file, '// header\r\n' + line + '\r\n');
  const value = analyze({ libraries: [{ module: 'navigation-test', declarations: file,
    package: 'fixtures.navigation', exports: ['ActualWidget'] }] }, nodeModules, directory).components[0];
  assertNavigation(value, 'widget.d.ts', 'ActualWidget');
  assert.equal(value.navigation.line, 2);
  assert.equal(value.navigation.column, line.indexOf('ActualWidget') + 1);
});

test('discovers named, default, CommonJS, functional and plain options components', () => {
  assert.deepEqual(report.components.filter(value => value.analysis === 'declaration' && value.module !== './controls.cjs').map(value => value.name).sort(), ['ElButton', 'ElInput', 'ElSwitch', 'ElTable', 'ElTableColumn', 'ForeignCommonJs', 'ForeignCounter', 'ForeignDefault', 'ForeignFunctional', 'ForeignOptions']);
  assert.equal(component('ForeignFunctional').kind, 'functional');
  assert.equal(component('ForeignOptions').kind, 'options');
  assert.ok(report.skipped.some(value => value.exportName === 'installer'));
  assert.ok(report.skipped.some(value => value.exportName === 'utility'));
});

test('reads JS options, aliases, imported constants, spreads and JSDoc without declarations', () => {
  assert.deepEqual(report.components.filter(value => value.analysis === 'source').map(value => value.name).sort(), ['SourceArray', 'SourceCommonJs', 'SourceCounter', 'SourceFunctional']);
  const counter = component('SourceCounter');
  assert.equal(counter.props.find(value => value.name === 'title').required, true);
  assert.equal(counter.props.find(value => value.name === 'title').kotlin, 'String');
  assert.equal(counter.props.find(value => value.name === 'initial').required, false);
  assert.equal(counter.props.find(value => value.name === 'initial').kotlin, 'Double');
  assert.equal(counter.props.find(value => value.name === 'enabled').required, false);
  assert.equal(counter.props.find(value => value.name === 'enabled').kotlin, 'Boolean');
  assert.equal(counter.props.find(value => value.name === 'mixed').kotlin, 'Any');
  assert.equal(counter.props.find(value => value.name === 'note').kotlin, 'String?');
  assert.deepEqual(counter.events.find(value => value.name === 'changed').arguments, ['Double', 'String']);
  assert.equal(counter.events.find(value => value.name === 'update:modelValue').variadic, true);
  assert.deepEqual(component('SourceCommonJs').events[0].arguments, ['Double']);
  assert.ok(report.sources.some(file => file.endsWith('/source-props.mjs')));
});

test('preserves string-array prop and event names and functional JSDoc', () => {
  assert.deepEqual(component('SourceArray').props.map(value => [value.name, value.kotlin, value.required]), [['caption', 'Any?', false]]);
  assert.deepEqual(component('SourceArray').events.map(value => [value.name, value.variadic]), [['bulk', true], ['selected', true]]);
  assert.equal(component('SourceFunctional').kind, 'functional');
  assert.deepEqual(component('SourceFunctional').props.map(value => [value.name, value.kotlin, value.required]), [['label', 'String', true]]);
  assert.deepEqual(component('SourceFunctional').events.map(value => value.name), ['picked']);
});

test('resolves a JS entry automatically when no declaration entry is configured', () => {
  const module = path.join(configDirectory, 'source-options.mjs').replaceAll('\\', '/');
  const automatic = analyze({ libraries: [{ module, package: 'fixtures.auto', exports: ['SourceCounter'] }] }, nodeModules);
  assert.equal(automatic.components[0].analysis, 'source');
  assert.equal(automatic.components[0].props.find(value => value.name === 'title').required, true);
});

test('npm resolution falls back to JS, prefers declarations, and permits an explicit source entry', () => {
  const directory = fs.mkdtempSync(path.join(nodeModules, 'kvue-js-source-test-'));
  const module = path.basename(directory);
  const source = path.join(directory, 'index.cjs');
  const library = { module, package: 'fixtures.npm', exports: ['FromPackage'] };
  try {
    fs.writeFileSync(path.join(directory, 'package.json'), JSON.stringify({ name: module, main: './index.cjs' }));
    fs.writeFileSync(source, 'throw new Error("Must not execute"); exports.FromPackage = { props: { label: { type: String, required: true } }, render() {} };');
    const javascript = analyze({ libraries: [library] }, nodeModules).components[0];
    assert.equal(javascript.analysis, 'source');
    assert.equal(javascript.props[0].kotlin, 'String');
    const output = path.join(directory, 'out');
    generate({ libraries: [library] }, nodeModules, output);
    const inputs = () => JSON.parse(fs.readFileSync(path.join(output, 'inputs.json'), 'utf8')).map(file => path.resolve(file));
    assert.ok(inputs().includes(source));
    assert.ok(inputs().includes(path.join(directory, 'package.json')));
    assert.ok(inputs().includes(path.join(directory, 'index.d.cts')), 'new declaration can supersede CommonJS');
    fs.writeFileSync(path.join(directory, 'index.d.cts'), 'export declare const FromPackage: { props: { label: BooleanConstructor }; render(): any };');
    const preferred = generate({ libraries: [library] }, nodeModules, output).components[0];
    assert.equal(preferred.props[0].kotlin, 'Boolean');
    fs.unlinkSync(path.join(directory, 'index.d.cts'));
    fs.writeFileSync(path.join(directory, 'package.json'), JSON.stringify({ name: module, main: './index.cjs', types: './index.d.ts' }));
    fs.writeFileSync(path.join(directory, 'index.d.ts'), 'export declare const FromPackage: { props: { label: { type: NumberConstructor; required: true } }; render(): any };');
    const declared = analyze({ libraries: [library] }, nodeModules).components[0];
    assert.equal(declared.analysis, 'declaration');
    assert.equal(declared.props[0].kotlin, 'Double');
    const forced = analyze({ libraries: [{ ...library, source }] }, nodeModules).components[0];
    assert.equal(forced.analysis, 'source');
    assert.equal(forced.props[0].kotlin, 'String');
    assert.throws(() => analyze({ libraries: [{ ...library, source, declarations: 'index.d.ts' }] }, nodeModules), /Choose declarations or source/);
  } finally {
    assert.equal(path.dirname(directory), nodeModules);
    fs.rmSync(directory, { recursive: true });
  }
});

test('source inspection is static, ordered, bounded and reports unresolved metadata', () => {
  const library = { module: './source-cases.js', source: 'source-cases.js', package: 'fixtures.cases', exports: '*' };
  const result = analyze({ libraries: [library] }, nodeModules, configDirectory);
  const find = name => result.components.find(value => value.exportName === name);
  assert.equal(find('Ordered').props.find(value => value.name === 'title').required, true);
  assert.equal(find('Ordered').props.find(value => value.name === 'count').kotlin, 'String');
  assert.equal(find('Ordered').props.find(value => value.name === 'date').kotlin, 'Any');
  assert.deepEqual(find('Partial').props.map(value => value.name), ['after']);
  assert.deepEqual(find('Partial').events.map(value => value.name), ['known']);
  assert.equal(find('UnknownConstructors').props[0].kotlin, 'Any?');
  assert.deepEqual(find('DynamicProps').props, []);
  assert.deepEqual(find('Circular').props, []);
  assert.deepEqual(find('Mutated').props, []);
  assert.deepEqual(find('Mutated').events, []);
  assert.deepEqual(find('MutatedAlias').props, []);
  assert.deepEqual(find('MutatedExport').props, []);
  assert.deepEqual(find('MutatedShorthand').props, []);
  assert.deepEqual(find('Getter').props, []);
  assert.equal(find('Setup').props[0].name, 'value');
  assert.deepEqual(find('OptionalValidator').events[0].arguments, ['Double?']);
  assert.equal(find('default').props[0].name, 'caption');
  assert.ok(result.skipped.some(value => value.exportName === 'Fake'));
  for (const name of ['Partial', 'DynamicProps', 'Circular', 'Mutated', 'MutatedAlias', 'Getter', 'Fake']) {
    assert.ok(result.diagnostics.some(value => value.component === name && value.file?.endsWith('source-cases.js') && value.line > 0), name);
  }
});

test('preserves requiredness, nullability and reserved prop names', () => {
  const props = component('ForeignCounter').props;
  assert.equal(props.find(value => value.name === 'label').required, true);
  assert.equal(props.find(value => value.name === 'start').kotlin, 'Double');
  assert.equal(props.find(value => value.name === 'start').required, false);
  assert.equal(props.find(value => value.name === 'note').kotlin, 'String?');
  assert.equal(props.find(value => value.name === 'nullableFormat').kotlin, '((String) -> String?)?');
  assert.equal(props.find(value => value.name === 'content').memberName, 'contentProp');
  assert.equal(component('ForeignOptions').props.find(value => value.name === 'label').kotlin, 'String');
});

test('extracts typed events and adapts rest events and rest callback props', () => {
  const counter = component('ForeignCounter');
  assert.deepEqual(counter.events.find(value => value.name === 'change').arguments, ['Double', 'String']);
  assert.deepEqual(counter.events.find(value => value.name === 'update:modelValue').arguments, ['Double']);
  assert.equal(counter.events.find(value => value.name === 'bulk').variadic, true);
  assert.equal(counter.props.find(value => value.name === 'format').variadic, true);
  assert.ok(!counter.props.some(value => value.name === 'onChange'));
});

test('reports lossy type conversions instead of pretending to have exact types', () => {
  assert.ok(report.diagnostics.some(value => value.component === 'ForeignCounter' && value.member === 'event:bulk'));
  assert.ok(report.diagnostics.some(value => value.member === 'prop:format' && value.reason.includes('Rest callback')));
});

test('analysis CLI returns schemas as JSON without creating build outputs', () => {
  const root = path.join(__dirname, 'build/js-importer-tests');
  fs.mkdirSync(root, { recursive: true });
  const workingDirectory = fs.mkdtempSync(path.join(root, 'analysis-'));
  const process = spawnSync(global.process.execPath, [path.join(__dirname, 'generate.cjs'), '--analyze',
    '--config', path.join(configDirectory, 'components.json'), '--node-modules', nodeModules],
    { cwd: workingDirectory, encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
  assert.equal(process.status, 0, process.stderr);
  const analysis = JSON.parse(process.stdout);
  assert.equal(analysis.components.length, report.components.length);
  assert.ok(analysis.schemas.find(schema => schema.name === 'SourceCounter').text.includes('@JsComponent'));
  assert.deepEqual(fs.readdirSync(workingDirectory), []);
});

test('fails clearly for a selected missing or non-component export', () => {
  const library = configuration.libraries[0];
  assert.throws(() => analyze({ libraries: [{ ...library, exports: ['MissingComponent'] }] }, nodeModules, configDirectory), /Export 'MissingComponent' is missing/);
  assert.throws(() => analyze({ libraries: [{ ...library, exports: ['installer'] }] }, nodeModules, configDirectory), /not a recognized Vue component/);
});

test('regeneration removes stale generated declarations and preserves unrelated files', () => {
  const root = path.join(__dirname, 'build/js-importer-tests');
  fs.mkdirSync(root, { recursive: true });
  const output = fs.mkdtempSync(path.join(root, 'generation-'));
  const first = generate(configuration, nodeModules, output, configDirectory);
  const unrelated = path.join(output, 'notes.txt');
  fs.writeFileSync(unrelated, 'keep');
  const subset = { libraries: [{ ...configuration.libraries[0], exports: ['ForeignCounter'] }] };
  const second = generate(subset, nodeModules, output, configDirectory);
  assert.equal(second.components.length, 1);
  for (const stale of first.files.filter(file => !second.files.includes(file))) assert.equal(fs.existsSync(path.join(output, stale)), false);
  assert.equal(fs.readFileSync(unrelated, 'utf8'), 'keep');
  const content = fs.readFileSync(path.join(output, second.files[0]), 'utf8');
  assert.match(content, /@JsComponent/);
  assert.match(content, /variadic = true/);
});

test('DOM mappings require lib.dom provenance and keep function props separate from emits', () => {
  const prop = (name, key) => component(name).props.find(p => p.name === key);
  assert.equal(prop('BareAction', 'onClick'), undefined);
  assert.equal(prop('CallbackAction', 'onClick').listener, true);
  assert.equal(component('CallbackAction').events.length, 0);
  assert.equal(prop('EmitAction', 'onClick'), undefined);
  assert.deepEqual(component('EmitAction').events.map(e => e.name), ['click']);
  assert.equal(prop('NativeAction', 'onClick').kotlin, '(org.w3c.dom.pointerevents.PointerEvent) -> Unit');
  assert.equal(prop('NativeEditor', 'onInput').kotlin, '(org.w3c.dom.events.InputEvent) -> Unit');
  assert.equal(prop('NativeEditor', 'onSubmit').kotlin, '(org.w3c.dom.events.Event) -> Unit');
  assert.ok(report.diagnostics.some(d => d.typescript === 'SubmitEvent' && d.reason.includes('Kotlin parent')));
  assert.deepEqual(prop('BareAction', 'variant').domain, ['=solid', '=quiet']);
  assert.deepEqual(prop('ScalarEditor', 'width').domain, ['string', 'number']);
});

test('an open string union does not inherit the first literal as its entire domain', () => {
  const fields = name => Object.fromEntries(component(name).props.map(p => [p.name, p]));
  const editor = fields('PasswordEditor');
  for (const prop of [editor.type, editor.autocomplete, editor.reversed, editor.pattern,
    fields('NativeEditor').type, fields('NativeEditor').autocomplete]) {
    assert.equal(prop.kotlin, 'String', prop.name);
    assert.equal(prop.required, false, prop.name);
    assert.equal(prop.domain, undefined, prop.name);
  }
  assert.equal(editor.nullable.kotlin, 'String?');
  assert.equal(editor.nullable.domain, undefined);
  assert.deepEqual(editor.mode.domain.toSorted(), ['=', '=compact', '=large']);
});

test('concrete, open, bounded and any arguments have different generated contracts', () => {
  const slot = (name, field) => component(name).scopedSlots[0].properties.find(p => p.name === field).kotlin;
  const text = component('TextPicker');
  assert.equal(text.props.find(p => p.name === 'entries').kotlin, 'Array<out TextPickerEntry>');
  assert.deepEqual(text.records[0].fields.map(f => [f.name, f.kotlin, f.optional]), [
    ['label', 'String', false], ['value', 'String', false], ['disabled', 'Boolean', true],
  ]);
  assert.equal(slot('TextPicker', 'entry'), 'TextPickerEntry');
  assert.equal(slot('People', 'row'), 'PeoplePerson');
  assert.equal(slot('People', 'value'), 'Any?');
  assert.deepEqual(component('People').props.find(p => p.name === 'rowKey').domain.sort(), ['=id', '=name']);
  assert.deepEqual(component('Picker').typeParameters, ['T']);
  assert.deepEqual(component('Picker').events[0].arguments, ['T']);
  assert.equal(slot('Picker', 'entry'), 'PickerEntry<T>');
  assert.equal(slot('Picker', 'value'), 'T');
  assert.equal(slot('Grid', 'row'), 'R');
  assert.equal(slot('Grid', 'value'), 'Any?');
  assert.deepEqual(component('LimitedPicker').typeParameters, []);
  assert.deepEqual(component('LimitedPicker').records[0].fields.find(f => f.name === 'value').domain, ['string', 'number']);
  assert.deepEqual(component('UntypedPicker').typeParameters, []);
  assert.ok(report.diagnostics.some(d => d.component === 'UntypedPicker' && d.typescript === 'any'));
  assert.equal(report.diagnosticSummary.reduce((n, item) => n + item.count, 0), report.diagnostics.length);
});

test('a non-null generic row remains bound across slots and the public instance', t => {
  const directory = fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'kvue-generic-'));
  t.after(() => fs.rmSync(directory, {recursive:true, force:true}));
  const declarations = path.join(directory, 'bridge.d.ts');
  fs.writeFileSync(declarations, `
    export declare const Table: <T extends {}>(props: {rows: readonly T[]}) => {
      __ctx?: {
        props: {rows: readonly T[]}
        emit: (event:"select", row:T)=>void
        slots: {item(scope:{row:T}):unknown}
        expose(instance:{first():T}):void
      }
    }
  `);
  const table = analyze({libraries:[{module:'bridge',package:'bridge',declarations}]}, nodeModules).components[0];
  const source = require('./generate.cjs').renderSchema(table);
  assert.match(source, /interface Table<T : Any>/);
  assert.match(source, /interface Slot0<T : Any>/);
  assert.match(source, /fun first\(\): T/);
  assert.match(source, /val row: T/);
});

test('finite intersections keep generic inputs and original JS keys without conflating aliases', () => {
  const picker = component('MergedPicker');
  assert.deepEqual(picker.typeParameters, ['T']);
  assert.equal(picker.props[0].kotlin, 'Array<out MergedPickerRow<T>>');
  assert.equal(picker.scopedSlots[0].properties[0].kotlin, 'MergedPickerRow<T>');
  assert.deepEqual(picker.records[0].fields.map(f => [f.name, f.memberName, f.kotlin, f.optional]), [
    ['value', 'value', 'T', false], ['label', 'label', 'String', false], ['disabled', 'disabled', 'Boolean', true],
    ['aria-label', 'ariaLabel2', 'String?', true], ['ariaLabel', 'ariaLabel', 'String', true],
  ]);
});

test('intersections merge shared fields but do not manufacture invalid or open objects', t => {
  const directory = fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'kvue-intersections-'));
  t.after(() => fs.rmSync(directory, { recursive: true, force: true }));
  const declarations = path.join(directory, 'records.d.ts');
  fs.writeFileSync(declarations, `
    type Named = { id: string }
    declare class Instance { field: string }
    export declare const Widget: new () => {
      $props: {
        joined: { label?: string } & { label: string; 'aria-describedby'?: string }
        conflict: Named & { id: number }
        indexed: Named & { [key: string]: unknown }
        instance: Named & Instance
        unsafe: Named & { __proto__: string }
        construct: Named & (new () => Named)
        mixed: Named | { label: string }
      }
      $emit: {}; $slots: {}
    }
  `);
  const widget = analyze({ libraries: [{ module: 'objects', package: 'objects', declarations }] }, nodeModules).components[0];
  const props = Object.fromEntries(widget.props.map(p => [p.name, p.kotlin]));
  const joined = widget.records.find(r => r.kotlin === props.joined);
  assert.deepEqual(joined.fields.map(f => [f.memberName, f.optional]), [['label', false], ['ariaDescribedby', true]]);
  for (const key of ['conflict', 'indexed', 'instance', 'unsafe', 'construct', 'mixed']) assert.equal(props[key], 'Any', key);
});

test('records terminate recursive aliases, keep omission and avoid DOM and listener false positives', t => {
  const directory = fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'kvue-records-'));
  t.after(() => fs.rmSync(directory, { recursive: true, force: true }));
  const declarations = path.join(directory, 'records.d.ts');
  fs.writeFileSync(declarations, `
    interface PointerEvent { custom: boolean }
    type Leaf = { label: string; next?: Leaf; hint?: string | null }
    interface Tree { leaves: readonly Leaf[] }
    export declare const OutputOnly: <T>(p: {}) => {
      __ctx?: { props: {}; emit: (e: "changed", value: T) => void; slots: {} }
    }
    export declare const Widget: new () => {
      $props: { tree: Tree; onCheck?: (e: PointerEvent) => boolean; class?: string; style?: string }
      $emit: {}; $slots: {}; class: string; style: string; focus(): void
    }
  `);
  const result = generate({ libraries: [{ module: 'tree', package: 'trees', declarations }] }, nodeModules, path.join(directory, 'out'));
  const widget = result.components.find(c => c.name === 'Widget');
  assert.deepEqual(result.components.find(c => c.name === 'OutputOnly').typeParameters, []);
  assert.ok(result.diagnostics.some(d => d.component === 'OutputOnly' && d.reason.includes('No typed input')));
  const leaf = widget.records.find(r => r.name === 'WidgetLeaf');
  assert.equal(leaf.fields.find(f => f.name === 'next').kotlin, 'WidgetLeaf');
  const check = widget.props.find(p => p.name === 'onCheck');
  assert.equal(check.listener, false);
  assert.equal(check.kotlin, '(WidgetPointerEvent) -> Boolean');
  assert.deepEqual(widget.exposedProperties, []);
  assert.deepEqual(widget.methods.map(m => m.name), ['focus']);
  const kotlin = fs.readFileSync(path.join(directory, 'out', result.files.find(f => f.endsWith('Widget.kt'))), 'utf8');
  assert.match(kotlin, /hint: .*OptionalProp<String\?>/);
  assert.match(kotlin, /if \(hint is .*Value<\*>\) record\["hint"\] = hint.value/);
});
