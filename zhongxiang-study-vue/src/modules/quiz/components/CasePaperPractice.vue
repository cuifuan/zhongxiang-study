<script setup lang="ts">
import DOMPurify from 'dompurify'
import { computed, nextTick, ref, watch } from 'vue'
import { currentAccount } from '@/auth'
import { saveCaseAnswer } from '@/api/quiz'
import type { CasePaper, CaseQuestion, CaseSection } from '@/modules/quiz/data/casePapers'

type FlatQuestion = { key: string; section: CaseSection; question: CaseQuestion }

const props = defineProps<{ paper: CasePaper; backLabel?: string }>()
const emit = defineEmits<{ close: [] }>()

const SERIF = '"Songti SC","STSong","SimSun","Noto Serif SC",serif'
const answers = ref<Record<string, string>>({})
const marked = ref<Record<string, boolean>>({})
const revealed = ref<Record<string, boolean>>({})
const activeKey = ref('')
const materialScale = ref(1)
const materialEmphasis = ref(false)
const lineHeight = ref(1.9)
const wordCount = ref(0)
const openPopover = ref<'' | 'symbols' | 'calc'>('')
const calcExpr = ref('')
const tip = ref('')
const editorEl = ref<HTMLElement>()
const materialEl = ref<HTMLElement>()
let savedRange: Range | null = null
const storageKey = computed(() => `lifeos.zhongxiang.casepaper.v2.${currentAccount.value}.${props.paper.id}`)

const flat = computed<FlatQuestion[]>(() => {
  const list: FlatQuestion[] = []
  for (const part of props.paper.parts) {
    for (const section of part.sections) {
      for (const question of section.questions) {
        list.push({ key: `${section.id}-${question.id}`, section, question })
      }
    }
  }
  return list
})
const totalQuestions = computed(() => flat.value.length)
const active = computed(() => flat.value.find(item => item.key === activeKey.value) ?? flat.value[0])
const answeredCount = computed(() => flat.value.filter(item => textOf(answers.value[item.key] ?? '')).length)
const progressPercent = computed(() => totalQuestions.value ? Math.round(answeredCount.value / totalQuestions.value * 100) : 0)

watch(storageKey, key => {
  answers.value = {}
  marked.value = {}
  revealed.value = {}
  activeKey.value = flat.value[0]?.key ?? ''
  tip.value = ''
  if (!currentAccount.value) {
    void nextTick(loadEditor)
    return
  }
  try {
    const raw = localStorage.getItem(key)
    if (raw) {
      const saved = JSON.parse(raw) as { answers?: Record<string, string>; marked?: Record<string, boolean> }
      answers.value = saved.answers ?? {}
      marked.value = saved.marked ?? {}
    }
  } catch {
    tip.value = '本机草稿读取失败，本次作答仍会尽量保存。'
  }
  void nextTick(loadEditor)
}, { immediate: true })

let persistTimer: ReturnType<typeof setTimeout> | undefined
function persist() {
  if (!currentAccount.value) return
  clearTimeout(persistTimer)
  persistTimer = setTimeout(() => {
    try {
      localStorage.setItem(storageKey.value, JSON.stringify({ answers: answers.value, marked: marked.value }))
    } catch {
      tip.value = '本机保存失败，离开前请先导出整卷。'
    }
  }, 300)
}

function textOf(html: string) {
  const div = document.createElement('div')
  div.innerHTML = DOMPurify.sanitize(html)
  return (div.textContent ?? '').replace(/\u00a0/g, ' ').trim()
}

function statusOf(item: FlatQuestion) {
  if (item.key === activeKey.value) return 'current'
  if (marked.value[item.key]) return 'marked'
  if (textOf(answers.value[item.key] ?? '')) return 'answered'
  return 'todo'
}

function loadEditor() {
  const el = editorEl.value
  if (!el) return
  el.innerHTML = DOMPurify.sanitize(answers.value[activeKey.value] ?? '', {
    ALLOWED_TAGS: ['b', 'strong', 'i', 'em', 'u', 's', 'strike', 'sub', 'sup', 'br', 'div', 'p', 'span', 'font', 'ul', 'ol', 'li'],
    ALLOWED_ATTR: ['style', 'size', 'color'],
  })
  el.style.lineHeight = String(lineHeight.value)
  updateWordCount()
}

