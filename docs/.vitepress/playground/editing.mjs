import { tokenize } from './expression.mjs'

export const shortcuts = [
  ['预览', '⌘ Enter / ⇧ F10', 'Ctrl Enter / Shift F10'],
  ['代码补全', 'Ctrl Space', 'Ctrl Space'],
  ['参数信息', '⌘ P', 'Ctrl P'],
  ['快速文档', 'F1 / ⌘ J', 'Ctrl Q'],
  ['选择补全', '↑ ↓ · Enter / Tab', '↑ ↓ · Enter / Tab'],
  ['关闭提示', 'Esc', 'Esc'],
  ['缩进 / 取消缩进', 'Tab / ⇧ Tab', 'Tab / Shift Tab'],
  ['整理缩进', '⌘ ⌥ L', 'Ctrl Alt L'],
  ['切换行注释', '⌘ /', 'Ctrl /'],
  ['复制行或选区到下方', '⌘ D', 'Ctrl D'],
  ['删除行', '⌘ ⌫', 'Ctrl Y'],
  ['在下方另起一行', '⇧ Enter', 'Shift Enter'],
  ['上下移动行', '⌥ ⇧ ↑ / ↓', 'Alt Shift ↑ / ↓'],
  ['撤销 / 重做', '⌘ Z / ⌘ ⇧ Z', 'Ctrl Z / Ctrl Shift Z']
]

// Only handle keys while the editor owns focus. Keep system input methods,
// browser shortcuts outside the editor, and native text navigation intact.
export function command(event, popup) {
  if (event.isComposing || event.keyCode === 229) return
  const { key, code, ctrlKey, altKey, metaKey, shiftKey } = event
  const mod = ctrlKey || metaKey
  if ((mod && !altKey && key === 'Enter') || (shiftKey && key === 'F10')) return 'preview'
  if (mod && altKey && code === 'KeyL') return 'format'
  if (key === 'Escape') return 'dismiss'
  if ((ctrlKey && (code === 'Space' || key === ' ')) || (altKey && !mod && code === 'Slash')) return 'complete'
  if (!altKey && !shiftKey && (key === 'F1' || ctrlKey && code === 'KeyQ' || metaKey && code === 'KeyJ')) return 'doc'
  if (altKey && shiftKey && !mod && ['ArrowUp','ArrowDown'].includes(key)) return key === 'ArrowUp' ? 'moveUp' : 'moveDown'
  if (mod && !altKey) {
    if (code === 'KeyZ') return shiftKey ? 'redo' : 'undo'
    if (shiftKey) return
    if (code === 'KeyD') return 'duplicate'
    if (code === 'Slash' || key === '/') return 'comment'
    if (code === 'KeyP') return 'parameters'
    if (metaKey && key === 'Backspace' || ctrlKey && code === 'KeyY') return 'deleteLine'
    return
  }
  if (altKey) return
  if (popup && !shiftKey) {
    if (key === 'ArrowDown') return 'next'
    if (key === 'ArrowUp') return 'prev'
    if (key === 'Enter' || key === 'Tab') return 'accept'
  }
  if (key === 'Tab') return shiftKey ? 'unindent' : 'indent'
  if (key === 'Enter') return shiftKey ? 'newLine' : 'enter'
  if (key === 'Backspace' && !shiftKey) return 'erasePair'
  if (pairs.has(key) || [')',']','}'].includes(key)) return 'pair'
}

const pairs = new Map([['(',')'],['{','}'],['[',']'],['"','"'],["'","'"]])
const tab = '    '
const leading = line => line.match(/^[ \t]*/)[0]

// Reindent the example or selected lines. Literals and comments are opaque.
function format({code, start, end}) {
  const rows = code.split('\n')
  const lineOf = i => code.slice(0,i).split('\n').length-1
  const first = start === end ? 0 : lineOf(start)
  const last = start === end ? rows.length-1 : lineOf(end-1)
  let depth = 0
  const lines = rows.map((line,i) => {
    const tokens = tokenize(line,true)
    const level = Math.max(0,depth - Number(['}',')',']'].includes(tokens[0]?.value)))
    for (const {value} of tokens) {
      if (['{','(','['].includes(value)) depth++
      if (['}',')',']'].includes(value)) depth = Math.max(0,depth-1)
    }
    if (i < first || i > last) return line
    return line.trim() ? tab.repeat(Math.min(32,level))+line.trim() : ''
  })
  function remap(cursor) {
    const n = lineOf(cursor)
    const column = cursor-code.slice(0,cursor).lastIndexOf('\n')-1
    const shifted = column+leading(lines[n]).length-leading(rows[n]).length
    return lines.slice(0,n).reduce((pos,line) => pos+line.length+1,0) + Math.max(0,Math.min(shifted,lines[n].length))
  }
  return {code: lines.join('\n'), start:remap(start), end:remap(end)}
}

