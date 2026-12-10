<script setup lang="ts">
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { currentAccount } from '@/auth'
import { saveCaseAnswer } from '@/api/quiz'
import { STUDY_PASS_PERCENT } from '@/modules/quiz/constants/study'
import { CASE_DRILL, CASE_EXERCISES, ESSAY_STAGES } from '@/modules/quiz/data/writing'

type CaseExercise = typeof CASE_EXERCISES[number]
type EssayStage = typeof ESSAY_STAGES[number]
type DrillAnswer = { lines: string[]; self: string; hit?: number; miss?: string[][] }
/** submitted 现在的含义是「已展开解析」，沿用字段名是为了不废弃本机已有记录。 */
type CaseAnswer = { text: string; submitted: boolean; checked: number[]; score?: number; drill?: DrillAnswer }
type EssayDraft = { text: string; submitted: string; feedback: string; revisions: string[] }
type WritingRecord = {
  cases: Record<string, CaseAnswer>
  essays: Record<string, EssayDraft>
  essayStage?: EssayStage['id']
}

const props = defineProps<{ mode: 'case' | 'essay' }>()
const route = useRoute()
const router = useRouter()
const CASE_LIST = 'list'
const activeCase = ref<string>()
const caseMode = ref<'write' | 'drill'>('write')
const activeEssay = ref<EssayStage>(ESSAY_STAGES[0])
const records = ref<WritingRecord>({ cases: {}, essays: {} })
const message = ref('')
const storageError = ref('')
const storageKey = computed(() => `zhongxiang.writing.v1.${currentAccount.value}`)
const selectedCases = computed(() => CASE_EXERCISES.filter(exercise => exercise.id === activeCase.value))
const essayDraft = computed(() => records.value.essays[activeEssay.value.id])

watch(storageKey, key => {
  records.value = { cases: {}, essays: {} }
  activeCase.value = undefined
  storageError.value = ''
  if (currentAccount.value) {
    try {
      const raw = localStorage.getItem(key)
      if (raw) {
        const saved: WritingRecord = JSON.parse(raw)
        records.value = saved
      }
    } catch {
      storageError.value = '本机训练记录读取失败。'
    }
  }
  restoreWritingView()
}, { immediate: true })
watch([() => props.mode, () => route.query.stage, () => route.query.exercise], restoreWritingView)

function restoreWritingView() {
  activeCase.value = undefined
  message.value = ''
  if (props.mode === 'essay') {
    const requested = ESSAY_STAGES.find(stage => stage.id === route.query.stage)
    const previous = ESSAY_STAGES.find(stage => stage.id === records.value.essayStage)
    const drafted = [...ESSAY_STAGES].reverse().find(stage => records.value.essays[stage.id]?.text)
    activeEssay.value = requested ?? previous ?? drafted ?? ESSAY_STAGES[0]
    return
  }
  // 只按地址恢复题目：从侧边栏点「科目二」时一律先回到题目列表，避免被上次那道题劫持。
  const requested = route.query.exercise
  const exercise = CASE_EXERCISES.find(entry => entry.id === requested)
  if (exercise) {
    showCase(exercise.id)
  }
}

function persist() {
  try {
    if (!currentAccount.value) {
      throw new Error('登录状态未确认')
    }
    localStorage.setItem(storageKey.value, JSON.stringify(records.value))
    storageError.value = ''
  } catch {
    storageError.value = '本机保存失败，请在离开前复制你的作答。'
  }
}
function caseKey(exercise: CaseExercise) {
  return `practice:${exercise.id}`
}

