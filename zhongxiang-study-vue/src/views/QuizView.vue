<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Check, Clock, Collection, DataLine, EditPen, Grid, List, Menu, Notebook, Reading, Search, Setting, Tickets, Warning } from '@element-plus/icons-vue'
import GaoxiangTaskHistory from '@/modules/quiz/components/GaoxiangTaskHistory.vue'
import GaoxiangStudyHome from '@/modules/quiz/components/GaoxiangStudyHome.vue'
import GaoxiangExplanationEditor from '@/modules/quiz/components/GaoxiangExplanationEditor.vue'
import { QUIZ_EXPLANATION_PERMISSION } from '@/modules/quiz/constants/admin'
import { fetchStudyPermissions } from '@/api/access'
import { GAOXIANG_STUDY_PATH, QUIZ_ADMIN_PAGE_PATH } from '@/modules/quiz/constants/routes'
import { MNEMONIC_PATH } from '@/modules/quiz/constants/mnemonic'
import { ZHONGXIANG_VOCABULARY_PATH, ZHONGXIANG_VOCABULARY_TITLE } from '@/modules/quiz/constants/vocabulary'
import GaoxiangWriting from '@/modules/quiz/components/GaoxiangWriting.vue'
import { QUICK_PRACTICE_MODE, STUDY_NAVIGATION, STUDY_SUBJECTS, STUDY_TEST_MODES, STUDY_PASS_PERCENT, HIDDEN_VIEW_LABELS } from '@/modules/quiz/constants/gaoxiang'
import type { StudyView } from '@/modules/quiz/constants/gaoxiang'
import { roundPercent, roundStatus, studyDayCounts } from '@/modules/quiz/utils/gaoxiangReport'
import { plainQuestionExplanation } from '@/modules/quiz/utils/questionExplanation'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import QuizQuestionCard from '@/components/QuizQuestionCard.vue'
import ThemeSwitch from '@/shared/components/ThemeSwitch.vue'
import { answerQuiz, clearQuizWrong, finishQuiz, getQuizQuestions, getQuizWorkspace, importQuizLegacy, moveQuiz, restartQuiz, startQuiz } from '@/api/quiz'
import type { QuizMode, QuizQuestion, QuizSession, QuizWorkspace } from '@/api/quiz'
import '@/assets/styles/quiz.css'
import '@/modules/quiz/styles/gaoxiangStudy.css'
import '@/modules/quiz/styles/gaoxiangButtons.css'

const questions = ref<QuizQuestion[]>([])
const state = ref<QuizWorkspace>()
const route = useRoute()
const router = useRouter()
const vocabularyView = computed(() => route.path === ZHONGXIANG_VOCABULARY_PATH)
const mnemonicView = computed(() => route.path === MNEMONIC_PATH)
/** 由 RouterView 承载的子页面（词汇、助记词）：保留侧边栏与顶栏，不跑题库加载流程。 */
const childView = computed(() => vocabularyView.value || mnemonicView.value)
const studyViews: StudyView[] = [
  ...STUDY_SUBJECTS.map(subject => subject.key),
  ...STUDY_NAVIGATION.flatMap(group => group.items.map(item => item.key)),
  // 侧边栏已无「测试」分组，但课程大纲与章节练习里的章测入口仍会跳到这个视图。
  'tests',
  'daily',
  // 错题重练：与每日 20 题共用同一套答题舞台 UI，只换题源与文案。
  'wronground',
]
function viewFromRoute(): StudyView {
  // 学习计划是首页：不带 view 参数时进学习计划，随手刷等其余视图一律显式带参。
  return studyViews.find(key => key === route.query.view) ?? 'report'
}
function chapterFromRoute() {
  return typeof route.query.chapter === 'string' ? route.query.chapter : undefined
}
const view = ref<StudyView>(viewFromRoute())
const focusChapter = ref(chapterFromRoute())
const studyPage = ref<HTMLElement>()
const showStudyTools = ref(false)
const subjectIcons = { quick: List, case: Tickets, essay: EditPen }
const navIcons = {
  vocabulary: Notebook,
  report: DataLine,
  history: Clock,
  wrong: Warning,
  daily: Reading,
  domain: Grid,
  admin: Setting,
  mnemonic: Collection,
}
/** 学习计划已提到导航第一位单独渲染，分组里不再重复出现。 */
const navGroups = computed(() => STUDY_NAVIGATION.map(group => ({
  ...group,
  items: group.items.filter(entry => entry.key !== 'report'),
})))
const reviewFilter = ref<'wrong' | 'all'>('wrong')
const reviewTopic = ref('')
const showWrongQuestions = ref(false)
const selectedId = ref<number>()
const quickCursor = ref(0)
const busy = ref(false)
const loading = ref(true)
const error = ref('')
const notice = ref('')
const legacy = ref<unknown>()
const legacyRaw = ref('')
const showLegacy = ref(false)
const exportDialog = ref<HTMLDialogElement>()
const lookupDialog = ref<HTMLDialogElement>()
const lookupInput = ref<HTMLInputElement>()
const lookupText = ref('')
const lookupCode = ref('')
const lookupError = ref('')
const canEditExplanation = ref(false)
const exportText = ref('')
const previousTitle = document.title
const byCode = computed(() => new Map(questions.value.map(q => [q.code, q])))
const wrongTimesByCode = computed(() => new Map((state.value?.wrong ?? []).map(w => [w.code, w.count])))
const foundQuestion = computed(() => byCode.value.get(lookupCode.value))
const session = computed(() => state.value?.sessions.find(s => s.id === selectedId.value))
/** 只有科目本身的高亮算「科目视图」；每日 20 题与章节练习现在各自有侧栏入口，不再蹭科目一的亮条。 */
const activeSubject = computed(() => {
  if (view.value === 'case' || view.value === 'essay') {
    return view.value === 'essay' ? 'essay' : 'case'
  }
  return view.value === QUICK_PRACTICE_MODE ? QUICK_PRACTICE_MODE : undefined
})
/** 查题号只在科目一相关页面可用（含每日队列与章节练习）。 */
const canLookup = computed(() =>
  (view.value === QUICK_PRACTICE_MODE || view.value === 'daily' || view.value === 'domain' || view.value === 'tests')
  && !isTest.value)