export function replace(state, value, start = state.start, end = state.end) {
  const code = state.code.slice(0,start) + value + state.code.slice(end)
  return { code, start: start+value.length, end: start+value.length }
}

export function edit(state, action, key) {
  if (action === 'format') return format(state)
  const { code, start, end } = state
  const range = start !== end
  const before = code.slice(0,start)
  const a = before.lastIndexOf('\n') + 1
  const newline = code.indexOf('\n',range ? end-1 : end)
  const b = newline < 0 ? code.length : newline
  const block = code.slice(a,b)
  const indent = leading(block)
  const prev = code[start-1]
  const next = code[end]
  if (action === 'erasePair') {
    if (!range && pairs.has(prev) && pairs.get(prev) === next) return replace(state,'',start-1,end+1)
    return
  }
  if (action === 'pair') {
    if (!range && key === next && [')','}',']','"',"'"].includes(key)) {
      return { code, start: start+1, end: start+1 }
    }
    if (!pairs.has(key)) return
    if (!range) {
      if (prev === '\\' || next && /[\w"']/.test(next)) return
      const current = tokenize(before.slice(a),true).at(-1)
      if (current?.value.startsWith('//')) return
      if (current?.value.startsWith('"') && !(prev === '$' && key === '{')) return
    }
    return { code: before+key+code.slice(start,end)+pairs.get(key)+code.slice(end), start: start+1, end: end+1 }
  }
  if (action === 'enter' || action === 'newLine') {
    const newLine = '\n' + indent
    const extra = ch => ['{','(','['].includes(ch) ? tab : ''
    if (action === 'newLine') return replace(state, newLine + extra(code[b-1]), b, b)

    let left = before, right = code.slice(end)
    // Completion inserts "{  }" with the caret between the two spaces.
    // Consume only horizontal padding inside an empty block on this line.
    if (!range && /\{[ \t]*$/.test(left) && /^[ \t]*\}/.test(right)) {
      if (tokenize(left,true).at(-1)?.value !== '{') return replace(state,newLine)
      left = left.trimEnd()
      right = right.trimStart()
    }
    const opener = left.at(-1)
    const line = newLine + extra(opener)
    if (extra(opener) && pairs.get(opener) === right[0]) {
      const caret = left.length + line.length
      return { code: left + line + newLine + right, start: caret, end: caret }
    }
    return replace(state,line)
  }
  if (action === 'duplicate') {
    if (range) return { ...replace(state,code.slice(start,end),end,end), start: end }
    const at = start + block.length + 1
    return { ...replace(state,'\n'+block,b,b), start: at, end: at }
  }
  if (action === 'deleteLine') {
    if (b < code.length) return replace(state,'',a,b+1)
    return replace(state,'', Math.max(0,a-1),b)
  }
  if (action === 'moveUp' || action === 'moveDown') {
    const up = action === 'moveUp'
    if (up && !a || !up && b === code.length) return state
    const left = up ? code.slice(0,a-1).lastIndexOf('\n')+1 : a
    const right = !up ? b+1+code.slice(b+1).split('\n',1)[0].length : b
    const adjacent = up ? code.slice(left,a-1) : code.slice(b+1,right)
    const value = up ? block+'\n'+adjacent : adjacent+'\n'+block
    const delta = (adjacent.length+1)*(up ? -1 : 1)
    return { ...replace(state,value,left,right), start: start+delta, end: Math.min(code.length,end+delta) }
  }
  if (action === 'indent' && !range) return replace(state,tab.slice((start-a)%4))
  if (!['comment','indent','unindent'].includes(action)) return
  const lines = block.split('\n')
  const nonblank = lines.filter(line => line.trim())
  const uncomment = nonblank.length && nonblank.every(line => line.trimStart().startsWith('//'))
  const column = nonblank.length ? Math.min(...nonblank.map(line => leading(line).length)) : 0
  let pos = a
  const changes = []
  const changed = lines.map(line => {
    const lineStart = pos
    pos += line.length + 1
    let offset = 0, remove = 0, insert = ''
    if (action === 'indent') insert = tab
    if (action === 'unindent') remove = line.match(/^(?:\t| {0,4})/)[0].length
    if (action === 'comment') {
      if (nonblank.length && !line.trim()) return line
      offset = uncomment ? leading(line).length : column
      if (uncomment) remove = line[offset+2] === ' ' ? 3 : 2
      else insert = '// '
    }
    changes.push({ at: lineStart+offset, remove, insert })
    return line.slice(0,offset)+insert+line.slice(offset+remove)
  }).join('\n')
  const shift = cursor => changes.reduce((p,c) =>
    c.at > cursor ? p : p + c.insert.length - Math.min(c.remove,cursor-c.at), cursor)
  return { ...replace(state,changed,a,b), start: range && start === a ? a : shift(start), end: shift(end) }
}
