#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { createRequire } = require('node:module');
const sourceAnalyzer = require('./source-analysis.cjs');
const { recordRegistry, renderRecords, carriesParameter } = require('./records.cjs');

const GLOBAL_PROPS = new Set(['key', 'ref', 'ref_for', 'ref_key', 'class', 'style']);
const KOTLIN_KEYWORDS = new Set(('as break class continue do else false for fun if in interface is null object package return super this throw true try typealias typeof val var when while').split(' '));
const DOM_TYPES = new Map([
  ['Event', 'org.w3c.dom.events.Event'],
  ['MouseEvent', 'org.w3c.dom.events.MouseEvent'],
  ['KeyboardEvent', 'org.w3c.dom.events.KeyboardEvent'],
  ['FocusEvent', 'org.w3c.dom.events.FocusEvent'],
  ['PointerEvent', 'org.w3c.dom.pointerevents.PointerEvent'],
  ['InputEvent', 'org.w3c.dom.events.InputEvent'],
  ['Element', 'org.w3c.dom.Element'],
  ['HTMLElement', 'org.w3c.dom.HTMLElement'],
  ['HTMLInputElement', 'org.w3c.dom.HTMLInputElement'],
]);

const kotlinString = value => JSON.stringify(String(value)).replace(/\$/g, '\\$');
const kotlinName = value => KOTLIN_KEYWORDS.has(value) ? '`' + value + '`' : value;
const upperFirst = value => value.charAt(0).toUpperCase() + value.slice(1);
const lowerFirst = value => value.charAt(0).toLowerCase() + value.slice(1);
const listenerName = name => 'on' + upperFirst(name);
const callbackName = name => 'on' + name.split(/[-:]/).map(upperFirst).join('');
function nullable(value) {
  let parentheses = 0;
  let generics = 0;
  for (let index = 0; index < value.length; index++) {
    if (value[index] === '(') parentheses++;
    else if (value[index] === ')') parentheses--;
    else if (value[index] === '<') generics++;
    else if (value[index] === '>' && value[index - 1] !== '-') generics--;
    else if (value[index] === '-' && value[index + 1] === '>' && parentheses === 0 && generics === 0) return '(' + value + ')?';
  }
  return value.endsWith('?') ? value : value + '?';
}

function identifier(value, fallback = 'Component') {
  const parts = String(value).split(/[^A-Za-z0-9_]+/).filter(Boolean);
  let name = parts.map((part, index) => index ? upperFirst(part) : part).join('') || fallback;
  if (/^[0-9]/.test(name)) name = fallback + name;
  return name;
}

function selection(library, exported) {
  if (library.exports === '*' || library.exports === undefined) return exported.map(name => [name, null]);
  if (Array.isArray(library.exports)) return library.exports.map(name => [name, null]);
  if (library.exports && typeof library.exports === 'object') return Object.entries(library.exports);
  throw new Error(`Invalid exports selection for ${library.module}`);
}

// Line/column use UTF-16 units like IntelliJ documents. Absolute offsets would drift
// when the IDE normalizes CRLF files to LF, so they are deliberately not serialized.
function declarationLocation(symbol) {
  const declaration = symbol.valueDeclaration || symbol.declarations?.[0];
  if (!declaration) return null;
  const file = declaration.getSourceFile();
  const node = declaration.name || declaration.getFirstToken(file) || declaration;
  const start = node.getStart(file);
  const position = file.getLineAndCharacterOfPosition(start);
  const text = node.getText(file).slice(0, 256);
  return { file: path.resolve(file.fileName).replaceAll('\\', '/'),
    line: position.line + 1, column: position.character + 1, length: text.length, text };
}