function syncEditor() {
  const el = editorEl.value
  if (!el) return
  answers.value[activeKey.value] = el.innerHTML
  updateWordCount()
  persist()
}

function updateWordCount() {
  const text = editorEl.value?.innerText ?? ''
  wordCount.value = text.replace(/\s/g, '').length
}

function select(section: CaseSection, question: CaseQuestion) {
  syncEditor()
  activeKey.value = `${section.id}-${question.id}`
  openPopover.value = ''
  revealed.value[`${section.id}-${question.id}`] = revealed.value[`${section.id}-${question.id}`] ?? false
  void nextTick(() => {
    loadEditor()
    if (materialEl.value) materialEl.value.scrollTop = 0
  })
}

function step(delta: number) {
  const index = flat.value.findIndex(item => item.key === activeKey.value)
  const target = flat.value[Math.min(Math.max(index + delta, 0), flat.value.length - 1)]
  if (target) select(target.section, target.question)
}

function saveSelection() {
  const selection = window.getSelection()
  if (selection && selection.rangeCount && editorEl.value?.contains(selection.anchorNode)) {
    savedRange = selection.getRangeAt(0).cloneRange()
  }
}

function restoreSelection() {
  const el = editorEl.value
  if (!el) return
  el.focus()
  if (!savedRange) return
  const selection = window.getSelection()
  if (!selection) return
  selection.removeAllRanges()
  selection.addRange(savedRange)
}

function format(command: string, value?: string) {
  restoreSelection()
  document.execCommand(command, false, value)
  saveSelection()
  syncEditor()
}

function toggleLineHeight() {
  lineHeight.value = lineHeight.value >= 2.15 ? 1.7 : lineHeight.value + 0.2
  if (editorEl.value) editorEl.value.style.lineHeight = String(lineHeight.value)
}

function insertText(text: string) {
  restoreSelection()
  document.execCommand('insertText', false, text)
  saveSelection()
  syncEditor()
}

function onPaste(event: ClipboardEvent) {
  event.preventDefault()
  const text = event.clipboardData?.getData('text/plain') ?? ''
  document.execCommand('insertText', false, text)
  syncEditor()
}

function toggleMark() {
  const key = activeKey.value
  marked.value[key] = !marked.value[key]
  persist()
}

function showTip(text: string) {
  tip.value = text
  setTimeout(() => {
    if (tip.value === text) tip.value = ''
  }, 2200)
}

const SYMBOLS = ['×', '÷', '≤', '≥', '≠', '±', '→', '←', '↑', '↓', '①', '②', '③', '④', '⑤', '√', '∞', '°', '％', '（', '）', '【', '】', '《', '》', '“', '”']

function safeCalc(expr: string): string {
  const tokens = expr.replace(/×/g, '*').replace(/÷/g, '/').match(/\d+(?:\.\d+)?|[()+\-*/]/g)
  if (!tokens) return '无效表达式'
  const output: (number | string)[] = []
  const ops: string[] = []
  const priority: Record<string, number> = { '+': 1, '-': 1, '*': 2, '/': 2 }
  for (const token of tokens) {
    if (/^\d/.test(token)) output.push(Number(token))
    else if (token === '(') ops.push(token)
    else if (token === ')') {
      while (ops.length && ops[ops.length - 1] !== '(') output.push(ops.pop() as string)
      if (!ops.length) return '括号不匹配'
      ops.pop()
    } else {
      while (ops.length && ops[ops.length - 1] !== '(' && priority[ops[ops.length - 1]] >= priority[token]) {
        output.push(ops.pop() as string)
      }
      ops.push(token)
    }
  }
  while (ops.length) {
    const op = ops.pop() as string
    if (op === '(') return '括号不匹配'
    output.push(op)
  }
  const stack: number[] = []
  for (const item of output) {
    if (typeof item === 'number') stack.push(item)
    else {
      const b = stack.pop()
      const a = stack.pop()
      if (a === undefined || b === undefined) return '算式不完整'
      if (item === '/' && b === 0) return '除数不能为 0'
      stack.push(item === '+' ? a + b : item === '-' ? a - b : item === '*' ? a * b : a / b)
    }
  }
  if (stack.length !== 1) return '算式不完整'
  const value = Math.round(stack[0] * 1e10) / 1e10
  return String(value)
}