// 句式跟打：标红分段、命中判定、自评
function drillAnswer(exercise: CaseExercise): DrillAnswer {
  const answer = records.value.cases[caseKey(exercise)]
  answer.drill ??= { lines: exercise.rubric.map(() => ''), self: '' }
  answer.drill.lines.length = exercise.rubric.length
  return answer.drill
}
function drillKeys(exercise: CaseExercise, index: number): string[][] {
  return CASE_DRILL[exercise.id]?.[index] ?? []
}
function normDrill(text: string): string {
  return text.toLowerCase().replace(/[\s，。、；：,.;:（）()【】「」\[\]"'"'－—_]/g, '')
}
function highlightSegments(text: string, keys: string[][]): { text: string; key: boolean }[] {
  const found: { start: number; end: number }[] = []
  for (const group of keys) {
    const word = group[0]
    let from = 0
    while (word) {
      const at = text.indexOf(word, from)
      if (at < 0) break
      found.push({ start: at, end: at + word.length })
      from = at + word.length
    }
  }
  if (!found.length) return [{ text, key: false }]
  found.sort((a, b) => a.start - b.start)
  const merged: { start: number; end: number }[] = []
  for (const seg of found) {
    const last = merged[merged.length - 1]
    if (last && seg.start <= last.end) last.end = Math.max(last.end, seg.end)
    else merged.push({ ...seg })
  }
  const segments: { text: string; key: boolean }[] = []
  let cursor = 0
  for (const seg of merged) {
    if (seg.start > cursor) segments.push({ text: text.slice(cursor, seg.start), key: false })
    segments.push({ text: text.slice(seg.start, seg.end), key: true })
    cursor = seg.end
  }
  if (cursor < text.length) segments.push({ text: text.slice(cursor), key: false })
  return segments
}
function editDrillLine(exercise: CaseExercise, index: number, event: Event) {
  drillAnswer(exercise).lines[index] = (event.target as HTMLTextAreaElement).value
  persist()
}
function checkDrill(exercise: CaseExercise) {
  const drill = drillAnswer(exercise)
  let hit = 0
  let total = 0
  const missed: string[][] = []
  exercise.rubric.forEach((_, index) => {
    const input = normDrill(drill.lines[index] ?? '')
    const lineMiss: string[] = []
    for (const group of drillKeys(exercise, index)) {
      total += 1
      if (group.some(word => input.includes(normDrill(word)))) hit += 1
      else lineMiss.push(group[0])
    }
    missed.push(lineMiss)
  })
  drill.hit = total ? Math.round(hit / total * 100) : 0
  drill.miss = missed
  persist()
  pushDrillAnswer(exercise)
}
const drillSaveTimers = new Map<string, ReturnType<typeof setTimeout>>()
function setDrillSelf(exercise: CaseExercise, value: string) {
  drillAnswer(exercise).self = value
  persist()
  clearTimeout(drillSaveTimers.get(exercise.id))
  drillSaveTimers.set(exercise.id, setTimeout(() => pushDrillAnswer(exercise), 400))
}
/**
 * 句式跟打同样计入当日案例小练：按小题逐条落库，和「自由作答」共用同一张表与同一套当日判定。
 *
 * <p>跟打没有采分点勾选，score 传 null，避免把命中率误记成自评成绩污染正确率；
 * 只有真的打过字才提交，空提交不该点亮「案例小题 1 道」。
 */
function pushDrillAnswer(exercise: CaseExercise) {
  if (!currentAccount.value) return
  const drill = drillAnswer(exercise)
  if (!drill.lines.some(line => (line ?? '').trim())) {
    message.value = '先在右边照着打一遍，再点「对照采分点」。'
    return
  }
  const clientDate = todayClientDate()
  const pending = drill.lines.map((line, index) => saveCaseAnswer({
    sectionCode: exercise.id,
    questionCode: `q${index + 1}`,
    answerText: line ?? '',
    score: null,
    checkedPoints: [],
    clientDate,
  }))
  void Promise.allSettled(pending).then(results => {
    message.value = results.some(item => item.status === 'rejected')
      ? '跟打已存本机，云端同步失败，稍后可重试。'
      : '已计入今日案例小练'
  })
}
async function openCase(id: string) {
  if (await navigateCase(id)) {
    persist()
  }
}
async function navigateCase(exercise: string) {
  if (route.query.exercise === undefined) {
    // 记住当前页面，浏览器后退时按地址恢复，避免被最近一次练习覆盖。
    const result = await router.replace({
      query: { ...route.query, exercise: activeCase.value ?? CASE_LIST },
    })
    if (result) {
      return false
    }
  }
  const result = await router.push({ query: { ...route.query, exercise } })
  return !result && route.query.exercise === exercise
}
function showCase(id: string) {
  activeCase.value = id
  for (const exercise of selectedCases.value) {
    records.value.cases[caseKey(exercise)] ??= { text: '', submitted: false, checked: [] }
  }
}
async function openCaseList() {
  if (await navigateCase(CASE_LIST)) {
    persist()
  }
}
function todayClientDate() {
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  }).format(new Date())
}
/** 一道自编练习 = 一个 section × N 个采分点小题，逐点落库；同日重复提交由服务端覆盖同一行。 */
function pushCaseAnswer(exercise: CaseExercise) {
  if (!currentAccount.value) return
  const answer = records.value.cases[caseKey(exercise)]
  if (!answer) return
  const clientDate = todayClientDate()
  exercise.rubric.forEach((_, index) => {
    void saveCaseAnswer({
      sectionCode: exercise.id,
      questionCode: `q${index + 1}`,
      answerText: answer.text ?? '',
      score: answer.score ?? null,
      checkedPoints: answer.checked ?? [],
      clientDate,
    }).catch(() => {
      message.value = '作答已存本机，云端同步失败，稍后可重试。'
    })
  })
}
/** 展开解析与采分点。 */
function revealCases() {
  for (const exercise of selectedCases.value) {
    records.value.cases[caseKey(exercise)].submitted = true
    pushCaseAnswer(exercise)
  }
  persist()
}
const caseSaveTimers = new Map<string, ReturnType<typeof setTimeout>>()
function scoreCase(exercise: CaseExercise) {
  const answer = records.value.cases[caseKey(exercise)]
  answer.score = Math.round(answer.checked.length / exercise.rubric.length * 100)
  persist()
  clearTimeout(caseSaveTimers.get(exercise.id))
  caseSaveTimers.set(exercise.id, setTimeout(() => pushCaseAnswer(exercise), 400))
}
/** 收起解析、清空勾选，再盲答一遍。 */
function reviseCase(exercise: CaseExercise) {
  const answer = records.value.cases[caseKey(exercise)]
  answer.submitted = false
  answer.checked = []
  delete answer.score
  persist()
}
/**
 * 一键复制「题干 + 我的作答 + 参考答案与采分点 + 判分要求」，
 * 直接粘到 AI 窗口就能让它按采分点批改。
 */