function analyze(config, nodeModules, configDirectory = process.cwd(), resolutionInputs) {
  const ts = require(path.join(nodeModules, 'typescript'));
  if (!Array.isArray(config.libraries) || !config.libraries.length) throw new Error('Config must contain a non-empty libraries array.');
  for (const library of config.libraries) {
    if (typeof library.module !== 'string' || !library.module.trim()) throw new Error('Every library requires a module name.');
    if (!/^[A-Za-z_]\w*(\.[A-Za-z_]\w*)*$/.test(library.package || '')) throw new Error(`Invalid Kotlin package for ${library.module}.`);
    if (library.declarations && library.source) throw new Error(`Choose declarations or source for ${library.module}, not both.`);
    for (const field of ['declarations', 'source']) {
      if (library[field] !== undefined && (typeof library[field] !== 'string' || !library[field])) throw new Error(`Invalid ${field} entry for ${library.module}.`);
    }
  }
  const probe = path.join(path.dirname(nodeModules), '__kvue_type_imports__.ts');
  const sourceText = config.libraries.map((library, index) => `import * as Library${index} from ${JSON.stringify(library.module)};`).join('\n');
  const options = {
    target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext,
    moduleResolution: ts.ModuleResolutionKind.Bundler, strict: true, skipLibCheck: true,
    esModuleInterop: true, allowSyntheticDefaultImports: true, noEmit: true, types: [],
    allowJs: true, checkJs: false, maxNodeModuleJsDepth: 10, jsx: ts.JsxEmit.Preserve,
  };
  const host = ts.createCompilerHost(options);
  function resolveModule(name, from) {
    const result = ts.resolveModuleName(name, from, options, host);
    if (resolutionInputs) {
      // A newly added declaration or nearer package can supersede today's
      // successful lookup without changing any file in the current program.
      for (const file of result.failedLookupLocations || []) resolutionInputs.add(file);
      for (const file of result.affectingLocations || []) resolutionInputs.add(file);
      if (result.resolvedModule?.originalPath) resolutionInputs.add(result.resolvedModule.originalPath);
    }
    return result.resolvedModule;
  }
  const overrides = new Map(config.libraries.filter(library => library.declarations || library.source)
    .map(library => [library.module, path.resolve(configDirectory, library.declarations || library.source)]));
  const extensions = [ts.Extension.Dmts, ts.Extension.Dcts, ts.Extension.Dts, ts.Extension.Mts, ts.Extension.Cts,
    ts.Extension.Tsx, ts.Extension.Ts, ts.Extension.Mjs, ts.Extension.Cjs, ts.Extension.Jsx, ts.Extension.Js];
  host.resolveModuleNames = (names, containingFile) => names.map(name => {
    if (overrides.has(name)) {
      const resolvedFileName = overrides.get(name);
      const extension = extensions.find(extension => resolvedFileName.endsWith(extension));
      if (!extension) throw new Error(`Unsupported component analysis entry: ${resolvedFileName}`);
      return { resolvedFileName, extension, isExternalLibraryImport: false };
    }
    const resolved = resolveModule(name, containingFile);
    return resolved || (!name.startsWith('.') && !path.isAbsolute(name)
      ? resolveModule(name, probe) : undefined);
  });
  const originalGetSourceFile = host.getSourceFile.bind(host);
  host.getSourceFile = (name, version, ...rest) => path.resolve(name) === probe
    ? ts.createSourceFile(probe, sourceText, version, true)
    : originalGetSourceFile(name, version, ...rest);
  const program = ts.createProgram([probe], options, host);
  const checker = program.getTypeChecker();
  const source = program.getSourceFile(probe);
  const errors = [...program.getSyntacticDiagnostics(), ...program.getSemanticDiagnostics(source)]
    .filter(diagnostic => diagnostic.category === ts.DiagnosticCategory.Error);
  if (errors.length) throw new Error(ts.formatDiagnosticsWithColorAndContext(errors, {
    getCurrentDirectory: () => process.cwd(), getCanonicalFileName: name => name, getNewLine: () => '\n',
  }));

  const diagnostics = [];
  const components = [];
  const skipped = [];
  const names = new Set();
  const recordNames = new Set();
  let location = {};
  let records, parameters;
  const typeText = type => checker.typeToString(type, source, ts.TypeFormatFlags.NoTruncation).slice(0, 2000);
  const symbolType = symbol => checker.getTypeOfSymbolAtLocation(symbol, symbol.valueDeclaration || symbol.declarations?.[0] || source);
  const propertyType = (type, name) => { const symbol = type.getProperty(name); return symbol && symbolType(symbol); };
  const nonNullable = type => checker.getNonNullableType(type);
  const resolveRuntime = createRequire(path.resolve(configDirectory, '__kvue_navigation__.cjs'));
  const warn = (reason, type, origin = {}) => diagnostics.push({ ...location, ...origin, reason, typescript: typeof type === 'string' ? type : typeText(type) });
  const sourceReader = sourceAnalyzer(ts, checker, warn, program.getSourceFiles());
  function fallback(type, reason, mayBeNull = false) {
    warn(reason, type);
    return { kotlin: mayBeNull ? 'Any?' : 'Any', variadic: false };
  }

  function signatureParameters(signature, start = 0) {
    const parameters = [];
    for (const symbol of signature.parameters.slice(start)) {
      const declaration = symbol.valueDeclaration || symbol.declarations?.[0];
      const type = symbolType(symbol);
      if (declaration?.dotDotDotToken) {
        if (!checker.isTupleType(type)) return { variadic: true, parameters: [] };
        const flags = type.target?.elementFlags || [];
        if (flags.some(flag => flag & (ts.ElementFlags.Rest | ts.ElementFlags.Variadic))) return { variadic: true, parameters: [] };
        checker.getTypeArguments(type).forEach((item, index) => parameters.push({ type: item, optional: !!(flags[index] & ts.ElementFlags.Optional) }));
      } else {
        parameters.push({ type, optional: !!declaration?.questionToken || !!declaration?.initializer || !!(symbol.flags & ts.SymbolFlags.Optional) });
      }
    }
    return { variadic: false, parameters };
  }

  function toKotlin(type, depth = 0, undefinedAsNull = false) {
    if (depth > 7) return fallback(type, 'Type nesting limit; use a JS object for this value.');
    if (type.flags & ts.TypeFlags.Any) return fallback(type, 'Source any has no narrower Kotlin contract.', true);
    if (type.flags & ts.TypeFlags.Unknown) return fallback(type, 'Source unknown requires explicit narrowing.', true);
    if (type.isUnion()) {
      const allowNull = type.types.some(item => item.flags & ts.TypeFlags.Null) ||
        (undefinedAsNull && type.types.some(item => item.flags & ts.TypeFlags.Undefined));
      const members = type.types.filter(item => !(item.flags & (ts.TypeFlags.Null | ts.TypeFlags.Undefined | ts.TypeFlags.Never)));
      if (!members.length) return { kotlin: 'Any?', variadic: false };
      const converted = members.map(item => toKotlin(item, depth + 1, undefinedAsNull));
      const kinds = [...new Set(converted.map(item => item.kotlin))];
      let result = kinds.length === 1 ? converted[0] : fallback(type, 'Heterogeneous union widened to Any.', allowNull);
      // The common Kotlin type does not imply a common literal domain.
      // Keep a single non-null member, otherwise derive the whole domain below.
      if (members.length > 1 && result.domain) {
        const { domain, ...base } = result;
        result = base;
      }
      if (members.every(item => item.flags & (ts.TypeFlags.String | ts.TypeFlags.StringLiteral |
          ts.TypeFlags.Number | ts.TypeFlags.BooleanLike))) {
        const domain = [...new Set(members.map(item => item.flags & ts.TypeFlags.StringLiteral ? '=' + item.value :
          item.flags & ts.TypeFlags.String ? 'string' : item.flags & ts.TypeFlags.Number ? 'number' : 'boolean'))];
        if (domain.length > 1 || domain[0].startsWith('=')) result = { ...result, domain };
      }
      return { ...result, kotlin: allowNull ? nullable(result.kotlin) : result.kotlin };
    }
    if (type.flags & ts.TypeFlags.StringLiteral) return { kotlin: 'String', variadic: false, domain: ['=' + type.value] };
    if (type.flags & (ts.TypeFlags.StringLike | ts.TypeFlags.TemplateLiteral)) return { kotlin: 'String', variadic: false };
    if (type.flags & ts.TypeFlags.NumberLike) return { kotlin: 'Double', variadic: false };
    if (type.flags & ts.TypeFlags.BooleanLike) return { kotlin: 'Boolean', variadic: false };
    if (type.flags & ts.TypeFlags.Void) return { kotlin: 'Unit', variadic: false };
    if (type.flags & (ts.TypeFlags.Null | ts.TypeFlags.Undefined)) return { kotlin: 'Any?', variadic: false };
    if (type.flags & ts.TypeFlags.TypeParameter) {
      const parameter = parameters.get(type);
      if (parameter) return { kotlin: parameter, variadic: false };
      const bound = checker.getBaseConstraintOfType(type);
      if (bound && bound !== type) warn('Generic bound cannot preserve parameter identity. Using the bound only.', type);
      return bound && bound !== type ? toKotlin(bound, depth + 1, undefinedAsNull) : fallback(type, 'Unbound generic parameter widened to Any.', true);
    }
    if (type.isIntersection()) {
      const scalar = type.types.find(item => item.flags & (ts.TypeFlags.StringLike | ts.TypeFlags.NumberLike | ts.TypeFlags.BooleanLike));
      if (scalar) return toKotlin(scalar, depth + 1, undefinedAsNull);
    }
    const symbol = type.getSymbol();
    const domType = domMapping(type);
    if (domType) {
      return { kotlin: domType, variadic: false };
    }
    if (checker.isArrayType(type) || (symbol?.name === 'ReadonlyArray' && type.typeArguments?.length)) {
      const item = checker.getTypeArguments(type)[0];
      const projection = symbol?.name === 'ReadonlyArray' ? 'out ' : '';
      return { kotlin: `Array<${projection}${toKotlin(item, depth + 1, true).kotlin}>`, variadic: false };
    }
    if (checker.isTupleType(type)) return fallback(type, 'Tuple widened to Any; its JS array representation is preserved.');
    const calls = type.getCallSignatures();
    if (calls.length) {
      if (calls.length > 1 || calls[0].typeParameters?.length || calls[0].thisParameter) return fallback(type, 'Overloaded, generic or this-bound callback requires a JS function.');
      const parameters = signatureParameters(calls[0]);
      const returns = toKotlin(checker.getReturnTypeOfSignature(calls[0]), depth + 1, true).kotlin;
      if (parameters.variadic) {
        warn('Rest callback exposed as an argument array with a generated JS adapter.', type);
        return { kotlin: `(Array<Any?>) -> ${returns}`, variadic: true };
      }
      const args = parameters.parameters.map(item => {
        const result = toKotlin(item.type, depth + 1, true).kotlin;
        return item.optional ? nullable(result) : result;
      });
      return { kotlin: `(${args.join(', ')}) -> ${returns}`, variadic: false,
        returnsVoid: !!(checker.getReturnTypeOfSignature(calls[0]).flags & ts.TypeFlags.Void) };
    }
    const record = records.resolve(type, depth, location.member);
    if (record) return { kotlin: record, variadic: false };
    return fallback(type, 'Structural or unsupported type widened to Any; pass the original JS value.');
  }

  function domMapping(type, seen = new Set()) {
    const symbol = type.getSymbol();
    if (seen.has(type) || !symbol?.declarations?.some(d => program.isSourceFileDefaultLibrary(d.getSourceFile()) &&
        path.basename(d.getSourceFile().fileName) === 'lib.dom.d.ts')) return null;
    seen.add(type);
    const known = DOM_TYPES.get(symbol.name);
    if (known) return known;
    if (!symbol.name.endsWith('Event') || !(type.objectFlags & ts.ObjectFlags.Interface)) return null;
    for (const parent of checker.getBaseTypes(type)) {
      const mapped = domMapping(parent, seen);
      if (mapped) {
        if (seen.values().next().value === type) warn('DOM event exposed through its Kotlin parent ' + mapped + '.', type);
        return mapped;
      }
    }
    return null;
  }

  function eventNames(type) {
    if (type.isUnion()) return type.types.flatMap(eventNames);
    return type.flags & ts.TypeFlags.StringLiteral ? [type.value] : [];
  }

  // Vue calls a slot with one props object. Keep known fields on the Kotlin receiver;
  // open/generic JS values stay dynamic rather than inventing a Kotlin object layout.
  function slotModels(slotTypes) {
    const slots = new Map();
    for (const type of slotTypes || []) {
      for (const symbol of type.getProperties()) {
        if (['_', '_ctx', '$stable'].includes(symbol.name)) continue;
        const signatures = nonNullable(symbolType(symbol)).getCallSignatures();
        if (!signatures.length) continue;
        const contracts = slots.get(symbol.name) || [];
        for (const signature of signatures) {
          const parameter = signature.parameters[0];
          const fields = new Map();
          if (parameter) {
            let props = symbolType(parameter);
            if (props.flags & ts.TypeFlags.TypeParameter) props = checker.getBaseConstraintOfType(props) || props;
            const optionalProps = props.isUnion() && props.types.some(item => item.flags & (ts.TypeFlags.Null | ts.TypeFlags.Undefined));
            props = nonNullable(props);
            if ((props.flags & ts.TypeFlags.Object || props.isIntersection() || props.isUnion()) && !checker.isArrayType(props)) {
              for (const field of props.getProperties()) {
                const previous = location;
                location = { ...location, member: 'slot:' + symbol.name + '.' + field.name };
                const fieldType = symbolType(field);
                const converted = toKotlin(fieldType, 0, true);
                let kotlin = fieldType.flags & ts.TypeFlags.Unknown ? 'Any?' :
                  converted.variadic || /^Any\??$/.test(converted.kotlin) ? 'dynamic' : converted.kotlin;
                if (kotlin === 'dynamic') {
                  warn('Slot field cannot be represented precisely; exposed as dynamic.', symbolType(field));
                }
                if (kotlin !== 'dynamic' && (optionalProps || field.flags & ts.SymbolFlags.Optional)) kotlin = nullable(kotlin);
                fields.set(field.name, kotlin);
                location = previous;
              }
            }
          }
          contracts.push(fields);
        }
        slots.set(symbol.name, contracts);
      }
    }
    const scopedSlots = [];
    for (const [name, contracts] of [...slots].sort(([a], [b]) => a.localeCompare(b))) {
      const names = [...new Set(contracts.flatMap(fields => [...fields.keys()]))].sort();
      if (!names.length) continue;
      const used = new Set();
      const properties = names.map(name => {
        let memberName = identifier(name, 'prop');
        while (used.has(memberName)) memberName += 'Prop';
        used.add(memberName);
        const types = contracts.map(fields => fields.get(name)).filter(Boolean);
        let kotlin = new Set(types).size === 1 ? types[0] : 'dynamic';
        if (kotlin !== 'dynamic' && types.length < contracts.length) kotlin = nullable(kotlin);
        return { name, memberName, kotlin };
      });
      scopedSlots.push({ name, properties });
    }
    return { slots: [...slots.keys()].sort(), scopedSlots };
  }

  function eventModels(emitType, rawEmits, sourceEvents) {
    const result = new Map();
    const add = (name, signature, start) => {
      const previousLocation = location;
      location = { ...location, member: `event:${name}` };
      const signatureInfo = signature && signatureParameters(signature, start);
      let variadic = !signatureInfo || signatureInfo.variadic;
      let args = variadic ? ['Array<Any?>'] : signatureInfo.parameters.map(item => {
        const mapped = toKotlin(item.type, 0, true).kotlin;
        return item.optional ? nullable(mapped) : mapped;
      });
      const existing = result.get(name);
      if (existing && JSON.stringify(existing.arguments) !== JSON.stringify(args)) { variadic = true; args = ['Array<Any?>']; }
      if (variadic) warn('Event payload is variadic or overloaded; exposed as an argument array.', name);
      result.set(name, { name, arguments: args, variadic });
      location = previousLocation;
    };
    for (const signature of emitType?.getCallSignatures() || []) {
      const first = signature.parameters[0];
      if (!first) continue;
      for (const name of eventNames(symbolType(first))) add(name, signature, 1);
    }
    if (!result.size && rawEmits) {
      const raw = nonNullable(rawEmits);
      if (checker.isTupleType(raw)) {
        checker.getTypeArguments(raw).flatMap(eventNames).forEach(name => add(name, null, 0));
      } else if (!checker.isArrayType(raw)) {
        for (const symbol of raw.getProperties()) {
          const signatures = nonNullable(symbolType(symbol)).getCallSignatures();
          if (signatures.length) signatures.forEach(signature => add(symbol.name, signature, 0));
          else if (symbolType(symbol).flags & (ts.TypeFlags.Null | ts.TypeFlags.Any | ts.TypeFlags.Unknown)) add(symbol.name, null, 0);
        }
      }
    }
    for (const event of sourceEvents || []) {
      const signatures = event.validator && nonNullable(checker.getTypeAtLocation(event.validator)).getCallSignatures();
      if (signatures?.length) signatures.forEach(signature => add(event.name, signature, 0));
      else if (!result.has(event.name)) add(event.name, null, 0);
    }
    const sourceNames = sourceEvents && new Set(sourceEvents.map(event => event.name));
    return [...result.values()].filter(event => !sourceNames || sourceNames.has(event.name)).sort((a, b) => a.name.localeCompare(b.name));
  }

  function componentShape(type, explicit) {
    const constructors = type.getConstructSignatures();
    // Declaration generators can add $slots through a separate intersected constructor.
    const slotTypes = constructors.map(signature => propertyType(checker.getReturnTypeOfSignature(signature), '$slots')).filter(Boolean);
    for (const signature of constructors) {
      const instance = checker.getReturnTypeOfSignature(signature);
      const props = propertyType(instance, '$props');
      if (props && instance.getProperty('$emit')) return { kind: 'stateful', instance, props,
        emits: propertyType(instance, '$emit'), slotTypes, typeParameters: signature.typeParameters || [] };
    }
    const calls = type.getCallSignatures();
    // Vue language-tools represents generic SFCs as callable declarations whose VNode
    // carries __ctx. They are still stateful runtime components, not functional exports.
    for (const signature of calls) {
      const contextType = propertyType(checker.getReturnTypeOfSignature(signature), '__ctx');
      const context = contextType && nonNullable(contextType);
      const props = context && propertyType(context, 'props');
      const slots = context && propertyType(context, 'slots');
      const emits = context && propertyType(context, 'emit');
      if (props && slots && emits) {
        const exposed = propertyType(context, 'expose')?.getCallSignatures()[0]?.parameters[0];
        return { kind: 'stateful', props, emits, slotTypes: [slots], instance: exposed && symbolType(exposed),
          typeParameters: signature.typeParameters || [] };
      }
    }
    if (calls.length && ((type.getProperty('props') && type.getProperty('emits')) ||
        (explicit && checker.getReturnTypeOfSignature(calls[0]).getProperty('__v_isVNode')))) {
      const first = calls[0].parameters[0];
      const context = calls[0].parameters[1];
      const slots = context && propertyType(nonNullable(symbolType(context)), 'slots');
      return { kind: 'functional', props: first && symbolType(first), rawEmits: propertyType(type, 'emits'), slotTypes: slots ? [slots] : [] };
    }
    const render = propertyType(type, 'render');
    const template = propertyType(type, 'template');
    const setup = propertyType(type, 'setup');
    const setupReturnsRender = setup && nonNullable(setup).getCallSignatures().some(signature => {
      const returned = checker.getReturnTypeOfSignature(signature);
      const resolved = returned.getSymbol()?.name === 'Promise' ? checker.getTypeArguments(returned)[0] : returned;
      return resolved && nonNullable(resolved).getCallSignatures().length > 0;
    });
    if ((render && nonNullable(render).getCallSignatures().length) ||
        (template && (nonNullable(template).flags & ts.TypeFlags.StringLike)) || setupReturnsRender ||
        (explicit && (type.getProperty('extends') || type.getProperty('mixins')))) {
      const props = propertyType(type, 'props');
      if (props) return { kind: 'options', runtimeProps: nonNullable(props), rawEmits: propertyType(type, 'emits') };
      return { kind: 'options', props: null, rawEmits: propertyType(type, 'emits') };
    }
    return null;
  }

  function runtimePropType(type) {
    const configured = propertyType(type, 'type') || type;
    const calls = nonNullable(configured).getCallSignatures();
    // String/Number/Boolean constructors describe boxed instances when called
    // with new; Vue expects their primitive values. Date, in contrast, is an object.
    const primitive = /^(String|Number|Boolean)Constructor$/.test(configured.getSymbol()?.name || '');
    if (primitive && calls.length === 1) return checker.getReturnTypeOfSignature(calls[0]);
    const constructors = nonNullable(configured).getConstructSignatures();
    const concrete = constructors.filter(signature => !signature.typeParameters?.length);
    const returned = concrete.map(signature => checker.getReturnTypeOfSignature(signature));
    if (returned.length && returned.every(type => type === returned[0])) return returned[0];
    if (!constructors.length && calls.length === 1) return checker.getReturnTypeOfSignature(calls[0]);
    return null;
  }

  function exposedModels(shape, sourceInfo, props, memberNames, listeners) {
    const methods = [], exposedProperties = [];
    if ((sourceInfo?.kind || shape.kind) === 'functional') return { methods, exposedProperties };
    const excluded = new Set([...props.map(prop => prop.name), ...listeners,
      ...[...GLOBAL_PROPS].filter(name => shape.props?.getProperty(name))]);
    const reserved = new Set(['asDynamic', 'rawInstance', 'invokeExposed', 'readExposed', 'writeExposed', 'equals', 'hashCode', 'toString']);
    const entries = sourceInfo ? sourceInfo.exposed || [] :
      shape.instance?.getProperties().filter(member => !member.name.startsWith('$') && !member.name.startsWith('_') &&
        !member.name.startsWith('onVnode') && !excluded.has(member.name))
        .map(symbol => ({ name: symbol.name, symbol })) || [];
    for (const entry of entries) {
      location = { ...location, member: 'expose:' + entry.name };
      let type = entry.symbol ? symbolType(entry.symbol) : checker.getTypeAtLocation(entry.node);
      // A source expose({ ref }) is read through Vue's shallow-unwrapping public proxy.
      if (sourceInfo && /^(Ref|ShallowRef|ComputedRef|WritableComputedRef)$/.test(type.getSymbol()?.name || '') && type.getProperty('value')) {
        type = symbolType(type.getProperty('value'));
      }
      let memberName = identifier(entry.name, 'exposed');
      while (reserved.has(memberName) || memberNames.has(memberName)) memberName += 'Exposed';
      reserved.add(memberName);
      memberNames.add(memberName);
      const calls = nonNullable(type).getCallSignatures();
      if (calls.length) {
        const info = calls.length === 1 && !calls[0].typeParameters?.length && signatureParameters(calls[0]);
        const variadic = !info || info.variadic;
        if (variadic) warn('Overloaded, generic or rest exposed method widened to an argument array.', type);
        const parameters = variadic ? [{ name: 'arguments', kotlin: 'Array<Any?>', optional: false }] :
          info.parameters.map((parameter, index) => ({
            name: 'arg' + index, kotlin: toKotlin(parameter.type, 0, true).kotlin, optional: parameter.optional,
          }));
        const returns = calls.length === 1 && !calls[0].typeParameters?.length
          ? toKotlin(checker.getReturnTypeOfSignature(calls[0]), 0, false).kotlin : 'Any?';
        methods.push({ name: entry.name, memberName, parameters, returns, variadic });
      } else {
        // Read-only is safe even when declarations do not describe the public proxy's setter.
        exposedProperties.push({ name: entry.name, memberName, kotlin: toKotlin(type, 0, true).kotlin, mutable: false });
      }
    }
    return { methods, exposedProperties };
  }

  function sourcePropModel(prop, typed, depth = 0) {
    const constructor = prop.constructor;
    if (depth > 20) return { ...fallback(constructor?.getText() || 'unknown', 'Runtime constructor nesting limit; possible circular reference.', true), typescript: 'unknown' };
    const choices = constructor && sourceReader.arrayItems(constructor);
    if (choices) {
      if (!choices.complete) return { ...fallback(constructor.getText(), 'Runtime constructor array is incomplete; no narrower value type can be guaranteed.', true), typescript: 'unknown' };
      const allowNull = choices.items.some(node => sourceReader.resolve(node)?.kind === ts.SyntaxKind.NullKeyword);
      const values = choices.items.filter(node => sourceReader.resolve(node)?.kind !== ts.SyntaxKind.NullKeyword)
        .map(node => sourcePropModel({ constructor: node }, null, depth + 1));
      const kinds = [...new Set(values.map(value => value.kotlin))];
      const kotlin = !kinds.length ? 'Any?' : kinds.length === 1 ? kinds[0] : 'Any';
      if (kinds.length > 1) warn('Heterogeneous runtime constructor array widened to Any.', constructor.getText());
      return { kotlin: allowNull ? nullable(kotlin) : kotlin, variadic: kinds.length === 1 && values.every(value => value.variadic),
        typescript: values.map(value => value.typescript).concat(allowNull ? ['null'] : []).join(' | ') || 'unknown' };
    }
    if (constructor && !sourceReader.resolve(constructor)) return { ...fallback(constructor.getText(), 'Runtime constructor cannot be resolved statically.', true), typescript: 'unknown' };
    // Public instance / JSDoc types carry details that a runtime Object or Function
    // constructor cannot express. Literal required flags still come from the AST.
    const publicType = typed && symbolType(typed);
    const usablePublicType = publicType && !(nonNullable(publicType).flags & (ts.TypeFlags.Any | ts.TypeFlags.Unknown | ts.TypeFlags.Never));
    const runtimeType = constructor && runtimePropType(checker.getTypeAtLocation(constructor));
    const actual = usablePublicType ? publicType : runtimeType;
    if (actual) return { ...toKotlin(actual), typescript: typeText(actual) };
    const typescript = constructor?.getText() || 'unknown';
    return { ...fallback(typescript, 'Runtime prop has no precise value type; add JSDoc or declarations to narrow it.', true), typescript };
  }

  source.statements.forEach((statement, index) => {
    const library = config.libraries[index];
    const moduleSymbol = checker.getSymbolAtLocation(statement.moduleSpecifier);
    if (!moduleSymbol) throw new Error(`Cannot resolve declarations or source for ${library.module}.`);
    const exported = new Map(checker.getExportsOfModule(moduleSymbol).map(symbol => [symbol.name, symbol]));
    // Resolution only: importing component library code here would execute arbitrary application code.
    let moduleSource = null;
    try { moduleSource = resolveRuntime.resolve(library.module, { paths: [configDirectory, nodeModules] }).replaceAll('\\', '/'); }
    catch { /* Import-only packages may not have a require entry; their analyzed source remains a fallback. */ }
    if (moduleSource && path.isAbsolute(moduleSource)) resolutionInputs?.add(moduleSource);
    const exportEquals = moduleSymbol.exports?.get('export=');
    if (exportEquals) exported.set('export=', exportEquals);
    const explicit = library.exports !== '*' && library.exports !== undefined;
    const selected = selection(library, [...exported.keys()].sort());
    const componentName = (exportName, rename) => identifier(rename ||
      (['default', 'export='].includes(exportName) ? upperFirst(identifier(library.module.split('/').pop())) : exportName));
    for (const [exportName, rename] of selected) {
      const name = componentName(exportName, rename);
      for (const suffix of ['', 'Vue', 'Node', 'Instance']) recordNames.add(library.package + '.' + name + suffix);
    }
    for (const [exportName, rename] of selected) {
      const exportedSymbol = exported.get(exportName);
      if (!exportedSymbol) throw new Error(`Export '${exportName}' is missing from ${library.module}.`);
      const symbol = exportedSymbol.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(exportedSymbol) : exportedSymbol;
      if (!(symbol.flags & ts.SymbolFlags.Value)) { if (explicit) throw new Error(`${library.module}:${exportName} is a type-only export.`); continue; }
      location = { module: library.module, component: exportName };
      const type = symbolType(symbol);
      let shape = componentShape(type, explicit);
      const sourceInfo = sourceReader.inspect(symbol, type, shape);
      if (sourceInfo && !shape) {
        const first = sourceInfo.kind === 'functional' && type.getCallSignatures()[0]?.parameters[0];
        shape = { kind: sourceInfo.kind, props: first ? symbolType(first) : null };
      }
      if (!shape) {
        if (explicit) throw new Error(`${library.module}:${exportName} is not a recognized Vue component declaration.`);
        skipped.push({ module: library.module, exportName, reason: 'Not a recognized Vue public-instance, functional-component or statically readable options export.' });
        continue;
      }
      const name = componentName(exportName, rename);
      const qualifiedName = library.package + '.' + name;
      if (names.has(qualifiedName)) throw new Error(`Duplicate generated component name: ${qualifiedName}`);
      names.add(qualifiedName);
      location = { module: library.module, component: exportName };
      parameters = new Map();
      const declaredParameters = shape.typeParameters || [];
      const nonNullableParameters = [];
      for (const parameter of declaredParameters) {
        const declaration = parameter.symbol?.declarations?.[0];
        // Under strict null checks TS {} means precisely a non-null value.
        const nonNullable = declaration?.constraint && ts.isTypeLiteralNode(declaration.constraint) &&
          declaration.constraint.members.length === 0;
        if ((declaration?.constraint && !nonNullable) || declaration?.default || !/^[A-Z]\w*$/.test(parameter.symbol?.name) ||
            ['Any', 'Double', 'Boolean', 'String', 'Unit', 'Array', name].includes(parameter.symbol?.name)) {
          warn('Generic constraint or default requires specialization. The parameter is not exported.', declaration?.getText() || typeText(parameter));
          continue;
        }
        const inputs = shape.props?.getProperties() || [];
        if (!inputs.some(prop => !GLOBAL_PROPS.has(prop.name) && !prop.name.startsWith('onVnode') &&
            carriesParameter(symbolType(prop), parameter, { ts, checker, program, fieldType: symbolType }))) {
          warn('No typed input can establish this output parameter.', parameter);
          continue;
        }
        parameters.set(parameter, parameter.symbol.name);
        if (nonNullable) nonNullableParameters.push(parameter.symbol.name);
      }
      records = recordRegistry({ ts, checker, program, name, parameters, warn, toKotlin, identifier,
        fieldType: symbolType, typeText, names: recordNames, packageName: library.package });
      const events = eventModels(shape.emits, shape.rawEmits, sourceInfo?.events);
      const listeners = new Set(events.flatMap(event => [listenerName(event.name), callbackName(event.name)]));
      const reserved = new Set(['key', 'content', ...events.map(event => callbackName(event.name))]);
      const props = [];
      const runtime = !!shape.runtimeProps;
      const propSource = shape.props || shape.runtimeProps;
      const sourceProps = sourceInfo?.props;
      const typedProps = new Map(shape.props?.getProperties().map(prop => [prop.name, prop]) || []);
      for (const prop of sourceProps || propSource?.getProperties() || []) {
        if (GLOBAL_PROPS.has(prop.name) || prop.name.startsWith('onVnode') || listeners.has(prop.name)) continue;
        location = { module: library.module, component: exportName, member: `prop:${prop.name}` };
        const declared = sourceProps ? null : symbolType(prop);
        const actualType = declared && (runtime ? runtimePropType(declared) : declared);
        const mapped = sourceProps ? sourcePropModel(prop, typedProps.get(prop.name)) :
          actualType ? toKotlin(actualType) : fallback(declared, 'Runtime prop constructor has no concrete value type.', true);
        let memberName = identifier(prop.name, 'prop');
        while (reserved.has(memberName)) memberName += 'Prop';
        reserved.add(memberName);
        const listener = /^on[A-Z]/.test(prop.name) && mapped.returnsVoid === true && !mapped.kotlin.endsWith('?');
        props.push({ name: prop.name, memberName, kotlin: mapped.kotlin, variadic: mapped.variadic,
          listener, domain: mapped.domain,
          required: sourceProps ? prop.required || (sourceInfo.kind === 'functional' && typedProps.has(prop.name) && !(typedProps.get(prop.name).flags & ts.SymbolFlags.Optional)) :
            runtime ? (propertyType(declared, 'required') && typeText(propertyType(declared, 'required')) === 'true') || false : !(prop.flags & ts.SymbolFlags.Optional),
          typescript: mapped.typescript || typeText(actualType || declared),
        });
      }
      const memberNames = new Set(props.map(prop => prop.memberName));
      for (const event of events) {
        let memberName = 'emit' + upperFirst(identifier(event.name, 'event'));
        while (memberNames.has(memberName)) memberName += 'Event';
        memberNames.add(memberName);
        event.memberName = memberName;
      }
      const slots = slotModels(shape.slotTypes);
      const typeParameters = [...parameters.values()];
      // The generated reference is parameterized by the same T as the node.
      const exposed = exposedModels(shape, sourceInfo, props, memberNames, listeners);
      parameters.clear();
      components.push({ module: library.module, package: library.package, name, exportName, kind: sourceInfo?.kind || shape.kind,
        analysis: sourceInfo ? 'source' : 'declaration', source: sourceInfo?.file || symbol.declarations?.[0]?.getSourceFile().fileName,
        navigation: declarationLocation(symbol), moduleSource,
        props: props.sort((a, b) => a.name.localeCompare(b.name)), events,
        ...exposed,
        ...slots, typeParameters, nonNullableParameters, records: records.list,
      });
    }
  });
  const grouped = new Map();
  for (const { module, component, member, reason } of diagnostics) {
    const key = JSON.stringify([module, component, member, reason]);
    if (!grouped.has(key)) grouped.set(key, { module, component, member, reason, count: 0 });
    grouped.get(key).count++;
  }
  return { schemaVersion: 2, typescriptVersion: ts.version, components, diagnostics, diagnosticSummary: [...grouped.values()], skipped,
    declarations: program.getSourceFiles().filter(file => file.isDeclarationFile).map(file => file.fileName).sort(),
    sources: program.getSourceFiles().filter(file => !file.isDeclarationFile && file !== source).map(file => file.fileName).sort(),
  };
}