function calcPress(key: string) {
  if (key === 'C') calcExpr.value = ''
  else if (key === '=') calcExpr.value = safeCalc(calcExpr.value)
  else if (key === '←') calcExpr.value = calcExpr.value.slice(0, -1)
  else calcExpr.value += key
}

function revealAnswer() {
  const opening = !revealed.value[activeKey.value]
  revealed.value[activeKey.value] = opening
  if (!opening || !currentAccount.value) return
  const item = active.value
  if (!item) return
  void saveCaseAnswer({
    sectionCode: item.section.id,
    questionCode: item.question.id,
    answerText: textOf(answers.value[item.key] ?? ''),
    score: null,
    checkedPoints: [],
    clientDate: new Intl.DateTimeFormat('sv-SE', {
      timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
    }).format(new Date()),
  }).catch(() => showTip('作答已存本机，云端同步失败。'))
}

function answeredText(key: string) {
  return textOf(answers.value[key] ?? '') || '（未作答）'
}

function copyQuestion() {
  const item = active.value
  if (!item) return
  const text = [
    `${props.paper.title}`,
    `${item.section.label}${item.section.ordinal} ${item.section.title}`,
    `${item.question.label}（${item.question.score}分）`,
    '',
    '【题干】',
    item.question.stem,
    '',
    '【我的作答】',
    answeredText(item.key),
    '',
    '【参考答案与采分点】',
    ...item.question.answer.map((point, index) => `${index + 1}. ${point}`),
    '',
    `请你扮演软考中级阅卷老师：按采分点逐条判断我答到了哪几条、漏了哪几条，`
      + `本题 ${item.question.score} 分，给出得分、扣分点和一句改进建议。`,
  ].join('\n')
  void navigator.clipboard.writeText(text)
    .then(() => showTip('已复制本题，粘贴给 AI 即可批改。'))
    .catch(() => showTip('复制失败，请先导出整卷再复制。'))
}

function buildPaperText() {
  const rows = [
    `# ${props.paper.title} · 作答记录`,
    `来源：${props.paper.source}`,
    `已答：${answeredCount.value}/${totalQuestions.value} 小题 ｜ 进度：${progressPercent.value}%`,
    '',
  ]
  for (const part of props.paper.parts) {
    rows.push(`## ${part.title}`, '')
    for (const section of part.sections) {
      rows.push(`### ${section.label}${section.ordinal} ${section.title}（${section.score}分）`, '')
      for (const question of section.questions) {
        rows.push(`${question.label}（${question.score}分）`, question.stem, '', answeredText(`${section.id}-${question.id}`), '')
      }
    }
  }
  rows.push('---', '', '请按各小题采分点逐条批改，先给每题得分，再指出漏掉的采分点，最后给一句改进建议。')
  return rows.join('\n')
}

function copyPaper() {
  void navigator.clipboard.writeText(buildPaperText())
    .then(() => showTip('已复制整卷作答。'))
    .catch(() => showTip('复制失败，请长按导出文本框手动复制。'))
}