async function copyCase(exercise: CaseExercise) {
  const mine = records.value.cases[caseKey(exercise)]?.text.trim() || '（未作答）'
  const text = [
    '软考中级「系统集成项目管理工程师」· 应用技术案例练习',
    `题目：${exercise.title}（${exercise.group}）`,
    '',
    '【案例背景】',
    exercise.scenario,
    '',
    '【问题】',
    exercise.question,
    '',
    '【我的作答】',
    mine,
    '',
    '【参考答案与采分点】',
    ...exercise.rubric.map((point, index) => `${index + 1}. ${point}`),
    '',
    `请你扮演软考中级阅卷老师：按上面的采分点逐条判断我答到了哪几条、漏了哪几条，`
      + `每条 1 分、满分 ${exercise.rubric.length} 分，给出得分与一句改进建议。`,
  ].join('\n')
  try {
    await navigator.clipboard.writeText(text)
    message.value = '已复制题干、作答与采分点，粘贴到 AI 窗口即可让它打分。'
  } catch {
    message.value = '复制失败，请手动选中作答框内容复制。'
  }
}

async function chooseEssay(stage: EssayStage) {
  if (route.query.stage === undefined) {
    const result = await router.replace({ query: { ...route.query, stage: activeEssay.value.id } })
    if (result) {
      return
    }
  }
  if (route.query.stage !== stage.id) {
    const result = await router.push({ query: { ...route.query, stage: stage.id } })
    if (result) {
      return
    }
  }
  records.value.essayStage = stage.id
  persist()
}

