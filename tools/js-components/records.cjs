'use strict';

// Ask the checker for the *merged* fields, but check provenance on every
// constituent: an intersection need not have a symbol of its own.
function recordFields(type, { ts, checker, program, fieldType }) {
  const parts = type.isIntersection() ? type.types : [type];
  for (const part of parts) {
    if (!(part.flags & ts.TypeFlags.Object)) return null;
    const symbol = part.getSymbol();
    if (!symbol?.declarations?.length || symbol.flags & ts.SymbolFlags.Class ||
        symbol.declarations.some(d => program.isSourceFileDefaultLibrary(d.getSourceFile()) ||
          /\/node_modules\/(?:@vue\/|vue\/)/.test(d.getSourceFile().fileName.replaceAll('\\', '/'))) ||
        part.getCallSignatures().length || part.getConstructSignatures().length ||
        checker.getIndexInfosOfType(part).length) return null;
  }
  const fields = type.getProperties();
  if (!fields.length || fields.some(f => !(f.flags & ts.SymbolFlags.Property) ||
      !/^[A-Za-z_]\w*(?:-\w+)*$/.test(f.name) || /^_+$/.test(f.name) || f.name === '__proto__' ||
      fieldType(f).flags & ts.TypeFlags.Never)) return null;
  return fields;
}

// Follow input data and getter results. A callback parameter or slot by itself cannot
// establish an output type. The checker Type object distinguishes shadowed T declarations.
function carriesParameter(type, parameter, context, seen = new Set(), depth = 0) {
  const { ts, checker, fieldType, record } = context;
  if (type === parameter) return true;
  if (depth > 6 || seen.has(type)) return false;
  seen.add(type);
  const carries = item => carriesParameter(item, parameter, context, seen, depth + 1);
  if (type.isUnion()) {
    const nonNull = type.types.filter(t => !(t.flags & (ts.TypeFlags.Undefined | ts.TypeFlags.Null)));
    return (record || nonNull.length === 1) && nonNull.some(carries);
  }
  if (!(type.flags & ts.TypeFlags.Object) && !type.isIntersection()) return false;
  if (checker.isArrayType(type)) return carries(checker.getTypeArguments(type)[0]);
  const calls = type.getCallSignatures();
  if (calls.length) return calls.length === 1 && !calls[0].typeParameters?.length &&
    (carries(checker.getReturnTypeOfSignature(calls[0])) || (record && calls[0].parameters.some(p => carries(fieldType(p)))));
  const fields = recordFields(type, context);
  return !!fields && fields.length <= 32 && fields.some(field => carries(fieldType(field)));
}

// A checker Type identifies an instantiation, including aliased and recursive references.
// Keep the cache local to one component so unrelated type parameters never alias by name.
function recordRegistry({ ts, checker, program, name, parameters, warn, toKotlin, identifier, fieldType, typeText, names, packageName }) {
  const list = [];
  const byType = new Map();
  const resolve = (type, depth, member) => {
    if (!member || member.startsWith('expose:')) return null;
    if (byType.has(type)) return byType.get(type);
    const fields = recordFields(type, { ts, checker, program, fieldType });
    if (!fields) return null;
    if (fields.length > 32 || list.length >= 24 || depth > 5) {
      warn('Record expansion limit reached. Pass the original JS object.', type);
      return null;
    }
    let label = type.aliasSymbol?.name || type.getSymbol()?.name;
    if (!label || label.startsWith('__')) label = member.split(/[.:]/).pop();
    label = identifier(label, 'Record');
    let classifier = name + label.charAt(0).toUpperCase() + label.slice(1);
    const base = classifier;
    let suffix = 2;
    while (names.has(packageName + '.' + classifier) || ['Vue', 'Node', 'Instance'].includes(classifier.slice(name.length))) {
      classifier = base + suffix++;
    }
    names.add(packageName + '.' + classifier);
    const args = [...parameters].filter(([parameter]) => carriesParameter(type, parameter, { ts, checker, program, fieldType, record: true }))
      .map(([, label]) => label);
    const kotlin = classifier + (args.length ? '<' + args.join(', ') + '>' : '');
    const record = { name: classifier, kotlin, typeParameters: args, typescript: typeText(type), fields: [] };
    byType.set(type, kotlin);
    list.push(record);
    // Reserve existing member names first, independent of declaration order.
    const members = new Set(fields.map(field => field.name));
    for (const field of fields) {
      const base = identifier(field.name);
      let memberName = base;
      if (base !== field.name) {
        let suffix = 2;
        while (members.has(memberName)) memberName = base + suffix++;
        members.add(memberName);
      }
      const actual = fieldType(field);
      const mapped = toKotlin(actual, depth + 1, false);
      // A rest callback requires an adapter, which a raw external property cannot install.
      if (mapped.variadic) warn('Rest callback inside a record needs an explicit JS function.', actual);
      record.fields.push({ name: field.name, memberName, optional: !!(field.flags & ts.SymbolFlags.Optional),
        kotlin: mapped.variadic ? 'Any?' : mapped.kotlin, domain: mapped.domain, typescript: typeText(actual) });
    }
    return kotlin;
  };
  return { list, resolve };
}

function renderRecords(records, lines, { kotlinName, kotlinString, nullable }) {
  const runtime = 'com.IceCreamQAQ.KVUE';
  for (const record of records) {
    const needsWrapper = field => nullable(field.kotlin) === field.kotlin || record.typeParameters.includes(field.kotlin);
    const params = record.typeParameters.length ? '<' + record.typeParameters.join(', ') + '> ' : '';
    lines.push('external interface ' + record.kotlin + ' {');
    for (const field of record.fields) {
      if (field.name !== field.memberName) lines.push('    @kotlin.js.JsName(' + kotlinString(field.name) + ')');
      lines.push('    val ' + kotlinName(field.memberName) + ': ' + (field.optional ? nullable(field.kotlin) : field.kotlin));
    }
    lines.push('}', '', 'fun ' + params + record.name + '(');
    for (const field of record.fields) {
      const type = !field.optional ? field.kotlin :
        needsWrapper(field)
          ? runtime + '.OptionalProp<' + field.kotlin + '> = ' + runtime + '.OptionalProp.Omitted'
          : nullable(field.kotlin) + ' = null';
      if (field.domain) lines.push('    @' + runtime + '.annotation.JsDomain(' + field.domain.map(kotlinString).join(', ') + ')');
      lines.push('    ' + kotlinName(field.memberName) + ': ' + type + ',');
    }
    let result = 'record';
    while (record.fields.some(field => field.memberName === result)) result += '_';
    lines.push('): ' + record.kotlin + ' {', '    val ' + result + ': dynamic = kotlin.js.js("({})")');
    for (const field of record.fields) {
      const arg = kotlinName(field.memberName);
      const assignment = result + '[' + kotlinString(field.name) + '] = ' + arg;
      if (!field.optional) lines.push('    ' + assignment);
      else if (needsWrapper(field)) {
        lines.push('    if (' + arg + ' is ' + runtime + '.OptionalProp.Value<*>) ' + assignment + '.value');
      } else lines.push('    if (' + arg + ' != null) ' + assignment);
    }
    lines.push('    return ' + result, '}', '');
  }
}

module.exports = { recordRegistry, renderRecords, carriesParameter };
