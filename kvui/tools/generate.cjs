// Maintainer-only generator. Consumers compile the checked-in Kotlin declarations directly.
const fs = require('node:fs');
const path = require('node:path');

const output = path.resolve(__dirname, '../src/main/kotlin/com/IceCreamQAQ/KVUE/kvui/Html.kt');
const tags = `a abbr address area article aside audio b base bdi bdo blockquote body br button
canvas caption cite code col colgroup data datalist dd del details dfn dialog div dl dt em embed
fieldset figcaption figure footer form h1 h2 h3 h4 h5 h6 head header hgroup hr html i iframe img
input ins kbd label legend li link main map mark menu meta meter nav noscript object ol optgroup
option output p picture pre progress q rp rt ruby s samp script search section select small source
span strong style sub summary sup table tbody td template textarea tfoot th thead time title tr track
u ul var video wbr`.split(/\s+/);
const voidTags = new Set('area base br col embed hr img input link meta source track wbr'.split(' '));
const modelTags = new Set(['input', 'textarea', 'select']);
// Only tags whose usual content can be plain text get a String overload.
const textTags = new Set(`a abbr address b bdi bdo blockquote button caption cite code data dd del dfn div dt
em figcaption h1 h2 h3 h4 h5 h6 i ins kbd label legend li mark option output p pre q rp rt ruby s samp
small span strong sub summary sup td th time title u var`.split(/\s+/));
for (const tag of textTags) {
  if (!tags.includes(tag) || voidTags.has(tag) || modelTags.has(tag)) throw new Error(`Invalid text tag: ${tag}`);
}
const prop = (name, type = 'String', wire = name.toLowerCase()) => ({ name, type, wire });
const stringProps = (...names) => names.map(name => prop(name));
const booleanProps = (...names) => names.map(name => prop(name, 'Boolean'));
const intProps = (...names) => names.map(name => prop(name, 'Int'));
const event = (name, type = 'Event') => prop(name, `((${type}) -> Unit)`, name);
const id = prop('id');
const attributes = { name: 'attributes', type: 'Map<String, Any?>', defaultValue: 'emptyMap()', wire: '' };
const key = prop('key', 'Any');
const common = [
  id, prop('className', 'String', 'class'), prop('style'), prop('title'), prop('hidden', 'Boolean'),
  prop('role'), prop('tabIndex', 'Int', 'tabindex'), event('onClick', 'MouseEvent'),
  event('onKeyDown', 'KeyboardEvent'), event('onKeyUp', 'KeyboardEvent'), event('onFocus', 'FocusEvent'), event('onBlur', 'FocusEvent'),
];
const extras = {
  a: stringProps('href', 'target', 'rel', 'download', 'hrefLang', 'type'),
  area: [...stringProps('alt', 'coords', 'shape', 'href', 'target', 'rel', 'download')],
  audio: [...stringProps('src', 'preload', 'crossOrigin'), ...booleanProps('controls', 'autoPlay', 'loop', 'muted'), event('onPlay'), event('onPause'), event('onEnded')],
  base: stringProps('href', 'target'),
  blockquote: stringProps('cite'),
  button: [...stringProps('type', 'name', 'value', 'form'), ...booleanProps('disabled', 'autoFocus')],
  canvas: intProps('width', 'height'),
  col: intProps('span'),
  colgroup: intProps('span'),
  data: [prop('value', 'Any')],
  del: stringProps('cite', 'dateTime'),
  details: [prop('open', 'Boolean'), prop('name'), event('onToggle')],
  dialog: [prop('open', 'Boolean'), event('onClose'), event('onCancel')],
  embed: [...stringProps('src', 'type'), ...intProps('width', 'height')],
  fieldset: [...booleanProps('disabled'), ...stringProps('name', 'form')],
  form: [...stringProps('action', 'method', 'encType', 'target', 'autoComplete', 'name'), ...booleanProps('noValidate'), event('onSubmit'), event('onReset')],
  html: stringProps('lang', 'dir'),
  iframe: [...stringProps('src', 'srcDoc', 'name', 'sandbox', 'allow', 'loading', 'referrerPolicy'), ...booleanProps('allowFullscreen'), ...intProps('width', 'height'), event('onLoad')],
  img: [...stringProps('src', 'alt', 'srcSet', 'sizes', 'loading', 'decoding', 'crossOrigin', 'referrerPolicy'), ...intProps('width', 'height'), event('onLoad'), event('onError')],
  input: [
    ...stringProps('type', 'name'), prop('value', 'Any'), ...booleanProps('checked', 'disabled', 'readOnly', 'required', 'multiple', 'autoFocus'),
    ...stringProps('placeholder', 'autoComplete', 'accept', 'min', 'max', 'step', 'pattern', 'inputMode', 'list', 'form'),
    ...intProps('minLength', 'maxLength', 'size'), event('onInput'), event('onChange'),
  ],
  ins: stringProps('cite', 'dateTime'),
  label: [prop('htmlFor', 'String', 'for')],
  li: intProps('value'),
  link: stringProps('href', 'rel', 'type', 'media', 'sizes', 'crossOrigin', 'integrity'),
  map: stringProps('name'),
  meta: [...stringProps('name', 'content', 'charset'), prop('httpEquiv', 'String', 'http-equiv')],
  meter: ['value', 'min', 'max', 'low', 'high', 'optimum'].map(name => prop(name, 'Double')),
  object: [...stringProps('data', 'type', 'name', 'form'), ...intProps('width', 'height')],
  ol: [prop('start', 'Int'), prop('reversed', 'Boolean'), prop('type')],
  optgroup: [prop('label'), prop('disabled', 'Boolean')],
  option: [prop('value', 'Any'), prop('label'), ...booleanProps('disabled', 'selected')],
  output: [prop('htmlFor', 'String', 'for'), ...stringProps('name', 'form')],
  progress: [prop('value', 'Double'), prop('max', 'Double')],
  q: stringProps('cite'),
  script: [...stringProps('src', 'type', 'crossOrigin', 'integrity', 'nonce'), ...booleanProps('async', 'defer', 'noModule')],
  select: [...stringProps('name', 'form'), ...booleanProps('disabled', 'required', 'multiple', 'autoFocus'), prop('size', 'Int'), event('onInput'), event('onChange')],
  source: [...stringProps('src', 'type', 'srcSet', 'sizes', 'media'), ...intProps('width', 'height')],
  style: stringProps('media', 'nonce'),
  td: [...intProps('colSpan', 'rowSpan'), prop('headers')],
  textarea: [...stringProps('name', 'value', 'placeholder', 'autoComplete', 'wrap', 'form'), ...booleanProps('disabled', 'readOnly', 'required', 'autoFocus'), ...intProps('rows', 'cols', 'minLength', 'maxLength'), event('onInput'), event('onChange')],
  th: [...intProps('colSpan', 'rowSpan'), ...stringProps('headers', 'scope', 'abbr')],
  time: stringProps('dateTime'),
  track: [...stringProps('src', 'kind', 'srcLang', 'label'), prop('defaultTrack', 'Boolean', 'default')],
  video: [...stringProps('src', 'poster', 'preload', 'crossOrigin'), ...booleanProps('controls', 'autoPlay', 'loop', 'muted', 'playsInline'), ...intProps('width', 'height'), event('onPlay'), event('onPause'), event('onEnded')],
};

