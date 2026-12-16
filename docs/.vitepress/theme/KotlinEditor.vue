<script setup>
import { computed, ref, shallowRef, nextTick, onUnmounted, onMounted, watch } from 'vue'
import { Keyboard, X, CircleAlert, TriangleAlert, Check, WandSparkles } from 'lucide-vue-next'
import { colorize, suggestions, symbolInfo, callInfo, bindingsAt } from '../playground/language.mjs'
import { edit, replace, command, shortcuts } from '../playground/editing.mjs'
import './kotlin-editor.css'

const props = defineProps({
  name: String, mode: String, modelValue: String, checkSource: {type:Function,required:true}
})
const emit = defineEmits(['update:modelValue', 'preview'])
// The parent keys this editor by example. No completion or history crosses tabs.
const issues = shallowRef([]), selectedIssue = ref(0)
const issue = computed(() => issues.value[selectedIssue.value])
const problemLines = computed(() => new Set(issues.value.map(err => err.line)))
const input = ref(), layer = ref(), gutter = ref(), popup = ref(), help = ref()
const mac = ref(false), focused = ref(false), composing = ref(false)
const caret = ref(0), menu = ref(null), selected = ref(0)
const position = ref({}), scrollY = ref(0)
const documentTokens = computed(() => colorize(props.modelValue))
const lines = computed(() => props.modelValue.split('\n').length)
const cursor = computed(() => {
  const left = props.modelValue.slice(0,caret.value)
  return { line: left.split('\n').length, column: left.length-left.lastIndexOf('\n') }
})
const pair = computed(() => {
  if (!focused.value) return []
  const pairs = documentTokens.value.pairs
  const at = pairs.has(caret.value-1) ? caret.value-1 : caret.value
  return pairs.has(at) ? [at,pairs.get(at)] : []
})
function decoration(part) {
  const bad = issues.value.find(err => part.end > Math.min(err.offset,props.modelValue.length-1) && part.at < err.offset+err.length)
  return [part.kind, pair.value.includes(part.at) && 'paired', bad && (bad.fixed ? 'unsupported' : 'invalid')]
}
const undo = [], redo = []
let diagnosticTimer, hoverTimer, before, lastEdit, escapeTab = false
function current() {
  const el = input.value
  return { code: el.value, start: el.selectionStart, end: el.selectionEnd }
}
function syncScroll() {
  const { scrollTop, scrollLeft } = input.value
  scrollY.value = scrollTop
  layer.value.style.transform = 'translate(' + -scrollLeft + 'px,' + -scrollTop + 'px)'
  gutter.value.style.transform = 'translateY(' + -scrollTop + 'px)'
}
function cursorMoved() {
  if (input.value) caret.value = input.value.selectionDirection === 'backward'
    ? input.value.selectionStart : input.value.selectionEnd
}

function dismiss() {
  clearTimeout(hoverTimer)
  menu.value = null
}
function diagnose(code, delay = 180) {
  clearTimeout(diagnosticTimer)
  issues.value = []
  selectedIssue.value = 0
  diagnosticTimer = setTimeout(() => {
    if (!composing.value && props.modelValue === code) issues.value = props.checkSource(code, props.mode)
  }, delay)
}
function nextIssue() {
  selectedIssue.value = (selectedIssue.value + 1) % issues.value.length
  navigate(issue.value.offset, issue.value.length)
}
function navigate(offset, length = 0) {
  const el = input.value
  el.focus({preventScroll:true})
  el.setSelectionRange(offset,offset+length)
  caret.value = offset
  revealCursor()
}
function revealCursor() {
  const el = input.value
  if (!el) return
  const row = parseFloat(getComputedStyle(el).lineHeight)
  const y = (cursor.value.line - 1)*row + 14
  if (y < el.scrollTop || y + row > el.scrollTop + el.clientHeight) el.scrollTop = y - el.clientHeight/2
  syncScroll()
  const rect = anchor(caret.value)
  if (rect && (rect.left < el.getBoundingClientRect().left || rect.right > el.getBoundingClientRect().right-6)) {
    el.scrollLeft += rect.left - el.getBoundingClientRect().left - el.clientWidth/2
    syncScroll()
  }
}
defineExpose({navigate})
watch(() => props.mode, () => diagnose(props.modelValue,0))
watch(() => props.modelValue, code => {
  if (input.value && input.value.value !== code) {
    dismiss()
    undo.length = redo.length = 0
    lastEdit = before = null
    input.value.value = code
    input.value.setSelectionRange(0,0)
    input.value.scrollLeft = input.value.scrollTop = caret.value = 0
    nextTick(syncScroll)
  }
  diagnose(code)
})
onMounted(() => {
  mac.value = /Mac|iPhone|iPad/.test(navigator.platform)
  input.value.setSelectionRange(0,0)
  diagnose(props.modelValue,0)
})
onUnmounted(() => { clearTimeout(diagnosticTimer); clearTimeout(hoverTimer) })