function editEssay(field: 'text' | 'feedback', event: Event) {
  const draft = records.value.essays[activeEssay.value.id] ??= { text: '', submitted: '', feedback: '', revisions: [] }
  draft[field] = (event.target as HTMLTextAreaElement).value
  records.value.essayStage = activeEssay.value.id
  persist()
}
function submitEssay() {
  const draft = essayDraft.value
  if (!draft || !draft.text.trim() || draft.text === draft.submitted) {
    return
  }
  if (draft.submitted) {
    draft.revisions.unshift(draft.submitted)
  }
  draft.submitted = draft.text
  persist()
  message.value = '已保存本版，可复制提交批阅。'
}
async function copyEssay() {
  const draft = essayDraft.value
  if (!draft?.submitted) {
    return
  }
  try {
    await navigator.clipboard.writeText([
      `软考中项论文 · ${activeEssay.value.title}`,
      activeEssay.value.prompt,
      draft.submitted,
      draft.feedback,
    ].filter(Boolean).join('\n\n'))
    message.value = '已复制，可以发给批阅者。'
  } catch {
    message.value = '复制失败，请从已提交稿件中选中文本复制。'
  }
}
</script>

<template>
  <p v-if="storageError" class="error-panel" role="alert">{{ storageError }}</p>

  <template v-if="mode === 'essay'">
    <div class="study-writing">
      <nav class="study-panel study-steps" aria-label="论文训练阶段">
        <button v-for="stage in ESSAY_STAGES" :key="stage.id" class="btn" :class="{ primary: activeEssay.id === stage.id }" :aria-pressed="activeEssay.id === stage.id" @click="chooseEssay(stage)">
          {{ stage.title }}<span v-if="records.essays[stage.id]?.submitted"> · 已提交</span>
        </button>
      </nav>
      <section class="study-panel study-editor">
        <h2>{{ activeEssay.title }}</h2>
        <p>{{ activeEssay.prompt }}</p>
        <ul class="study-checklist"><li v-for="check in activeEssay.checks" :key="check">{{ check }}</li></ul>
        <label for="essay-draft">本阶段稿件</label>
        <textarea id="essay-draft" :value="essayDraft?.text" rows="9" @input="editEssay('text', $event)" />
        <div class="study-actions">
          <button class="btn primary" :disabled="!essayDraft?.text.trim() || essayDraft.text === essayDraft.submitted" @click="submitEssay">提交本版</button>
          <button class="btn" :disabled="!essayDraft?.submitted" @click="copyEssay">复制已提交稿件</button>
        </div>
        <p v-if="message" role="status">{{ message }}</p>
        <template v-if="essayDraft?.submitted">
          <label for="essay-feedback">批阅反馈</label>
          <textarea id="essay-feedback" :value="essayDraft.feedback" rows="3" placeholder="粘贴收到的批阅反馈" @input="editEssay('feedback', $event)" />
          <details class="study-group"><summary>查看已提交稿件</summary><p class="study-preserve">{{ essayDraft.submitted }}</p></details>
          <details v-for="(revision, index) in essayDraft.revisions" :key="index" class="study-group">
            <summary>历史版本 {{ essayDraft.revisions.length - index }}</summary><p class="study-preserve">{{ revision }}</p>
          </details>
        </template>
      </section>
    </div>
  </template>

  <template v-else-if="!activeCase">
    <section class="study-panel">
      <h2>案例练习 <small class="case-count">共 {{ CASE_EXERCISES.length }} 道</small></h2>
      <p class="case-list-tip">案例与计算题混在一张表里，标题后面的胶囊是分组；答完对着解析改，也能一键复制发给 AI 按采分点打分。</p>
      <div v-for="exercise in CASE_EXERCISES" :key="exercise.id" class="study-row case-row">
        <div>
          <strong>{{ exercise.title }}</strong>
          <span class="case-group" :data-group="exercise.group">{{ exercise.group }}</span>
          <small v-if="records.cases[caseKey(exercise)]?.score !== undefined">自评 {{ records.cases[caseKey(exercise)].score }}%</small>
        </div>
        <button type="button" class="study-button study-button--quiet" @click="openCase(exercise.id)">
          <span>{{ records.cases[caseKey(exercise)]?.text ? '继续' : '开始' }}练习</span>
          <ArrowRight aria-hidden="true" />
        </button>
      </div>
    </section>
  </template>

  <template v-else>
    <div class="study-session-nav">
      <button type="button" class="study-button study-button--quiet study-button--back" @click="openCaseList()">
        <ArrowLeft aria-hidden="true" /> 返回案例列表
      </button>
    </div>
    <section v-for="exercise in selectedCases" :key="exercise.id" class="study-panel study-editor case-paper">
      <h2>{{ exercise.title }}</h2>
      <p class="case-scenario">{{ exercise.scenario }}</p>
      <label class="case-question" :for="exercise.id">{{ exercise.question }}</label>

      <div class="case-mode-switch" role="group" aria-label="作答方式">
        <button type="button" :aria-pressed="caseMode === 'write'" :class="{ active: caseMode === 'write' }" @click="caseMode = 'write'">自由作答</button>
        <button type="button" :aria-pressed="caseMode === 'drill'" :class="{ active: caseMode === 'drill' }" @click="caseMode = 'drill'">句式跟打</button>
      </div>

      <template v-if="caseMode === 'write'">
        <textarea class="case-answer" :id="exercise.id" v-model="records.cases[caseKey(exercise)].text" :rows="records.cases[caseKey(exercise)].submitted ? 4 : 10" :readonly="records.cases[caseKey(exercise)].submitted" @input="persist" />
        <div class="study-actions case-actions">
          <button type="button" class="study-button study-button--primary" @click="copyCase(exercise)">复制全部 · 发给 AI 打分</button>
          <button v-if="!records.cases[caseKey(exercise)].submitted" type="button" class="study-button" @click="revealCases">查看解析与采分点</button>
          <button v-else type="button" class="study-button" @click="reviseCase(exercise)">收起解析再答一遍</button>
        </div>
        <p v-if="message" class="case-copy-hint" role="status">{{ message }}</p>

        <template v-if="records.cases[caseKey(exercise)].submitted">
          <h3>解析与采分点</h3>
          <label v-for="(point, index) in exercise.rubric" :key="point" class="study-check">
            <input v-model="records.cases[caseKey(exercise)].checked" type="checkbox" :value="index" @change="scoreCase(exercise)">
            <span>{{ point }}</span>
          </label>
          <div class="study-actions">
            <button type="button" class="study-button study-button--primary" @click="scoreCase(exercise)">保存自评</button>
            <span v-if="records.cases[caseKey(exercise)].score !== undefined" role="status">自评 {{ records.cases[caseKey(exercise)].score }}% · {{ (records.cases[caseKey(exercise)].score ?? 0) >= STUDY_PASS_PERCENT ? '合格' : '待补强' }}</span>
          </div>
        </template>
      </template>

      <div v-else class="case-drill">
        <p class="drill-tip">左边红字是必须写出的得分词。照着在右边逐条打一遍，先别偷看命中；打完点「对照采分点」，漏的词会标红。治的就是大白话。</p>
        <div v-for="(point, index) in exercise.rubric" :key="'drill-' + index" class="drill-row">
          <div class="drill-ref">
            <span class="drill-num">{{ index + 1 }}</span>
            <span class="drill-text"><template v-for="(seg, si) in highlightSegments(point, drillKeys(exercise, index))" :key="si"><mark v-if="seg.key" class="drill-key">{{ seg.text }}</mark><template v-else>{{ seg.text }}</template></template></span>
          </div>
          <div class="drill-input-wrap">
            <textarea class="drill-input" :aria-label="'第 ' + (index + 1) + ' 条跟打'" rows="3" :value="drillAnswer(exercise).lines[index]" placeholder="照着左边打一遍……" @input="editDrillLine(exercise, index, $event)" />
            <div v-if="drillAnswer(exercise).hit !== undefined" class="drill-fb">
              <template v-if="drillAnswer(exercise).miss?.[index]?.length">
                <span class="drill-miss">漏：{{ drillAnswer(exercise).miss?.[index]?.join('、') }}</span>
              </template>
              <span v-else class="drill-ok">本条全中</span>
            </div>
          </div>
        </div>
        <div class="study-actions drill-actions">
          <button type="button" class="study-button study-button--primary" @click="checkDrill(exercise)">对照采分点</button>
          <span v-if="drillAnswer(exercise).hit !== undefined" class="drill-score" role="status">命中 {{ drillAnswer(exercise).hit }}%</span>
        </div>
        <div class="drill-selfbar">
          <span class="drill-self-label">自评：</span>
          <button type="button" v-for="opt in [{ v: 'red', t: '看红字打全了' }, { v: 'blind', t: '不看红字也能打全' }, { v: 'miss', t: '对照后仍有漏项' }]" :key="opt.v"
            class="drill-chip" :class="{ on: drillAnswer(exercise).self === opt.v }" @click="setDrillSelf(exercise, opt.v)">{{ opt.t }}</button>
        </div>
        <p v-if="message" class="case-copy-hint" role="status">{{ message }}</p>
      </div>
    </section>
  </template>
