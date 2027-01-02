import { createHash } from "node:crypto"
import { parse } from "@vue/compiler-sfc"

const languages = new Set(["kotlin", "kjs"])
const simpleName = /^[\p{L}_][\p{L}\p{Nd}_]*$/u
const kvue = "com.IceCreamQAQ.KVUE"
// Vue compiler-core NodeTypes, read from the untransformed SFC AST.
const ELEMENT = 1, INTERPOLATION = 5, DIRECTIVE = 7

// Only separate the file header. The body, including multiline declarations,
// delegates and local functions, goes to the Kotlin compiler unchanged.
function splitImports(text, fail) {
  let pos = 0
  while (pos < text.length) {
    const rest = text.slice(pos)
    // An import can end at a semicolon. Never promote a following local
    // variable into shared module state, even if it is on the same line.
    const token = /^(?:\s+|\/\/[^\n]*|import[ \t]+(?:`[^`\r\n]*`|[^`;\r\n/])+;?)/.exec(rest)
    if (token) {
      pos += token[0].length
    } else if (rest.startsWith("/*")) {
      let depth = 1
      pos += 2
      while (pos < text.length && depth) {
        if (text.startsWith("/*", pos)) { depth++; pos += 2 }
        else if (text.startsWith("*/", pos)) { depth--; pos += 2 }
        else pos++
      }
      if (depth) fail("Unclosed Kotlin comment")
    } else {
      if (/^(package\b|@file:)/.test(rest)) fail("Put package and file annotations in a separate .kt file")
      break
    }
  }
  return [text.slice(0, pos), text.slice(pos)]
}

// The outer binding and each v-for row own a record of closures. Vue runs
// them during render, so Vue tracks reads and Kotlin keeps the lexical types.
function lowerTemplate(template, replace, fail) {
  let next = 0
  const layout = []
  const root = { name: "kvueScope", fields: [] }
  function record(scope) {
    return "kvueSfcRecord(\n" + scope.fields.join(",\n") + "\n)"
  }
  function field(scope, exp, code, suffix) {
    layout.push(scope.name + suffix)
    const key = "e" + next++
    scope.fields.push('"' + key + '" to ' + code)
    const access = scope.name + "." + key + suffix
    replace(exp.loc, access)
  }
  function expression(scope, exp, kind) {
    const value = exp.content.trim()
    if (!value) fail("Expected a Kotlin expression", exp)
    switch (kind) {
      case "on": {
        const body = simpleName.test(value) ? value + "()" : value
        field(scope, exp, "{ event: dynamic ->\n" + body + "\nUnit\n}", "($event)")
        break
      }
      case "model":
        field(scope, exp, kvue + ".computed(get = {\n" + value + "\n}, set = { kvueValue ->\n" +
          value + " = kvueValue\n})", ".value")
        break
      case "if": case "else-if": case "show":
        field(scope, exp, "{ if (\n" + value + "\n) true else false }", "()")
        break
      default:
        field(scope, exp, "{ " + kvue + ".unref(\n" + value + "\n) }", "()")
    }
  }
  function visit(node, scope) {
    if (node.type === INTERPOLATION) return expression(scope, node.content, "text")
    if (node.type !== ELEMENT) return
    const directives = node.props.filter(p => p.type === DIRECTIVE)
    const loop = directives.find(p => p.name === "for")
    const inner = loop ? { name: "kvueRow" + next++, fields: [] } : scope
    for (const dir of directives) {
      if (dir.arg && !dir.arg.isStatic) fail("Dynamic directive arguments are not supported", dir)
      if (dir.name === "for" || dir.name === "else") continue
      if (dir.name === "slot" && dir.exp) fail("Scoped slots need a typed Kotlin binding", dir)
      if (!dir.exp) {
        if (dir.name === "bind") fail("Use an explicit v-bind expression", dir)
        continue
      }
      // Vue gives v-if priority over a v-for on the same element.
      const owner = ["if", "else-if"].includes(dir.name) ? scope : inner
      const kind = dir.name === "on" && !dir.arg ? "bind" : dir.name
      expression(owner, dir.exp, kind)
    }
    for (const child of node.children) visit(child, inner)
    if (loop) {
      const { source, value, key, index } = loop.forParseResult ?? {}
      if (!source || !value || !simpleName.test(value.content) ||
          (key && !simpleName.test(key.content)) || index)
        fail("Expected v-for=\"item in items\" or \"(item, index) in items\"", loop)
      layout.push(scope.name + "[]" + inner.name)
      const name = "e" + next++
      scope.fields.push('"' + name + '" to { (\n' + source.content + "\n).mapIndexed { " +
        (key?.content ?? "_") + ", " + value.content + " ->\n" + record(inner) + "\n}.toTypedArray() }")
      replace(loop.exp.loc, inner.name + " in " + scope.name + "." + name + "()")
    }
  }
  for (const node of template.ast.children) visit(node, root)
  return {code:record(root), layout:layout.join(",")}
}