function downloadPaper() {
  const blob = new Blob([buildPaperText()], { type: 'text/plain;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = `${props.paper.title.replace(/[\\/:*?"<>|]/g, '-')}-作答.txt`
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(() => URL.revokeObjectURL(a.href), 3000)
}

const showExport = ref(false)
</script>

<template>
  <div class="exam-shell">
    <header class="exam-head">
      <div>
        <button type="button" class="exam-back" @click="emit('close')">← {{ backLabel ?? '返回案例列表' }}</button>
        <h2>{{ paper.title }}</h2>
        <p class="exam-notice">{{ paper.notice }}</p>
      </div>
      <div class="exam-progress">
        <span>作答进度 <b>{{ progressPercent }}%</b>（{{ answeredCount }}/{{ totalQuestions }}）</span>
        <div class="exam-bar"><i :style="{ width: progressPercent + '%' }" /></div>
        <div class="exam-head-actions">
          <button type="button" class="exam-btn" @click="showExport = !showExport">导出整卷</button>
          <button type="button" class="exam-btn primary" @click="copyPaper">复制给 AI</button>
        </div>
      </div>
    </header>

    <p v-if="tip" class="exam-tip" role="status">{{ tip }}</p>

    <div class="exam-body">
      <nav class="exam-nav" aria-label="试卷导航">
        <div v-for="part in paper.parts" :key="part.id" class="nav-part">
          <p class="part-title">{{ part.title }}</p>
          <div v-for="section in part.sections" :key="section.id" class="nav-section">
            <button
              type="button"
              class="section-btn"
              :class="{ active: active && active.section.id === section.id }"
              @click="select(section, section.questions[0])"
            >
              <span>{{ section.label }}</span>
              <small>{{ section.ordinal }} · {{ section.score }}分</small>
            </button>
            <div class="q-chips">
              <button
                v-for="question in section.questions"
                :key="question.id"
                type="button"
                class="q-chip"
                :class="statusOf({ key: section.id + '-' + question.id, section, question })"
                :aria-current="activeKey === section.id + '-' + question.id ? 'true' : undefined"
                :title="question.label + '（' + question.score + '分）'"
                @click="select(section, question)"
              >
                {{ question.label }}<i class="dot" />
              </button>
            </div>
          </div>
        </div>
        <ul class="exam-legend">
          <li><i class="dot todo" />未答</li>
          <li><i class="dot answered" />已答</li>
          <li><i class="dot marked" />标记</li>
          <li><i class="dot current" />当前</li>
        </ul>
      </nav>

      <main class="exam-main">
        <section class="material-pane">
          <div class="material-toolbar">
            <button type="button" class="exam-btn" @click="materialScale = Math.min(materialScale + 0.1, 1.4)">放大</button>
            <button type="button" class="exam-btn" @click="materialScale = Math.max(materialScale - 0.1, 0.85)">缩小</button>
            <button type="button" class="exam-btn" :class="{ primary: materialEmphasis }" @click="materialEmphasis = !materialEmphasis">
              {{ materialEmphasis ? '取消强调' : '强调显示' }}
            </button>
          </div>
          <div
            v-if="active"
            ref="materialEl"
            class="material-body"
            :class="{ emphasis: materialEmphasis }"
            :style="{ fontFamily: SERIF, fontSize: 16.5 * materialScale + 'px' }"
          >
            <p class="material-head">{{ active.section.label }}（{{ active.section.score }}分）</p>
            <p v-for="(para, index) in active.section.material" :key="index">{{ para }}</p>
            <figure v-for="(table, index) in active.section.tables" :key="'t' + index">
              <figcaption v-if="table.caption">{{ table.caption }}</figcaption>
              <table>
                <thead><tr><th v-for="cell in table.head" :key="cell">{{ cell }}</th></tr></thead>
                <tbody><tr v-for="(row, rowIndex) in table.rows" :key="rowIndex"><td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell }}</td></tr></tbody>
              </table>
            </figure>
          </div>
        </section>

        <section v-if="active" class="answer-grid">
          <div class="stem-pane">
            <h3>{{ active.question.label }} <span>（{{ active.question.score }}分）</span></h3>
            <p class="stem-text" :style="{ fontFamily: SERIF }">{{ active.question.stem }}</p>
            <div class="stem-actions">
              <button type="button" class="exam-btn" @click="revealAnswer">{{ revealed[activeKey] ? '收起参考答案' : '查看参考答案' }}</button>
              <button type="button" class="exam-btn primary" @click="copyQuestion">复制本题给 AI</button>
            </div>
            <div v-if="revealed[activeKey]" class="rubric">
              <p class="rubric-label">参考答案与采分点</p>
              <ol><li v-for="point in active.question.answer" :key="point">{{ point }}</li></ol>
              <template v-if="active.question.tips?.length">
                <p class="rubric-label">易错提醒</p>
                <ul><li v-for="item in active.question.tips" :key="item">{{ item }}</li></ul>
              </template>
            </div>
          </div>

          <div class="editor-pane">
            <div class="editor-toolbar" role="toolbar" aria-label="作答编辑工具">
              <button type="button" class="tool" title="加粗" @click="format('bold')"><b>B</b></button>
              <button type="button" class="tool" title="斜体" @click="format('italic')"><i>I</i></button>
              <button type="button" class="tool" title="下划线" @click="format('underline')"><u>U</u></button>
              <span class="tool-sep" />
              <button type="button" class="tool" title="左对齐" @click="format('justifyLeft')">≡</button>
              <button type="button" class="tool" title="居中" @click="format('justifyCenter')">≣</button>
              <button type="button" class="tool" title="右对齐" @click="format('justifyRight')">≢</button>
              <span class="tool-sep" />
              <button type="button" class="tool" title="上标" @click="format('superscript')">x²</button>
              <button type="button" class="tool" title="下标" @click="format('subscript')">x₂</button>
              <button type="button" class="tool" title="切换行距" @click="toggleLineHeight">行距</button>
              <span class="tool-sep" />
              <button type="button" class="tool" title="撤销" @click="format('undo')">↶</button>
              <button type="button" class="tool" title="重做" @click="format('redo')">↷</button>
              <button type="button" class="tool" title="清除格式" @click="format('removeFormat')">重置</button>
              <span class="tool-count">字数：{{ wordCount }}</span>
            </div>
            <div
              ref="editorEl"
              class="editor"
              contenteditable="true"
              role="textbox"
              aria-multiline="true"
              :style="{ fontFamily: SERIF }"
              data-placeholder="在此作答，可先写要点再展开……"
              @input="syncEditor"
              @paste="onPaste"
              @keyup="saveSelection"
              @mouseup="saveSelection"
              @blur="saveSelection"
            />
            <p class="editor-hint">作答自动保存在本机；时间不够时先写要点，再用「复制本题给 AI」按采分点自查。</p>
          </div>
        </section>

        <section v-if="showExport" class="export-pane">
          <h3>整卷作答记录</h3>
          <textarea :value="buildPaperText()" readonly aria-label="整卷作答记录" />
          <div class="stem-actions">
            <button type="button" class="exam-btn primary" @click="copyPaper">复制文本</button>
            <button type="button" class="exam-btn" @click="downloadPaper">下载 txt</button>
          </div>
        </section>
      </main>
    </div>

    <footer class="exam-foot">
      <div class="foot-left">
        <button type="button" class="exam-btn" @click="step(-1)">上一题</button>
        <button type="button" class="exam-btn" @click="step(1)">下一题</button>
      </div>
      <div class="foot-right">
        <div class="popover-wrap">
          <button type="button" class="exam-btn" :class="{ primary: openPopover === 'symbols' }" @click="openPopover = openPopover === 'symbols' ? '' : 'symbols'">特殊符号</button>
          <div v-if="openPopover === 'symbols'" class="popover symbol-grid">
            <button v-for="symbol in SYMBOLS" :key="symbol" type="button" class="symbol" @click="insertText(symbol)">{{ symbol }}</button>
          </div>
        </div>
        <button type="button" class="exam-btn" :class="{ primary: marked[activeKey] }" @click="toggleMark">
          {{ marked[activeKey] ? '取消标记' : '标记' }}
        </button>
        <div class="popover-wrap">
          <button type="button" class="exam-btn" :class="{ primary: openPopover === 'calc' }" @click="openPopover = openPopover === 'calc' ? '' : 'calc'">计算器</button>
          <div v-if="openPopover === 'calc'" class="popover calc">
            <input v-model="calcExpr" readonly aria-label="计算式" placeholder="0">
            <div class="calc-grid">
              <button v-for="key in ['7','8','9','÷','4','5','6','×','1','2','3','-','0','.','(',')']" :key="key" type="button" @click="calcPress(key)">{{ key }}</button>
              <button type="button" @click="calcPress('+')">+</button>
              <button type="button" @click="calcPress('←')">←</button>
              <button type="button" @click="calcPress('C')">C</button>
              <button type="button" class="equals" @click="calcPress('=')">=</button>
            </div>
          </div>
        </div>
        <button type="button" class="exam-btn" @click="showTip('请在系统输入法中切换（Shift 或 Ctrl+Space）。')">切换输入法</button>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.exam-shell {
  position: relative;
  padding-bottom: 70px;
}