function record(prev, type) {
  const group = type === 'insertText' || type === 'deleteContentBackward'
  const stamp = performance.now()
  if (!group || lastEdit?.type !== type || lastEdit.end !== prev.start || prev.start !== prev.end || stamp-lastEdit.stamp > 650) {
    undo.push(prev)
    if (undo.length > 80) undo.shift()
  }
  lastEdit = group ? {type,stamp,end:input.value.selectionEnd} : null
  redo.length = 0
}
function apply(state, remember = true) {
  dismiss()
  if (state.code.length > input.value.maxLength) return
  if (state.code !== input.value.value) {
    if (remember) record(current())
    input.value.value = state.code
    emit('update:modelValue',state.code)
  }
  input.value.setSelectionRange(state.start,state.end)
  cursorMoved()
  nextTick(revealCursor)
}
function history(isRedo) {
  const [from, to] = isRedo ? [redo,undo] : [undo,redo]
  if (!from.length) return
  lastEdit = before = null
  to.push(current())
  apply(from.pop(), false)
}
function beforeInput(event) {
  if (composing.value || event.isComposing) return
  if (event.inputType === 'historyUndo' || event.inputType === 'historyRedo') {
    if (event.cancelable) { event.preventDefault(); history(event.inputType === 'historyRedo') }
    return
  }
  before = current()
}
function changed(event) {
  if (composing.value || event.isComposing) return
  dismiss()
  const {code, start, end} = current()
  if (code === props.modelValue) { before = null; return }
  record(before ?? {code:props.modelValue,start:caret.value,end:caret.value},event.inputType)
  before = null
  emit('update:modelValue',code)
  cursorMoved()
  nextTick(() => {
    if (!input.value) return
    syncScroll()
    if (start === end && event.inputType === 'insertText' && /[A-Za-z_.$]/.test(code[start-1] ?? '')) complete(false)
  })
}
function composingStart() {
  before = current()
  composing.value = true
  dismiss()
  clearTimeout(diagnosticTimer)
}
function composingEnd(event) {
  composing.value = false
  changed(event)
}