function renderSchema(component) {
  const generics = component.typeParameters?.length ? '<' + component.typeParameters.map(name =>
    component.nonNullableParameters?.includes(name) ? name + ' : Any' : name).join(', ') + '>' : '';
  const lines = ['// Generated by KVUE TypeScript importer. Do not edit.', `package ${component.package.split('.').map(kotlinName).join('.')}`, '',
    'import com.IceCreamQAQ.KVUE.annotation.JsComponent', 'import com.IceCreamQAQ.KVUE.annotation.Prop', 'import com.IceCreamQAQ.KVUE.annotation.Emit',
    'import com.IceCreamQAQ.KVUE.annotation.Expose', 'import com.IceCreamQAQ.KVUE.annotation.JsOptional', 'import com.IceCreamQAQ.KVUE.annotation.SlotNames',
    'import com.IceCreamQAQ.KVUE.annotation.Slot', 'import com.IceCreamQAQ.KVUE.annotation.SlotProp', '',
    `@JsComponent(module = ${kotlinString(component.module)}, exportName = ${kotlinString(component.exportName)}, hasInstance = ${component.kind !== 'functional'})`,
    `interface ${kotlinName(component.name)}${generics} {`,
  ];
  if (component.slots?.length) lines.splice(lines.length - 1, 0,
    `@SlotNames(${component.slots.map(kotlinString).join(', ')})`);
  for (const prop of component.props) {
    lines.push(`    /** TypeScript: ${prop.typescript.replaceAll('*/', '* /').replaceAll('/*', '/ *').replace(/[\r\n]/g, ' ')} */`,
      `    @Prop(required = ${prop.required}, name = ${kotlinString(prop.name)}, variadic = ${prop.variadic}` +
      (prop.listener ? ', listener = true' : '') + (prop.domain ? ', domain = [' + prop.domain.map(kotlinString).join(', ') + ']' : '') + ')',
      `    val ${kotlinName(prop.memberName)}: ${prop.kotlin}`, '');
  }
  for (const event of component.events) {
    lines.push(`    @Emit(name = ${kotlinString(event.name)}, variadic = ${event.variadic})`,
      `    val ${kotlinName(event.memberName)}: (${event.arguments.join(', ')}) -> Unit`, '');
  }
  for (const method of component.methods || []) {
    lines.push(`    @Expose(name = ${kotlinString(method.name)}, variadic = ${method.variadic})`,
      `    fun ${kotlinName(method.memberName)}(${method.parameters.map(parameter =>
        (parameter.optional ? '@JsOptional ' : '') + kotlinName(parameter.name) + ': ' + parameter.kotlin).join(', ')}): ${method.returns}`, '');
  }
  for (const property of component.exposedProperties || []) {
    lines.push(`    @Expose(name = ${kotlinString(property.name)})`,
      `    val ${kotlinName(property.memberName)}: ${property.kotlin}`, '');
  }
  (component.scopedSlots || []).forEach((slot, index) => {
    lines.push('    @Slot(' + kotlinString(slot.name) + ')', '    interface Slot' + index + generics + ' {');
    for (const field of slot.properties) {
      lines.push('        @SlotProp(' + kotlinString(field.name) + ')',
        '        val ' + kotlinName(field.memberName) + ': ' + field.kotlin);
    }
    lines.push('    }', '');
  });
  lines.push('}', '');
  renderRecords(component.records || [], lines, { kotlinName, kotlinString, nullable });
  return lines.join('\n');
}