const quickView = computed(() => view.value === QUICK_PRACTICE_MODE)
/** 每日 20 题与错题重练共用同一套全屏答题舞台（无侧栏、不整页滚动）。 */
const stageView = computed(() => view.value === 'daily' || view.value === 'wronground')
/** 舞台眉标：错题轮用「错题重练」，每日队列用「每日 N 题」。 */
const stageLabel = computed(() => (session.value?.mode === 'wrong' ? '错题重练' : '每日'))
const item = computed(() => session.value?.items[quickView.value ? quickCursor.value : session.value.cursor])
const question = computed(() => item.value && byCode.value.get(item.value.code))
const answered = computed(() => session.value?.items.filter(i => i.selectedOption).length ?? 0)
const right = computed(() => session.value?.items.filter(i => i.isCorrect).length ?? 0)
/** 每日 20 题／错题重练的收尾总结：按章节分「已复测掌握」与「仍然薄弱」，再取最易混淆的知识点。 */
const dailySummary = computed(() => {
  const weak = new Map<string, number>()
  const held = new Map<string, number>()
  const topics = new Map<string, number>()
  const round = session.value
  if (round && (round.mode === 'daily' || round.mode === 'wrong')) {
    for (const answer of round.items) {
      if (!answer.selectedOption) continue
      const question = byCode.value.get(answer.code)
      if (!question) continue
      const target = answer.isCorrect ? held : weak
      target.set(question.category, (target.get(question.category) ?? 0) + 1)
      const topic = question.subcategory?.trim()
      if (!answer.isCorrect && topic && topic !== 'other') {
        topics.set(topic, (topics.get(topic) ?? 0) + 1)
      }
    }
  }
  const rank = (map: Map<string, number>) => [...map.entries()]
    .sort((left, other) => other[1] - left[1])
    .map(([name, count]) => ({ name, count }))
  return { weak: rank(weak), held: rank(held), topics: rank(topics) }
})
const isTest = computed(() => !!session.value && STUDY_TEST_MODES.has(session.value.mode))
const quickRound = computed(() => session.value?.mode === QUICK_PRACTICE_MODE)
const reviewing = computed(() => !quickView.value && (session.value?.status === 'finished' || quickRound.value))
const reviewableItems = computed(() => {
  const items = session.value?.items ?? []
  return quickRound.value ? items.filter(answer => answer.selectedOption) : items
})
const wrongItems = computed(() => reviewableItems.value.filter(answer => !answer.isCorrect))
const reviewTopics = computed(() => {
  const topics = new Map<string, number>()
  for (const answer of wrongItems.value) {
    const topic = reviewItemTopic(answer.code)
    topics.set(topic, (topics.get(topic) ?? 0) + 1)
  }
  return topics
})
const reviewItems = computed(() => {
  if (reviewFilter.value === 'all') {
    return reviewableItems.value
  }
  return wrongItems.value.filter(answer => !reviewTopic.value || reviewItemTopic(answer.code) === reviewTopic.value)
})
const todayStat = computed(() => state.value ? studyDayCounts(state.value.sessions, state.value.today) : undefined)
const todayRate = computed(() => todayStat.value?.todayAnswered
  ? Math.round((todayStat.value.todayAnswered - todayStat.value.todayWrong) / todayStat.value.todayAnswered * 100)
  : 0)
const currentTitle = computed(() => {
  if (quickView.value) {
    return '选择题'
  }
  if (session.value) {
    return reviewing.value ? `答题报告 · ${session.value.title}` : session.value.title
  }
  if (view.value === 'daily') {
    return '每日 20 题'
  }
  if (view.value === 'wronground') {
    return '错题重练'
  }
  if (view.value === 'report') {
    return '我的学习计划'
  }
  const subject = STUDY_SUBJECTS.find(entry => entry.key === view.value)
  if (subject) {
    return subject.label
  }
  return HIDDEN_VIEW_LABELS[view.value]
    ?? STUDY_NAVIGATION.flatMap(group => [...group.items]).find(item => item.key === view.value)?.label
})

async function loadExplanationPermission() {
  try {
    canEditExplanation.value = (await fetchStudyPermissions()).includes(QUIZ_EXPLANATION_PERMISSION)
  } catch {
    canEditExplanation.value = false
  }
}

function findQuestion() {
  const text = lookupText.value.normalize('NFKC').trim().toUpperCase()
  const sequence = /^(?:GX)?(\d+)$/.exec(text)?.[1]
  lookupCode.value = byCode.value.has(text) ? text : ''
  if (!lookupCode.value && sequence) {
    const number = sequence.replace(/^0+(?=\d)/, '')
    lookupCode.value = questions.value.find(entry => /^GX0*(\d+)$/.exec(entry.code)?.[1] === number)?.code ?? ''
  }
  lookupError.value = lookupCode.value ? '' : '没有找到这个题号。可输入 GX016 或 16。'
}