// The overlay already uses the textarea's exact font, padding and scroll.
// Range geometry keeps the popup aligned after CJK text and string templates.
function anchor(at) {
  const parts = documentTokens.value.parts
  const index = parts.findIndex(part => at >= part.at && at <= part.end)
  const node = layer.value?.children[index]?.firstChild
  if (!node) return null
  const range = document.createRange()
  range.setStart(node,Math.min(node.length,at-parts[index].at))
  range.collapse(true)
  return range.getBoundingClientRect()
}
async function show(data, at) {
  clearTimeout(hoverTimer)
  position.value = { visibility: 'hidden' }
  menu.value = data
  selected.value = 0
  await nextTick()
  const el = popup.value
  if (!el || !input.value) return
  el.scrollTop = 0
  const box = el.parentElement.getBoundingClientRect()
  const rect = anchor(at)
  const left = (rect?.left ?? box.left+50) - box.left
  const top = (rect?.top ?? box.top+20) - box.top
  const bottom = top + (rect?.height || 22) + 4
  const above = box.height-bottom < el.offsetHeight && top > box.height-bottom
  const height = Math.max(44,(above ? top-5 : box.height-bottom)-5)
  position.value = {
    left: Math.max(5,Math.min(left,box.width-el.offsetWidth-6))+'px',
    top: Math.max(3, above ? top-5-Math.min(height,el.offsetHeight) : bottom)+'px',
    maxHeight: height+'px'
  }
}
function complete(manual) {
  const { code, start, end } = current()
  if (start !== end || composing.value) return
  const list = suggestions(code,start,manual)
  if (list) show(list,list.start)
  else if (manual) show({info:['此处没有补全项','试试在表达式中的变量后输入点号。']},start)
}
function accept(index) {
  const {rows,start,end} = menu.value
  const {insert} = rows[index]
  const state = replace(current(),insert,start,end)
  if (insert.endsWith('= 1')) state.start--
  if (insert.endsWith('""')) state.start = --state.end
  else if (insert.includes('  }')) state.start = state.end = start+insert.indexOf('  }')+1
  else if (insert.includes('""')) state.start = state.end = start+insert.indexOf('""')+1
  apply(state)
  input.value.focus({preventScroll:true})
}
function describe(index, hover = false) {
  const part = documentTokens.value.parts[index]
  if (!part) return
  const info = symbolInfo(part.value, bindingsAt(props.modelValue,part.end))
  if (info) show({info,hover}, part.at)
}
function hover(event) {
  if (event.pointerType !== 'mouse' || composing.value || menu.value?.rows || event.buttons) return
  const {clientX:x,clientY:y} = event
  if (menu.value?.hover) dismiss()
  clearTimeout(hoverTimer)
  hoverTimer = setTimeout(() => {
    for (const [i,span] of Array.from(layer.value.children).entries()) {
      if (!span.className) continue
      const rect = span.getBoundingClientRect()
      if (rect.left <= x && x <= rect.right && rect.top <= y && y <= rect.bottom) {
        describe(i,true)
        break
      }
    }
  }, 450)
}
function cancelHover() {
  clearTimeout(hoverTimer)
  if (menu.value?.hover) dismiss()
}

function keys(event) {
  if (composing.value || event.isComposing || event.keyCode === 229) return
  const action = command(event, !!menu.value?.rows)
  if (event.key === 'Tab' && escapeTab) { escapeTab = false; return }
  escapeTab = event.key === 'Escape' && !menu.value
  if (!action) {
    if (!['Shift','Control','Alt','Meta'].includes(event.key)) dismiss()
    return
  }
  const state = current()
  const handled = () => { event.preventDefault(); event.stopPropagation() }
  if (action === 'next' || action === 'prev') {
    handled()
    const size = menu.value.rows.length
    selected.value = (selected.value+size+(action === 'next' ? 1 : -1)) % size
    popup.value.children[selected.value].scrollIntoView({block:'nearest'})
    return
  }
  if (action === 'accept') { handled(); accept(selected.value); return }
  dismiss()
  if (action === 'preview') { handled(); emit('preview',event); return }
  if (action === 'complete') { handled(); complete(true); return }
  if (action === 'dismiss') { handled(); return }
  if (action === 'undo' || action === 'redo') { handled(); history(action === 'redo'); return }
  if (action === 'parameters' || action === 'doc') {
    handled()
    const info = action === 'parameters' && callInfo(state.code,state.start)
    if (info) show({info},state.start)
    else describe(documentTokens.value.parts.findIndex(p => p.kind && p.at <= state.start && state.start <= p.end))
    return
  }
  const next = edit(state,action,event.key)
  if (next) { handled(); apply(next) }
}
</script>