function writeProperty({ name, wire }) {
  return `    if (${name} != null) property("${wire}", ${name})`;
}

function declaration(tag, text = false) {
  const hasContent = !voidTags.has(tag) && tag !== 'textarea';
  const props = [...common, ...(extras[tag] || [])];
  const names = props.map(p => p.name);
  if (new Set(names).size !== names.length) throw new Error(`Duplicate parameter in ${tag}`);
  // The block overload must not interpret a leading String as id. End the
  // text overload with id rather than key: Any? (which can accept a lambda).
  const ordered = textTags.has(tag)
    ? [attributes, ...props.filter(p => p !== id), key, id]
    : [...props, attributes, key];
  const parameters = ordered.map(p => p.defaultValue
    ? `    ${p.name}: ${p.type} = ${p.defaultValue},`
    : `    ${p.name}: ${p.type}? = null,`);
  if (modelTags.has(tag)) parameters.splice(ordered.indexOf(attributes), 0,
    '    modelValue: OptionalProp<Any?> = OptionalProp.Omitted,',
    '    onUpdateModelValue: ((Any?) -> Unit)? = null,',
    '    @VBind(prop = "modelValue", event = "onUpdateModelValue", nativeDom = true)',
    '    bindModelValue: Any? = omittedBinding(),',
    '    @VBind(prop = "modelValue", event = "onUpdateModelValue", nativeDom = true)',
    '    vModel: Any? = omittedBinding(),',
    '    modelModifiers: ModelModifiers = ModelModifiers(),',
  );
  if (text) parameters.unshift('    content: String,');
  else if (hasContent) parameters.push('    content: RenderFun? = null,');
  const functionName = ['object', 'var'].includes(tag) ? `\`${tag}\`` : tag;
  const body = [
    ...(modelTags.has(tag) ? ['    checkBindingArguments(bindModelValue, vModel)'] : []),
    `    val node = htmlElement("${tag}", attributes)`,
    `    node.commonProperties(${common.map(p => p.name).join(', ')})`,
    ...(extras[tag] || []).map(p => `    if (${p.name} != null) node.property("${p.wire}", ${p.name})`),
    ...(modelTags.has(tag) ? [
      `    node.bindDomModel(modelValue, onUpdateModelValue, modelModifiers${tag === 'input' ? ', inputType = type ?: attributes["type"]' : ''})`,
    ] : []),
    `    return addHtmlElement(node, key, ${text ? 'StringKNode(content)' : hasContent ? 'content' : 'null'})`,
  ];
  // The attributes map needs normal merging, so it has no directly writable JS key.
  const keys = ordered.map(p => p.wire);
  const marker = hasContent && !text && !modelTags.has(tag) ? `@NativeTextTag(${keys.map(k => JSON.stringify(k)).join(', ')})\n` : '';
  const description = text ? ' with plain text' : hasContent ? '' : ' without child content';
  return `/** Renders a native \`<${tag}>\` element${description}. */\n${marker}fun RenderGroup.${functionName}(\n${parameters.join('\n')}\n): ElementNode {\n${body.join('\n')}\n}`;
}