async function openLookup() {
  lookupText.value = ''
  lookupCode.value = ''
  lookupError.value = ''
  lookupDialog.value?.showModal()
  await nextTick()
  lookupInput.value?.focus()
}

function applyExplanation(updated: QuizQuestion) {
  const existing = byCode.value.get(updated.code)
  if (existing) {
    existing.explanation = updated.explanation
  }
}

function reviewItemTopic(code: string) {
  const question = byCode.value.get(code)
  return question?.subcategory || question?.category || '其他'
}

async function act(task: () => Promise<QuizWorkspace>): Promise<boolean> {
  if (busy.value) return false
  busy.value = true; error.value = ''; notice.value = ''
  try { state.value = await task(); return true }
  catch (e) { error.value = e instanceof Error ? e.message : '请求失败，请重试'; return false }
  finally { busy.value = false }
}
function dailySession() { return state.value?.sessions.find(s => s.mode === 'daily' && s.practiceDate === state.value?.today) }
/** 进行中的错题重练轮次：只续接当天的，隔天遗留的旧轮会被后端废弃并重新抽题。 */
function wrongSession() { return state.value?.sessions.find(s => s.mode === 'wrong' && s.status === 'active' && s.practiceDate === state.value?.today) }
async function openDaily() {
  if (!state.value || showLegacy.value || busy.value) {
    return
  }
  let daily = dailySession()
  if (!daily && await act(() => startQuiz('daily'))) {
    daily = dailySession()
  }
  if (daily) {
    openRound(daily)
  }
}
/** 错题重练沿用每日 20 题同一套舞台 UI：续接进行中的错题轮，否则向后台要 10 道随机错题。 */
async function openWrongRound() {
  if (!state.value || showLegacy.value || busy.value) {
    return
  }
  let round = wrongSession()
  if (!round && await act(() => startQuiz('wrong'))) {
    round = wrongSession()
  }
  if (round) {
    openRound(round)
  }
}

function openRound(round: QuizSession) {
  selectedId.value = round.id
  const items = round.mode === QUICK_PRACTICE_MODE ? round.items.filter(answer => answer.selectedOption) : round.items
  reviewFilter.value = items.every(answer => answer.isCorrect) ? 'all' : 'wrong'
  reviewTopic.value = ''
  void nextTick(() => window.scrollTo({ top: 0, behavior: 'instant' }))
}

function showNextQuickQuestion(): boolean {
  const active = state.value?.sessions.find(round => round.mode === QUICK_PRACTICE_MODE && round.status === 'active')
  const next = active?.items.findIndex(answer => !answer.selectedOption && byCode.value.has(answer.code)) ?? -1
  if (!active || next < 0) {
    return false
  }
  quickCursor.value = next
  openRound(active)
  return true
}

async function openQuickPractice() {
  if (!state.value || busy.value || showLegacy.value || !questions.value.length || showNextQuickQuestion()) {
    return
  }
  if (await act(() => startQuiz(QUICK_PRACTICE_MODE)) && quickView.value) {
    showNextQuickQuestion()
  }
}

async function navigate(next: StudyView, chapter?: string) {
  if (busy.value && !childView.value) {
    return
  }
  const target = {
    path: GAOXIANG_STUDY_PATH,
    query: { view: next === 'report' ? undefined : next, chapter },
  }
  if (router.resolve(target).fullPath === route.fullPath) {
    await showStudyView(next, chapter)
    return
  }
  await router.push(target)
}

async function showStudyView(next: StudyView, chapter?: string) {
  showStudyTools.value = false
  view.value = next
  focusChapter.value = chapter
  selectedId.value = undefined
  if (next === QUICK_PRACTICE_MODE) {
    await openQuickPractice()
  } else if (next === 'daily') {
    await openDaily()
  } else if (next === 'wronground') {
    await openWrongRound()
  } else {
    await nextTick()
    if (chapter) {
      studyPage.value?.querySelector('.study-focus')?.scrollIntoView({ block: 'start', behavior: 'instant' })
    } else {
      window.scrollTo({ top: 0, behavior: 'instant' })
    }
  }
}