function generate(config, nodeModules, outputDirectory, configDirectory = process.cwd()) {
  const inputs = new Set();
  const report = analyze(config, path.resolve(nodeModules), configDirectory, inputs);
  if (!report.components.length) throw new Error('No Vue component declarations were found in the selected libraries.');
  const output = path.resolve(outputDirectory);
  fs.mkdirSync(output, { recursive: true });
  const manifestPath = path.join(output, 'report.json');
  const previous = fs.existsSync(manifestPath) ? JSON.parse(fs.readFileSync(manifestPath, 'utf8')).files || [] : [];
  const files = [];
  for (const component of report.components) {
    const relative = path.join('kotlin', ...component.package.split('.'), component.name + '.kt');
    const target = path.join(output, relative);
    const content = renderSchema(component);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    if (!fs.existsSync(target) || fs.readFileSync(target, 'utf8') !== content) fs.writeFileSync(target, content);
    files.push(relative);
  }
  for (const stale of previous.filter(file => !files.includes(file))) {
    const target = path.resolve(output, stale);
    if (!target.startsWith(output + path.sep) || !target.endsWith('.kt')) throw new Error(`Unsafe generated file path: ${stale}`);
    if (fs.existsSync(target)) {
      if (!fs.readFileSync(target, 'utf8').startsWith('// Generated by KVUE TypeScript importer.')) throw new Error(`Refusing to remove a non-generated file: ${target}`);
      fs.unlinkSync(target);
    }
  }
  report.files = files;
  // Keep the build dependency list separate from the public report and IDE analysis.
  for (const file of [...report.sources, ...report.declarations]) inputs.add(file);
  fs.writeFileSync(path.join(output, 'inputs.json'), JSON.stringify([...inputs].sort()) + '\n');
  fs.writeFileSync(manifestPath, JSON.stringify(report, null, 2) + '\n');
  return report;
}