const result = `// Generated by kvui/tools/generate.cjs. Edit the generator, then run it with Node.js.
package com.IceCreamQAQ.KVUE.kvui

import com.IceCreamQAQ.KVUE.OptionalProp
import com.IceCreamQAQ.KVUE.annotation.VBind
import com.IceCreamQAQ.KVUE.checkBindingArguments
import com.IceCreamQAQ.KVUE.omittedBinding
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import com.IceCreamQAQ.KVUE.vdom.knode.StringKNode
import org.w3c.dom.events.Event
import org.w3c.dom.events.FocusEvent
import org.w3c.dom.events.KeyboardEvent
import org.w3c.dom.events.MouseEvent

private fun ElementNode.commonProperties(
${common.map(p => `    ${p.name}: ${p.type}?,`).join('\n')}
) {
${common.map(writeProperty).join('\n')}
}

${tags.flatMap(tag => textTags.has(tag) ? [declaration(tag, true), declaration(tag)] : [declaration(tag)]).join('\n\n')}
`;
if (process.argv.includes('--check')) {
  if (!fs.existsSync(output) || fs.readFileSync(output, 'utf8').replace(/\r\n/g, '\n') !== result) {
    console.error('KVUI declarations are stale. Run: node kvui/tools/generate.cjs');
    process.exitCode = 1;
  }
} else {
  fs.mkdirSync(path.dirname(output), { recursive: true });
  fs.writeFileSync(output, result);
  console.log(`Generated ${tags.length} HTML tags and ${textTags.size} String overloads in kvui/Html.kt`);
}