async function start(mode: QuizMode, category?: string) {
  const active = state.value?.sessions.find(round =>
    round.mode === mode && (round.category ?? undefined) === category && round.status === 'active')
  if (active) {
    openRound(active)
    return
  }
  if (await act(() => startQuiz(mode, category))) {
    const round = state.value?.sessions.find(round =>
      round.mode === mode && (round.category ?? undefined) === category && round.status === 'active')
    if (round) {
      openRound(round)
    }
  }
}
async function choose(key: string) {
  if (!session.value || session.value.status !== 'active' || !item.value) {
    return
  }
  if (!isTest.value && item.value.selectedOption) {
    return
  }
  const id = session.value.id, code = item.value.code
  await act(() => answerQuiz(id, code, key))
}
async function move(delta: number) {
  if (!session.value) return
  const cursor = session.value.cursor + delta
  if (cursor < 0 || cursor >= session.value.items.length) return
  await act(() => moveQuiz(session.value!.id, cursor))
}
/** 答题卡跳题：只在进行中的轮次可用，直接把游标挪到指定题号。 */
async function jump(index: number) {
  if (!session.value || session.value.status !== 'active' || busy.value) return
  if (index === session.value.cursor) return
  await act(() => moveQuiz(session.value!.id, index))
}
async function finish() {
  if (!session.value) return
  const remaining = session.value.items.length - answered.value
  if (remaining && !confirm(`还有 ${remaining} 题没答，确定结束本轮？`)) return
  const round = session.value
  if (await act(() => finishQuiz(round.id)) && session.value) {
    openRound(session.value)
  }
}
async function clearWrong() {
  if (!confirm('清空错题本？练习历史与答对记录会保留。')) return
  await act(clearQuizWrong)
}
/** 舞台「再练一轮」：每日队列与错题轮各自重开，并选回对应的新会话。 */
async function restartStage() {
  const round = session.value
  if (!round) return
  if (await act(() => restartQuiz(round.id))) {
    selectedId.value = (round.mode === 'wrong' ? wrongSession() : dailySession())?.id
  }
}
async function retest() {
  const round = session.value
  if (round) {
    await start(round.mode, round.category ?? undefined)
  }
}
function download(text: string, filename: string) {
  const url = URL.createObjectURL(new Blob([text], { type: 'text/plain;charset=utf-8' }))
  const a = document.createElement('a'); a.href = url; a.download = filename; a.click(); URL.revokeObjectURL(url)
}
function exportSession() {
  if (!session.value) return
  const s = session.value
  const items = reviewableItems.value
  exportText.value = [`软考中项 · ${s.title} · ${s.practiceDate}`, `已答 ${answered.value}/${items.length}，答对 ${right.value}`, '', ...items.map((i, n) => {
    const q = byCode.value.get(i.code)
    return `${n + 1}. ${i.code} ${q?.sourceRef ?? ''}\n${q?.stem ?? ''}\n${q?.options.map(o => o.optionKey + ' ' + o.content).join('\n') ?? ''}\n我的选择 ${i.selectedOption ?? '未答'}；答案 ${i.correctOption}；${i.selectedOption ? i.isCorrect ? '对' : '错' : '未答'}\n解析：${plainQuestionExplanation(q?.explanation ?? '')}\n`
  })].join('\n')
  exportDialog.value?.showModal()
}
async function copyExport() {
  try { await navigator.clipboard.writeText(exportText.value); notice.value = '已复制作答' }
  catch { notice.value = '复制失败，可选中文本复制或下载' }
}
function readLegacy() {
  try {
    legacyRaw.value = localStorage.getItem('fuan.gaoxiang.quiz.v1') ?? ''
    if (!legacyRaw.value) return
    const old = JSON.parse(legacyRaw.value)
    if (old?.version === 1 && (old.history?.length || Object.keys(old.wrong ?? {}).length || old.daily?.ids?.length || old.domain?.ids?.length)) {
      legacy.value = old; showLegacy.value = !state.value?.hasData
    }
  } catch { notice.value = '旧页记录无法读取；原数据未改动，可用文件导入。' }
}
async function importOld() {
  if (!legacy.value) return
  if (await act(() => importQuizLegacy(legacy.value))) {
    showLegacy.value = false
    await navigate(QUICK_PRACTICE_MODE)
    notice.value = '旧页记录已导入，浏览器原记录仍保留。'
  }
}
async function importFile(event: Event) {
  const input = event.target as HTMLInputElement, file = input.files?.[0]
  if (!file) return
  try {
    if (file.size > 2_000_000) throw new Error('记录文件过大')
    const text = await file.text(), parsed: unknown = JSON.parse(text)
    legacyRaw.value = text; legacy.value = parsed; showLegacy.value = true
  } catch { error.value = '请选择有效的旧页 JSON 记录文件' }
  input.value = ''
}
async function skipImport() {
  if (!confirm('确定暂时跳过导入？开始新的选择题练测后，当前账号将无法再一键导入。')) {
    return
  }
  showLegacy.value = false
  await navigate(QUICK_PRACTICE_MODE)
}
async function load() {
  loading.value = true; error.value = ''
  try {
    const [bank, workspace] = await Promise.all([getQuizQuestions(), getQuizWorkspace()])
    questions.value = bank
    state.value = workspace
    readLegacy()
    if (!childView.value) {
      await showStudyView(viewFromRoute(), chapterFromRoute())
    }
  } catch (e) { error.value = e instanceof Error ? e.message : '加载失败，请重试' }
  finally { loading.value = false }
}
/** 正在输入或编辑文字的元素：表单控件与 contenteditable（如「修改解析」编辑器）。 */
function isTypingTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false
  if (target instanceof HTMLInputElement || target instanceof HTMLTextAreaElement || target instanceof HTMLButtonElement || target instanceof HTMLSelectElement) return true
  // isContentEditable 对 contenteditable 的后代节点同样为 true；closest 兜底。
  return target.isContentEditable || Boolean(target.closest('[contenteditable="true"]'))
}
function keydown(e: KeyboardEvent) {
  if (childView.value || e.ctrlKey || e.metaKey || e.altKey || isTypingTarget(e.target) || exportDialog.value?.open || lookupDialog.value?.open || busy.value || showLegacy.value || !session.value) return
  const key = e.key.toUpperCase()
  if (quickView.value && key === 'ARROWRIGHT' && item.value?.selectedOption) {
    e.preventDefault()
    void openQuickPractice()
    return
  }
  if (session.value.status !== 'active') {
    return
  }
  if (['A', 'B', 'C', 'D'].includes(key)) { e.preventDefault(); void choose(key) }
  if (quickView.value) {
    return
  }
  if (e.key === 'ArrowRight') { e.preventDefault(); void move(1) }
  if (e.key === 'ArrowLeft') { e.preventDefault(); void move(-1) }
}
function loadStudy() {
  void load()
  void loadExplanationPermission()
}