module.exports = { analyze, generate, renderSchema };

if (require.main === module) {
  try {
    const args = process.argv.slice(2);
    const option = name => { const index = args.indexOf(name); if (index < 0 || !args[index + 1]) throw new Error(`Missing ${name}`); return args[index + 1]; };
    const configFile = path.resolve(option('--config'));
    const config = JSON.parse(fs.readFileSync(configFile, 'utf8'));
    if (args.includes('--analyze')) {
      const report = analyze(config, path.resolve(option('--node-modules')), path.dirname(configFile));
      console.log(JSON.stringify({ ...report, schemas: report.components.map(component => ({
        package: component.package, name: component.name, text: renderSchema(component),
      })) }));
    } else {
      const report = generate(config, option('--node-modules'), option('--out'), path.dirname(configFile));
      console.log(`KVUE: generated ${report.components.length} components, ${report.components.reduce((count, component) => count + component.props.length, 0)} props and ${report.components.reduce((count, component) => count + component.events.length, 0)} events.`);
      console.log(`KVUE: ${report.diagnostics.length} type conversion notes; ${report.skipped.length} non-component exports skipped. See ${path.resolve(option('--out'), 'report.json')}.`);
    }
  } catch (error) {
    console.error(`KVUE TypeScript importer: ${error.stack || error.message}`);
    process.exitCode = 1;
  }
}