<template>
  <div class="pg-source">
    <div class="pg-title">
      <slot name="tabs"/>
      <div class="ke-actions">
        <button @mousedown.prevent @click="input.focus(); complete(true)" title="代码补全 (Ctrl + Space)" aria-label="代码补全"><WandSparkles :size="15"/></button>
        <slot/>
      </div>
    </div>
    <div class="pg-editor" :class="{'ke-composing':composing}">
      <div class="ke-current" v-if="focused" :style="{'--row':cursor.line-1,'--scroll':scrollY+'px'}"></div>
      <div class="pg-numbers" aria-hidden="true"><div ref="gutter"><span v-for="n in lines" :key="n"
        :class="{active:focused && n===cursor.line, problem:problemLines.has(n)}">{{ n }}</span></div></div>
      <div class="pg-overlay" aria-hidden="true"><pre ref="layer"><span v-for="part in documentTokens.parts" :key="part.at" :class="decoration(part)">{{ part.value }}</span></pre></div>
      <textarea ref="input" :value="composing ? input?.value : modelValue" aria-label="Kotlin 源码" wrap="off" spellcheck="false" autocorrect="off"
        autocapitalize="off" maxlength="16384" aria-autocomplete="list" :aria-controls="menu?.rows?'ke-suggestions':undefined"
        :aria-activedescendant="menu?.rows?'ke-item-'+selected:undefined" :aria-invalid="issue && !issue.fixed?'true':undefined"
        aria-describedby="ke-feedback" @focus="focused=true;cursorMoved()" @blur="focused=false;dismiss()"
        @pointerdown="dismiss" @pointermove="hover" @pointerleave="cancelHover" @keyup="cursorMoved" @click="cursorMoved" @select="cursorMoved"
        @scroll="syncScroll();dismiss()" @keydown="keys" @beforeinput="beforeInput" @input="changed"
        @compositionstart="composingStart" @compositionend="composingEnd"></textarea>
      <div v-if="menu" ref="popup" :style="position" class="ke-popup" :class="{'ke-doc': menu.info}"
        :id="menu.rows?'ke-suggestions':undefined" :role="menu.rows?'listbox':'tooltip'" @mousedown.prevent>
        <template v-if="menu.rows">
          <div v-for="(row,i) in menu.rows" :id="'ke-item-'+i" :key="row.kind + ':' + row.insert" role="option" :aria-selected="i===selected"
            @pointermove="selected=i" @click="accept(i)">
            <i :class="row.kind">{{ {method:'m',variable:'v',snippet:'s',keyword:'k'}[row.kind] }}</i>
            <span>{{ row.label }}</span><small>{{ row.result }}</small>
          </div>
        </template>
        <template v-else><strong>{{ menu.info[0] }}</strong>{{ menu.info[1] }}</template>
      </div>
    </div>
    <div class="ke-bar">
      <div id="ke-feedback" aria-live="polite">
        <button v-if="issue" :class="issue.fixed?'caution':'danger'" @click="navigate(issue.offset ?? 0,issue.length)" :title="issue.message">
          <component :is="issue.fixed?TriangleAlert:CircleAlert" :size="14"/><span>{{ issue.message }}</span>
        </button>
        <span v-else><Check :size="14"/> {{ name }}.kt</span>
        <button v-if="issues.length > 1" type="button" class="ke-next" @click="nextIssue" title="定位到下一条诊断"
          aria-label="下一条诊断">{{ selectedIssue + 1 }}/{{ issues.length }} ↓</button>
      </div>
      <span>{{ cursor.line }}:{{ cursor.column }}</span>
      <button @click="help.showModal()"><Keyboard :size="15"/>快捷键</button>
    </div>
    <dialog ref="help" class="ke-help" aria-label="编辑器快捷键" @click.self="help.close()">
      <header>编辑器快捷键 <button aria-label="关闭快捷键" @click="help.close()"><X :size="18"/></button></header>
      <div v-for="entry in shortcuts" :key="entry[0]">{{ entry[0] }}<kbd>{{ entry[mac?1:2] }}</kbd></div>
      <p>系统占用 Ctrl Space 时，可按 {{ mac ? '⌥' : 'Alt' }} / 或点击补全图标。先关闭提示，再按 Esc 和 Tab 可离开编辑器。</p>
    </dialog>
  </div>
</template>