export function compileSfc(source, filename) {
  // Vue's default JS parser rejects Kotlin before the first transform.
  const {descriptor, errors} = parse(source, {
    filename, sourceMap:false, ignoreEmpty:false, templateParseOptions:{prefixIdentifiers:false}
  })
  const {script, scriptSetup, template} = descriptor
  const block = [scriptSetup, script].find(s => languages.has(s?.lang))
  if (!block) return
  function fail(message, node = block) {
    const {line, column} = node.loc.start
    throw Error(filename + ":" + line + ":" + column + ": " + message)
  }
  if (errors.length) fail(errors[0].message, errors[0].loc ? errors[0] : block)
  if (script && scriptSetup) fail("Use a single Kotlin script block")
  if (block.src || !template || template.src || template.lang || !template.ast)
    fail("Expected an inline Kotlin script and an inline HTML template")
  if (Object.keys(block.attrs).some(key => !["setup", "lang"].includes(key)))
    fail("Only lang and setup are supported on Kotlin scripts")
  const mode = template.attrs.expressions ?? "kotlin"
  if (!["js", "kotlin"].includes(mode)) fail("Expected expressions=\"js\" or \"kotlin\"", template)
  const id = createHash("sha256").update(filename).digest("hex").slice(0,16)
  const stem = filename.split("/").pop().slice(0,-4).replace(/[^a-zA-Z0-9_]/g,"_").slice(0,60)
  const name = "KvueSfc" + id + "_" + stem
  const edits = []
  const replace = (loc, text) => edits.push([loc.start.offset, loc.end.offset, text])
  const [imports, body] = splitImports(block.content, fail)
  const bindings = mode === "kotlin" ? lowerTemplate(template, replace, fail) : null
  const header = "// Generated by KVUE from " + filename.replace(/[\r\n]/g, " ") +
    "\npackage kvue.sfc.s" + id + "\nimport " + kvue + ".`fun`.jso as kvueSfcRecord\n" + imports + "\n"
  // Explicit boundary keeps body-only edits eligible for the resident kjs
  // compiler. Types inside the expressions are still checked by Kotlin.
  const kotlin = header + (scriptSetup ?
    "fun " + name + "(): dynamic = run {\n" + body + "\n" + (bindings?.code ?? "") + "\n}\n" :
    "private object Script {\n" + body + "\nfun kvueSfcBindings(): dynamic = " + (bindings?.code ?? "setup()") +
    "\n}\nfun " + name + "(): dynamic = Script.kvueSfcBindings()\n")

  // Hand Vue an ordinary SFC before it decides whether to inline its
  // production render function. Leave style and custom blocks intact.
  const open = source.lastIndexOf("<script", block.loc.start.offset)
  const close = source.indexOf("</script", block.loc.end.offset)
  const end = source.indexOf(">", close)
  if (open < 0 || close < 0 || end < 0) fail("Expected an inline <script>...</script>")
  function render(specifier) {
    const bridge = 'import { ' + name + ' } from ' + JSON.stringify(specifier) + '\n'
    const replacement = bindings ?
      "<script setup>\n" + bridge + "const kvueScope = " + name + "()\n</script>" :
      "<script>\n" + bridge + "export default { setup: " + name + " }\n</script>"
    const parts = []
    let cursor = 0
    for (const [start, finish, text] of [...edits, [open, end + 1, replacement]].sort((a,b)=>a[0]-b[0])) {
      parts.push(source.slice(cursor, start), text)
      cursor = finish
    }
    return parts.join("") + source.slice(cursor)
  }
  return {file: name + ".kt", kotlin, render, layout:bindings?.layout}
}