</template>

<style scoped>
.study-row.case-row {
  flex-wrap: nowrap;
}

.case-row > div {
  min-width: 0;
}

.case-count {
  margin-left: 8px;
  color: var(--text-muted, #888);
  font-size: 13px;
  font-weight: 400;
}

.case-group {
  margin-left: 8px;
  padding: 1px 9px;
  border-radius: 999px;
  background: var(--surface-3, #eef1f5);
  color: var(--text-muted, #78808c);
  font-size: 12px;
  white-space: nowrap;
}

/* 合并成一张表后，靠这个小胶囊把「计算题专项」挑出来。 */
.case-group[data-group='计算题专项'] {
  background: var(--hint-bg, #eef4ff);
  color: var(--hint-ink, #2c4a85);
}

.case-list-tip {
  margin: 0 0 12px;
  color: var(--text-muted, #888);
  font-size: 13px;
}

.case-actions {
  margin-top: 14px;
}

.case-copy-hint {
  margin: 8px 0 0;
  color: #1a7f37;
  font-size: 13px;
}

/* 案例分析题面：卷面样式（白纸细框、无重阴影）＋宋体大字距，贴近机考阅读体验 */
.case-paper {
  padding: 30px 38px 34px;
  border-color: var(--line-strong);
  border-radius: 6px;
  box-shadow: none;
}

.case-paper h2 {
  margin: 0 0 18px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line-strong);
  font-size: 17px;
  font-weight: 700;
  letter-spacing: .02em;
}

.case-paper h3 {
  margin: 22px 0 10px;
  font-size: 15px;
  font-weight: 700;
}

.case-paper .case-scenario,
.case-paper .case-question,
.case-paper .case-answer {
  font-family: "Songti SC", "STSong", "SimSun", "Noto Serif SC", serif;
}

.case-paper .case-scenario {
  margin: 0 0 20px;
  color: var(--text);
  font-size: 18px;
  line-height: 2;
  text-indent: 2em;
  text-align: justify;
}

.case-paper .case-question {
  display: block;
  margin: 0 0 14px;
  padding-top: 16px;
  border-top: 1px dashed var(--line-strong);
  color: var(--text);
  font-size: 18px;
  font-weight: 700;
  line-height: 1.95;
}

.case-paper .case-answer {
  min-height: 260px;
  padding: 16px 18px;
  border-radius: 6px;
  font-size: 17px;
  line-height: 2;
}

/* 展开解析后作答框转只读并收窄，让采分点不用滚很远就能看到 */
.case-paper .case-answer:read-only {
  min-height: 0;
  background: var(--surface-3, #f7f9fa);
}

.case-paper .study-check {
  font-size: 16px;
  font-weight: 400;
  line-height: 1.8;
}

/* 作答方式切换 */
.case-mode-switch {
  display: inline-flex;
  gap: 8px;
  margin: 0 0 18px;
  padding: 3px;
  border: 1px solid var(--line-strong);
  border-radius: 8px;
}
.case-mode-switch button {
  font-family: inherit;
  font-size: 14px;
  padding: 6px 16px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text);
  cursor: pointer;
}
.case-mode-switch button.active {
  background: var(--blue, #409eff);
  color: #fff;
}

/* 句式跟打 */
.case-drill .drill-tip {
  margin: 0 0 16px;
  padding: 10px 14px;
  border-radius: 6px;
  background: var(--hint-bg, #eef4ff);
  color: var(--hint-ink, #2c4a85);
  font-size: 14px;
  line-height: 1.7;
}
.case-drill .drill-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
  padding: 16px 0;
  border-top: 1px dashed var(--line-strong);
  align-items: start;
}
.case-drill .drill-ref {
  font-family: "Songti SC", "STSong", "SimSun", "Noto Serif SC", serif;
  font-size: 16px;
  line-height: 1.9;
}
.case-drill .drill-num {
  display: inline-block;
  min-width: 22px;
  height: 22px;
  line-height: 22px;
  text-align: center;
  margin-right: 8px;
  border-radius: 5px;
  background: #30343b;
  color: #fff;
  font-family: inherit;
  font-size: 12px;
  vertical-align: 2px;
}
.case-drill .drill-key {
  background: var(--red-soft, #fdecea);
  color: var(--red, #c0392b);
  font-weight: 700;
  padding: 1px 3px;
  border-radius: 3px;
}
.case-drill .drill-input {
  width: 100%;
  box-sizing: border-box;
  resize: vertical;
  min-height: 84px;
  padding: 10px 12px;
  border: 1px solid var(--line-strong);
  border-radius: 6px;
  font-family: "Songti SC", "STSong", "SimSun", "Noto Serif SC", serif;
  font-size: 16px;
  line-height: 1.9;
  background: var(--card, #fcfdfd);
  color: var(--text);
}
.case-drill .drill-fb {
  margin-top: 6px;
  font-size: 13px;
}
.case-drill .drill-miss { color: var(--red, #c0392b); }
.case-drill .drill-ok { color: var(--green, #1a7f37); }
.case-drill .drill-actions {
  align-items: center;
  gap: 12px;
}
.case-drill .drill-score {
  color: var(--blue, #409eff);
  font-weight: 700;
}
.case-drill .drill-selfbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
}
.case-drill .drill-self-label { color: var(--text-muted, #888); font-size: 13px; }
.case-drill .drill-chip {
  font-family: inherit;
  font-size: 13px;
  padding: 5px 12px;
  border: 1px solid var(--line-strong);
  border-radius: 20px;
  background: transparent;
  color: var(--text);
  cursor: pointer;
}
.case-drill .drill-chip.on {
  background: var(--blue, #409eff);
  border-color: var(--blue, #409eff);
  color: #fff;
}

@media (max-width: 580px) {
  .case-paper {
    padding: 20px 18px 24px;
  }

  .case-paper .case-scenario,
  .case-paper .case-question {
    font-size: 16.5px;
    line-height: 1.85;
  }

  .case-paper .case-answer {
    min-height: 200px;
    font-size: 16px;
    line-height: 1.85;
  }

  .case-paper .study-check {
    font-size: 15.5px;
  }
  .case-drill .drill-row {
    grid-template-columns: 1fr;
    gap: 10px;
  }
  .case-drill .drill-ref,
  .case-drill .drill-input {
    font-size: 15.5px;
  }
}
</style>