watch([() => route.path, () => route.query.view, () => route.query.chapter, () => route.query.testScope], (_current, _previous, onCleanup) => {
  showStudyTools.value = false
  if (route.path !== GAOXIANG_STUDY_PATH) {
    return
  }
  if (!state.value) {
    view.value = viewFromRoute()
    focusChapter.value = chapterFromRoute()
    if (!loading.value) {
      loadStudy()
    }
    return
  }
  if (busy.value) {
    // 浏览器前进、后退时，等当前答题操作结束再恢复目标页面。
    const stop = watch(busy, async () => {
      await nextTick()
      if (route.path === GAOXIANG_STUDY_PATH && !busy.value) {
        await showStudyView(viewFromRoute(), chapterFromRoute())
      }
    }, { once: true })
    onCleanup(stop)
    return
  }
  void showStudyView(viewFromRoute(), chapterFromRoute())
})
onMounted(() => {
  document.addEventListener('keydown', keydown)
  if (childView.value) {
    loading.value = false
  } else {
    loadStudy()
  }
})
onBeforeUnmount(() => { document.title = previousTitle; document.removeEventListener('keydown', keydown) })
</script>

<template>
  <div ref="studyPage" class="quiz-page gaoxiang-study" :class="{ 'is-daily': stageView }">
    <header class="hub-topbar">
      <div class="hub-topbar-inner">
        <div class="hub-brand">
          <span class="hub-brand-mark"><Reading aria-hidden="true" /></span>
          <span class="hub-brand-copy">
            <strong>中项学习中心</strong>
            <small>系统集成项目管理工程师 · 第 3 版</small>
          </span>
        </div>
        <div class="hub-topbar-tools">
          <p v-if="state" class="hub-today">
            <span>今日</span><strong>{{ todayStat?.todayAnswered ?? 0 }}</strong><span>题</span>
            <em v-if="todayStat?.todayAnswered">正确率 {{ todayRate }}%</em>
          </p>
          <ThemeSwitch />
          <button type="button" class="hub-menu-toggle" aria-label="学习导航" :aria-expanded="showStudyTools" aria-controls="gaoxiang-tools" @click="showStudyTools = !showStudyTools">
            <Menu aria-hidden="true" /><span>学习导航</span>
          </button>
        </div>
      </div>
    </header>
    <div class="layout">
      <aside v-if="!stageView" id="gaoxiang-tools" class="hub-sidebar" :class="{ 'is-open': showStudyTools }">
        <nav class="hub-nav" aria-label="中项学习导航">
          <div class="hub-nav-group">
            <button
              type="button"
              class="hub-nav-item"
              :class="{ 'is-active': !childView && view === 'report' }"
              :aria-current="!childView && view === 'report' ? 'page' : undefined"
              :disabled="!childView && (busy || loading || showLegacy)"
              @click="navigate('report')"
            >
              <span class="hub-nav-icon"><component :is="navIcons.report" aria-hidden="true" /></span>
              <span class="hub-nav-text">学习计划</span>
            </button>
          </div>
          <div class="hub-nav-group">
            <p class="hub-nav-label">练习一下</p>
            <button
              v-for="subject in STUDY_SUBJECTS"
              :key="subject.key"
              type="button"
              class="hub-nav-item"
              :class="{ 'is-active': !childView && activeSubject === subject.key }"
              :aria-pressed="!childView && activeSubject === subject.key"
              :disabled="!childView && (busy || loading || showLegacy)"
              @click="(childView || view !== subject.key) && navigate(subject.key)"
            >
              <span class="hub-nav-icon"><component :is="subjectIcons[subject.key]" aria-hidden="true" /></span>
              <span class="hub-nav-text">{{ subject.label }}</span>
            </button>
            <RouterLink
              :to="MNEMONIC_PATH"
              class="hub-nav-item"
              :class="{ 'is-active': mnemonicView }"
              :aria-current="mnemonicView ? 'page' : undefined"
              @click="showStudyTools = false"
            >
              <span class="hub-nav-icon"><component :is="navIcons.mnemonic" aria-hidden="true" /></span>
              <span class="hub-nav-text">口诀速练</span>
            </RouterLink>
          </div>
          <div v-for="group in navGroups" :key="group.title" class="hub-nav-group">
            <p class="hub-nav-label">{{ group.title }}</p>
            <button
              v-for="entry in group.items"
              :key="entry.key"
              class="hub-nav-item"
              :class="{ 'is-active': !childView && view === entry.key }"
              :aria-current="!childView && view === entry.key ? 'page' : undefined"
              :disabled="!childView && (busy || loading || showLegacy)"
              @click="navigate(entry.key)"
            >
              <span class="hub-nav-icon"><component :is="navIcons[entry.key]" aria-hidden="true" /></span>
              <span class="hub-nav-text">{{ entry.label }}</span>
              <span v-if="entry.key === 'wrong' && state?.wrong.length" class="hub-nav-badge">{{ state.wrong.length }}</span>
            </button>
          </div>
          <div class="hub-nav-group">
            <p class="hub-nav-label">题库与工具</p>
            <RouterLink :to="QUIZ_ADMIN_PAGE_PATH" class="hub-nav-item" @click="showStudyTools = false">
              <span class="hub-nav-icon"><component :is="navIcons.admin" aria-hidden="true" /></span>
              <span class="hub-nav-text">题库管理</span>
            </RouterLink>
          </div>
        </nav>
      </aside>

      <main v-if="childView" class="main" :class="{ 'study-vocabulary-main': vocabularyView, 'study-mnemonic-main': mnemonicView }">
        <RouterView />
      </main>
      <main v-else class="main" :aria-busy="busy || loading">
        <header v-if="!(stageView && session)" class="hub-page-head">
          <div class="hub-page-head-copy">
            <p class="hub-eyebrow">软考中项 · 第 3 版</p>
            <h1>{{ currentTitle }}</h1>
            <p v-if="quickView">答完即保存，下次接着刷。</p>
          </div>
          <div v-if="state && canLookup" class="hub-page-head-actions">
            <button type="button" class="hub-btn hub-btn--ghost" :disabled="loading || showLegacy" @click="openLookup"><Search aria-hidden="true" /> 查题号</button>
          </div>
        </header>
        <div v-if="error" class="error-panel" role="alert">{{ error }} <button class="btn" :disabled="busy" @click="load">重新加载</button></div>
        <p v-if="notice" class="notice" role="status">{{ notice }}</p>
        <p v-if="loading" class="empty" role="status">正在加载题库与练测记录…</p>

        <section v-else-if="showLegacy" class="study-panel">
          <h2>接续旧页记录</h2>
          <p>将旧页的每日进度、领域练习、错题本和历史导入当前登录账号。原浏览器记录会保留。</p>
          <div class="actions">
            <button class="btn primary" :disabled="busy" @click="importOld">导入旧页记录</button>
            <button class="btn" @click="download(legacyRaw, '中项旧页记录备份.json')">下载旧记录备份</button>
            <button class="btn ghost" :disabled="busy" @click="skipImport">跳过导入，去刷题</button>
          </div>
        </section>

        <template v-else-if="state">
          <div v-if="session && !quickView" class="study-session-nav study-actions">
            <button type="button" :class="isTest ? 'study-button study-button--quiet study-button--back' : 'btn'" :disabled="busy" @click="navigate(stageView ? 'report' : view, focusChapter)">
              <ArrowLeft v-if="isTest || stageView" aria-hidden="true" /><template v-else>← </template>{{ stageView ? '返回学习计划' : '返回列表' }}
            </button>
            <button v-if="reviewing || !isTest" type="button" :class="isTest ? 'study-button' : 'btn'" @click="exportSession">导出作答</button>
          </div>

          <template v-if="session && reviewing">
            <section class="study-panel study-next study-result">
              <div>
                <h2>本轮得分率 <span>{{ roundPercent(session) }}%</span></h2>
                <p>答对 {{ right }} · 答错 {{ answered - right }}<template v-if="!quickRound"> · 未答 {{ session.items.length - answered }} · 共 {{ session.items.length }} 题</template></p>
                <p v-if="isTest">{{ roundStatus(session) }} · 训练合格线 {{ STUDY_PASS_PERCENT }}%</p>
                <template v-if="(session.mode === 'daily' || session.mode === 'wrong') && answered">
                  <p v-if="dailySummary.held.length">复测已掌握：{{ dailySummary.held.map(entry => `${entry.name} ${entry.count} 题`).join('、') }}</p>
                  <p v-if="dailySummary.weak.length">仍然薄弱：{{ dailySummary.weak.map(entry => `${entry.name} ${entry.count} 题`).join('、') }}</p>
                  <p v-if="dailySummary.topics.length">最易混淆：{{ dailySummary.topics.slice(0, 3).map(entry => entry.name).join('、') }}</p>
                  <p v-if="dailySummary.weak.length">明日优先：先清「{{ dailySummary.weak[0].name }}」的错题，再进新题。</p>
                </template>
              </div>
              <div class="study-actions">
                <button v-if="session.mode === 'daily' || session.mode === 'wrong'" class="btn primary" :disabled="busy" @click="restartStage">再练一轮</button>
                <button v-else-if="quickRound" class="btn primary" @click="navigate(QUICK_PRACTICE_MODE)">继续随手刷</button>
                <button v-else type="button" :class="isTest ? 'study-button study-button--primary' : 'btn primary'" :disabled="busy" @click="retest">{{ isTest ? '再次测试' : '再练一轮' }}</button>
                <button type="button" :class="isTest ? 'study-button' : 'btn'" @click="navigate('report')">学习计划</button>
              </div>
            </section>
            <section class="study-panel">
              <h2>知识短板分析</h2>
              <div class="study-filter" aria-label="回看范围">
                <button type="button" :class="isTest ? 'study-button study-button--filter' : ['btn', { primary: reviewFilter === 'wrong' }]" :aria-pressed="reviewFilter === 'wrong'" @click="reviewFilter = 'wrong'; reviewTopic = ''">{{ quickRound ? '错题' : '错题与未答' }} {{ wrongItems.length }}</button>
                <button type="button" :class="isTest ? 'study-button study-button--filter' : ['btn', { primary: reviewFilter === 'all' }]" :aria-pressed="reviewFilter === 'all'" @click="reviewFilter = 'all'; reviewTopic = ''">全部题目 {{ reviewableItems.length }}</button>
              </div>
              <div v-if="reviewFilter === 'wrong' && reviewTopics.size" class="study-filter">
                <span>知识点</span>
                <button v-for="[topic, count] in reviewTopics" :key="topic" type="button" :class="isTest ? 'study-button study-button--filter' : ['btn', { primary: reviewTopic === topic }]" :aria-pressed="reviewTopic === topic" @click="reviewTopic = reviewTopic === topic ? '' : topic">{{ topic }} · {{ count }}</button>
              </div>
              <p v-if="!reviewItems.length">本轮没有错题或未答题。</p>
              <div v-for="answer in reviewItems" :key="answer.code" class="study-review-item">
                <QuizQuestionCard v-if="byCode.get(answer.code)" :question="byCode.get(answer.code)!" :selected="answer.selectedOption" :answer="answer.correctOption" :wrong-times="wrongTimesByCode.get(answer.code) ?? 0" show-code revealed>
                  <template #count><span class="qcount">第 {{ answer.position + 1 }} 题</span></template>
                  <GaoxiangExplanationEditor v-if="canEditExplanation" :question="byCode.get(answer.code)!" @saved="applyExplanation" />
                </QuizQuestionCard>
                <p v-else>{{ answer.code }} · 题目当前不可用</p>
              </div>
            </section>
          </template>

          <div v-else-if="session && question && item" :class="{ 'quick-question-layout': quickView, 'daily-stage': stageView }">
            <template v-if="stageView">
              <header class="daily-head">
                <div class="daily-head-copy">
                  <p class="daily-eyebrow">{{ stageLabel }} {{ session.items.length }} 题 · {{ session.practiceDate }}</p>
                  <h2>第 {{ session.cursor + 1 }} 题<span> / {{ session.items.length }}</span></h2>
                </div>
                <div class="daily-stats">
                  <div class="daily-stat"><strong>{{ answered }}</strong><small>已答</small></div>
                  <div class="daily-stat"><strong>{{ answered ? Math.round(right / answered * 100) : 0 }}%</strong><small>正确率</small></div>
                </div>
              </header>
              <ol class="daily-track" aria-label="作答进度">
                <li
                  v-for="(entry, index) in session.items"
                  :key="entry.code"
                  :class="{ 'is-current': index === session.cursor, 'is-right': !!entry.selectedOption && entry.isCorrect, 'is-wrong': !!entry.selectedOption && !entry.isCorrect }"
                >
                  <button
                    type="button"
                    :disabled="busy || session.status !== 'active'"
                    :aria-label="`第 ${index + 1} 题${entry.selectedOption ? (entry.isCorrect ? '，已答对' : '，已答错') : '，未答'}`"
                    :aria-current="index === session.cursor ? 'step' : undefined"
                    :title="`第 ${index + 1} 题`"
                    @click="jump(index)"
                  />
                </li>
              </ol>
              <div class="daily-body">
                <section class="card daily-card">
                  <QuizQuestionCard
                    :question="question"
                    :selected="item.selectedOption"
                    :answer="item.correctOption"
                    :wrong-times="wrongTimesByCode.get(item.code) ?? 0"
                    show-code
                    hide-feedback
                    :revealed="!!item.selectedOption || session.status !== 'active'"
                    :busy="busy || !!item.selectedOption || session.status !== 'active'"
                    @choose="choose"
                  />
                </section>
                <aside class="daily-aside" aria-label="解析">
                  <p v-if="!item.selectedOption && session.status === 'active'" class="daily-aside-empty">作答后这里显示解析与选项分析，页面不会往下滚。</p>
                  <QuizQuestionCard
                    v-else
                    :question="question"
                    :selected="item.selectedOption"
                    :answer="item.correctOption"
                    only-feedback
                    :revealed="true"
                  >
                    <GaoxiangExplanationEditor v-if="canEditExplanation && item.selectedOption" :key="question.code" :question="question" @saved="applyExplanation" />
                  </QuizQuestionCard>
                </aside>
              </div>
              <div class="daily-bar">
                <button type="button" class="btn" :disabled="busy || session.cursor === 0" @click="move(-1)">上一题</button>
                <button type="button" class="btn" :disabled="busy || session.cursor + 1 >= session.items.length" @click="move(1)">下一题</button>
                <button v-if="session.status === 'active'" type="button" class="btn primary" :disabled="busy" @click="finish">结束本轮</button>
                <p class="daily-hint">键盘 A / B / C / D 作答 · ← → 翻题 · 点上方色块可直接跳题</p>
              </div>
            </template>
            <template v-else>
              <section class="card" :class="{ 'quick-question': quickView }">
                <QuizQuestionCard
                  :question="question"
                  :selected="item.selectedOption"
                  :answer="item.correctOption"
                  :wrong-times="wrongTimesByCode.get(item.code) ?? 0"
                  show-code
                  :revealed="!isTest && (!!item.selectedOption || session.status !== 'active')"
                  :busy="busy || (!isTest && !!item.selectedOption) || session.status !== 'active'"
                  @choose="choose"
                >
                  <template v-if="!quickView" #meta><span class="pill blue">{{ isTest ? '测试 · 交卷后查看解析' : session.title }}</span></template>
                  <template v-if="!quickView" #count><span class="qcount">第 {{ session.cursor + 1 }} / {{ session.items.length }} 题</span></template>
                  <template v-if="!quickView" #progress><div class="progress"><div class="progress-bar" :style="{ width: answered / session.items.length * 100 + '%' }" /></div></template>
                  <GaoxiangExplanationEditor v-if="canEditExplanation && !isTest && item.selectedOption" :key="question.code" :question="question" @saved="applyExplanation" />
                  <div v-if="quickView && item.selectedOption" class="actions quick-actions">
                    <span class="quick-saved" role="status"><Check aria-hidden="true" /> 作答已保存</span>
                  </div>
                  <div v-else-if="!quickView" class="actions">
                    <button type="button" :class="isTest ? 'study-button' : 'btn'" :disabled="busy || session.cursor === 0" @click="move(-1)">上一题</button>
                    <button type="button" :class="isTest ? 'study-button' : 'btn'" :disabled="busy || session.cursor + 1 >= session.items.length" @click="move(1)">下一题</button>
                    <button v-if="session.status === 'active'" type="button" class="push" :class="isTest ? 'study-button study-button--primary' : 'btn primary'" :disabled="busy" @click="finish">{{ isTest ? '交卷' : '结束本轮' }}</button>
                  </div>
                </QuizQuestionCard>
              </section>
              <button
                v-if="quickView"
                type="button"
                class="btn primary quick-next-button"
                :disabled="busy || !item.selectedOption"
                @click="openQuickPractice"
              >下一题 <ArrowRight aria-hidden="true" /></button>
            </template>
          </div>

          <p v-else-if="session" class="empty">当前题目不可用。</p>

          <section v-else-if="quickView" class="study-panel study-next">
            <p v-if="!questions.length">题库暂无可用题目。</p>
            <button v-else class="btn primary" :disabled="busy" @click="openQuickPractice">继续刷题</button>
          </section>

          <section v-else-if="view === 'daily'" class="study-panel study-next">
            <div><h2>每日 20 题</h2><p>按当天进度继续练习。</p></div>
            <button class="btn primary" :disabled="busy" @click="openDaily">打开每日练习</button>
          </section>

          <section v-else-if="view === 'wronground'" class="study-panel study-next">
            <div>
              <h2>错题重练</h2>
              <p v-if="state.wrong.length">从错题本的 {{ state.wrong.length }} 道里随机抽 10 道。</p>
              <p v-else>错题本是空的，没有可重练的题目。</p>
            </div>
            <button class="btn primary" :disabled="busy || !state.wrong.length" @click="openWrongRound">开始重练</button>
          </section>

          <GaoxiangTaskHistory v-else-if="view === 'history'" :workspace="state" />

          <GaoxiangWriting
            v-else-if="view === 'case' || view === 'essay'"
            :mode="view"
          />

          <template v-else>
            <GaoxiangStudyHome
              :key="view"
              :view="view"
              :workspace="state"
              :questions="questions"
              :busy="busy"
              :focus-chapter="focusChapter"
              @navigate="navigate"
              @start="start"
              @review="openRound"
            />
            <section v-if="view === 'domain' && state.sessions.some(round => round.mode === 'domain' && round.status === 'active')" class="study-panel">
              <h2>未完成的领域练习</h2>
              <button v-for="round in state.sessions.filter(round => round.mode === 'domain' && round.status === 'active')" :key="round.id" class="btn" @click="openRound(round)">继续 {{ round.title }}</button>
            </section>
            <section v-if="view === 'wrong' && state.wrong.length" class="study-panel">
              <div class="study-actions">
                <button class="btn primary" :disabled="busy" @click="start('wrong')">重练全部错题</button>
                <button class="btn" :aria-expanded="showWrongQuestions" @click="showWrongQuestions = !showWrongQuestions">{{ showWrongQuestions ? '收起错题详情' : '查看错题详情' }}</button>
                <button class="btn ghost" :disabled="busy" @click="clearWrong">清空错题本</button>
              </div>
              <template v-if="showWrongQuestions">
                <section v-for="wrong in state.wrong" :key="wrong.code" class="study-review-item">
                  <p>答错 {{ wrong.count }} 次<span v-if="wrong.last"> · 最近 {{ wrong.last }}</span></p>
                  <QuizQuestionCard v-if="byCode.get(wrong.code)" :question="byCode.get(wrong.code)!" :selected="wrong.pick" show-code revealed>
                    <GaoxiangExplanationEditor v-if="canEditExplanation" :question="byCode.get(wrong.code)!" @saved="applyExplanation" />
                  </QuizQuestionCard>
                </section>
              </template>
            </section>
          </template>
          <details v-if="!state.hasData && (view === 'report' || quickView)" class="quick-import">
            <summary>导入旧版记录</summary>
            <label>
              <span>选择 JSON 备份文件</span>
              <input type="file" accept=".json,application/json" :disabled="busy" @change="importFile">
            </label>
          </details>
        </template>
      </main>
    </div>

    <dialog ref="lookupDialog" class="study-lookup-dialog" aria-labelledby="study-lookup-title">
      <div class="dialog-head">
        <h2 id="study-lookup-title">按题号查找</h2>
        <button class="btn ghost" @click="lookupDialog?.close()">关闭</button>
      </div>
      <form class="study-lookup-form" @submit.prevent="findQuestion">
        <input ref="lookupInput" v-model="lookupText" type="search" aria-label="题库题号" placeholder="例如 GX016 或 16" autocomplete="off">
        <button type="submit" class="btn primary" :disabled="!lookupText.trim()">查找</button>
      </form>
      <p v-if="lookupError" class="error-panel" role="alert">{{ lookupError }}</p>
      <QuizQuestionCard v-if="foundQuestion" :key="foundQuestion.code" :question="foundQuestion" :wrong-times="wrongTimesByCode.get(foundQuestion.code) ?? 0" show-code answer-preview revealed>
        <GaoxiangExplanationEditor v-if="canEditExplanation" :question="foundQuestion" @saved="applyExplanation" />
      </QuizQuestionCard>
    </dialog>

    <dialog ref="exportDialog" aria-labelledby="quiz-export-title">
      <div class="dialog-head"><h2 id="quiz-export-title">导出本轮作答</h2><button class="btn ghost" @click="exportDialog?.close()">关闭</button></div>
      <p class="hint">复制给助手批改，或下载保存。</p>
      <textarea :value="exportText" readonly aria-label="本轮作答文本" />
      <div class="dialog-actions"><button class="btn" @click="copyExport">复制</button><button class="btn primary" @click="download(exportText, '中项练习记录.txt')">下载 txt</button></div>
    </dialog>
  </div>
</template>