.exam-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 12px;
}

.exam-back {
  border: 0;
  background: none;
  padding: 0;
  margin-bottom: 8px;
  color: var(--blue, #2953c4);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}

.exam-head h2 {
  margin: 0 0 6px;
  font-size: 19px;
}

.exam-notice {
  margin: 0;
  color: var(--muted, #5b6b83);
  font-size: 12.5px;
}

.exam-progress {
  min-width: 240px;
  font-size: 13px;
  color: var(--muted, #5b6b83);
}

.exam-progress b {
  color: var(--blue, #2953c4);
}

.exam-bar {
  height: 8px;
  margin: 6px 0 10px;
  border-radius: 99px;
  background: var(--line, #e4e9f2);
  overflow: hidden;
}

.exam-bar i {
  display: block;
  height: 100%;
  background: var(--blue, #2953c4);
  transition: width .2s;
}

.exam-head-actions {
  display: flex;
  gap: 8px;
}

.exam-tip {
  margin: 0 0 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--blue-soft, #edf2ff);
  color: var(--blue-strong, #1c3e9d);
  font-size: 13px;
}

.exam-body {
  display: grid;
  grid-template-columns: 236px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.exam-nav {
  position: sticky;
  top: 16px;
  max-height: calc(100dvh - 110px);
  overflow-y: auto;
  padding: 14px;
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 10px;
  background: var(--card, #fff);
}

.nav-part + .nav-part {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line, #e4e9f2);
}

.part-title {
  margin: 0 0 8px;
  font-size: 13px;
  font-weight: 700;
  color: var(--text, #16233a);
}

.nav-section + .nav-section {
  margin-top: 10px;
}

.section-btn {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  padding: 6px 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text, #16233a);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}

.section-btn small {
  color: var(--muted, #5b6b83);
  font-size: 11px;
}

.section-btn:hover,
.section-btn.active {
  background: var(--nav-hover, #f2f6fd);
}

.q-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 4px 8px 2px;
}

.q-chip {
  position: relative;
  min-width: 38px;
  padding: 5px 7px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 6px;
  background: var(--card, #fff);
  color: var(--text, #16233a);
  font-family: inherit;
  font-size: 12px;
  cursor: pointer;
}

.q-chip .dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  margin-left: 5px;
  border-radius: 50%;
  background: #c7cfdb;
  vertical-align: 1px;
}

.q-chip.answered .dot { background: #1a7f37; }
.q-chip.marked .dot { background: #7c3aed; }
.q-chip.current { border-color: var(--blue, #2953c4); background: var(--blue-soft, #edf2ff); color: var(--blue-strong, #1c3e9d); }
.q-chip.current .dot { background: var(--blue, #2953c4); }
.q-chip.marked::after { content: '★'; position: absolute; top: -7px; right: -4px; font-size: 10px; color: #7c3aed; }

.exam-legend {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  margin: 14px 0 0;
  padding: 10px 0 0;
  border-top: 1px dashed var(--line, #e4e9f2);
  list-style: none;
  color: var(--muted, #5b6b83);
  font-size: 11.5px;
}

.exam-legend li { display: flex; align-items: center; gap: 5px; }
.exam-legend .dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; }
.dot.todo { background: #c7cfdb; }
.dot.answered { background: #1a7f37; }
.dot.marked { background: #7c3aed; }
.dot.current { background: var(--blue, #2953c4); }

.exam-main {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.material-pane {
  padding: 12px 16px 16px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 6px;
  background: var(--card, #fff);
}

.material-toolbar {
  display: flex;
  justify-content: flex-end;
  gap: 6px;
  padding-bottom: 8px;
  border-bottom: 1px dashed var(--line, #e4e9f2);
}

.material-body {
  max-height: 38vh;
  overflow-y: auto;
  margin-top: 10px;
  color: var(--text, #16233a);
  line-height: 2;
  text-align: justify;
}

.material-body p { margin: 0 0 8px; text-indent: 2em; }
.material-body .material-head { margin-bottom: 10px; font-weight: 700; text-indent: 0; }
.material-body.emphasis { background: #fff7d6; box-shadow: 0 0 0 6px #fff7d6; }

.material-body figure { margin: 12px 0; overflow-x: auto; }
.material-body figcaption { margin-bottom: 6px; color: var(--muted, #5b6b83); font-size: 12.5px; }
.material-body table { width: 100%; border-collapse: collapse; font-family: "PingFang SC", "Microsoft YaHei", sans-serif; font-size: 13px; }
.material-body th,
.material-body td { padding: 7px 9px; border: 1px solid var(--line-strong, #d5dce8); text-align: left; white-space: nowrap; }
.material-body th { background: var(--bg, #f4f6fa); font-weight: 600; }

.answer-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr);
  gap: 14px;
  align-items: stretch;
}

.stem-pane,
.editor-pane {
  min-width: 0;
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 6px;
  background: var(--card, #fff);
}

.stem-pane {
  display: flex;
  flex-direction: column;
  padding: 16px 18px;
}

.stem-pane h3 {
  margin: 0 0 10px;
  font-size: 15.5px;
}

.stem-pane h3 span { color: var(--muted, #5b6b83); font-weight: 400; }

.stem-text {
  margin: 0 0 12px;
  color: var(--text, #16233a);
  font-size: 16.5px;
  line-height: 1.95;
  white-space: pre-line;
  text-align: justify;
}

.stem-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: auto;
  padding-top: 8px;
}

.rubric {
  margin-top: 12px;
  padding: 12px 14px;
  border: 1px solid var(--line-strong, #d5dae3);
  border-radius: 6px;
  background: var(--surface-3, #fafbfd);
  color: var(--text, #1f2937);
  font-family: "Songti SC", "STSong", "SimSun", "Noto SERIF SC", serif;
  font-size: 14.5px;
  line-height: 1.85;
}

.rubric ol, .rubric ul { margin: 6px 0 0; padding-left: 20px; }
.rubric-label { margin: 8px 0 0; font-weight: 700; }
.rubric-label:first-child { margin-top: 0; }

.editor-pane {
  display: flex;
  flex-direction: column;
}

.editor-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
  padding: 6px 8px;
  border-bottom: 1px solid var(--line, #e4e9f2);
  background: var(--bg, #f4f6fa);
  border-radius: 6px 6px 0 0;
}

.tool {
  min-width: 28px;
  height: 28px;
  padding: 0 6px;
  border: 1px solid transparent;
  border-radius: 5px;
  background: transparent;
  color: var(--text, #16233a);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}

.tool:hover { border-color: var(--line-strong, #d5dce8); background: var(--card, #fff); }
.tool-sep { width: 1px; height: 18px; margin: 0 4px; background: var(--line-strong, #d5dce8); }
.tool-count { margin-left: auto; padding-right: 4px; color: var(--muted, #5b6b83); font-size: 11.5px; }

.editor {
  flex: 1;
  min-height: 280px;
  padding: 14px 16px;
  color: var(--text, #16233a);
  font-size: 16px;
  outline: none;
  overflow-y: auto;
}

.editor:empty::before {
  content: attr(data-placeholder);
  color: var(--muted, #9aa7b8);
}

.editor-hint {
  margin: 0;
  padding: 6px 12px 10px;
  color: var(--muted, #5b6b83);
  font-size: 11.5px;
}

.exam-btn {
  padding: 7px 12px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 6px;
  background: var(--card, #fff);
  color: var(--text, #16233a);
  font-family: inherit;
  font-size: 12.5px;
  cursor: pointer;
  white-space: nowrap;
}

.exam-btn:hover { border-color: var(--blue, #2953c4); color: var(--blue-strong, #1c3e9d); }
.exam-btn.primary { border-color: var(--blue, #2953c4); background: var(--blue, #2953c4); color: #fff; }

.export-pane {
  padding: 16px;
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 8px;
  background: var(--card, #fff);
}

.export-pane h3 { margin: 0 0 8px; font-size: 15px; }
.export-pane textarea {
  width: 100%;
  box-sizing: border-box;
  min-height: 220px;
  margin-bottom: 10px;
  padding: 10px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 6px;
  font-size: 12.5px;
  line-height: 1.6;
}

.exam-foot {
  position: sticky;
  bottom: 0;
  z-index: 12;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  margin-top: 14px;
  padding: 10px 16px calc(10px + env(safe-area-inset-bottom));
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 8px;
  background: var(--card, #fff);
  box-shadow: 0 -6px 18px rgb(23 36 61 / 6%);
}

.foot-left, .foot-right { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }

.popover-wrap { position: relative; }

.popover {
  position: absolute;
  right: 0;
  bottom: calc(100% + 8px);
  z-index: 20;
  padding: 10px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 8px;
  background: var(--card, #fff);
  box-shadow: 0 8px 24px rgb(23 36 61 / 16%);
}

.symbol-grid {
  display: grid;
  grid-template-columns: repeat(7, 32px);
  gap: 4px;
}

.symbol {
  height: 30px;
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 5px;
  background: transparent;
  color: var(--text, #16233a);
  font-size: 14px;
  cursor: pointer;
}

.symbol:hover { border-color: var(--blue, #2953c4); color: var(--blue-strong, #1c3e9d); }

.calc { width: 210px; }

.calc input {
  width: 100%;
  box-sizing: border-box;
  margin-bottom: 8px;
  padding: 7px 9px;
  border: 1px solid var(--line-strong, #d5dce8);
  border-radius: 5px;
  font-family: ui-monospace, Menlo, monospace;
  font-size: 14px;
  text-align: right;
}

.calc-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
}

.calc-grid button {
  height: 32px;
  border: 1px solid var(--line, #e4e9f2);
  border-radius: 5px;
  background: transparent;
  color: var(--text, #16233a);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}

.calc-grid button:hover { border-color: var(--blue, #2953c4); }
.calc-grid button.equals { background: var(--blue, #2953c4); border-color: var(--blue, #2953c4); color: #fff; }

@media (max-width: 960px) {
  .exam-body {
    grid-template-columns: 1fr;
  }

  .exam-nav {
    position: sticky;
    top: 62px;
    z-index: 5;
    display: flex;
    gap: 12px;
    max-height: none;
    overflow-x: auto;
    overflow-y: hidden;
    padding: 8px 12px;
  }

  .nav-part {
    display: flex;
    align-items: center;
    gap: 8px;
    flex: none;
  }

  .nav-part + .nav-part {
    margin: 0;
    padding: 0 0 0 12px;
    border-top: 0;
    border-left: 1px dashed var(--line, #e4e9f2);
  }

  .part-title { display: none; }
  .nav-section { display: flex; align-items: center; gap: 4px; }
  .nav-section + .nav-section { margin: 0; }
  .section-btn { width: auto; white-space: nowrap; }
  .section-btn small { display: none; }
  .q-chips { flex-wrap: nowrap; padding: 0; }
  .exam-legend { display: none; }

  .answer-grid {
    grid-template-columns: 1fr;
  }

  .editor {
    min-height: 220px;
  }

  .exam-foot {
    justify-content: center;
    padding-inline: 12px;
  }

  .material-body {
    max-height: 30vh;
  }
}
</style>
