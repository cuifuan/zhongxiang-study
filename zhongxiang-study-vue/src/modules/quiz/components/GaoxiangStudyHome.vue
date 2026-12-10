<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, Check, DataLine } from '@element-plus/icons-vue'
import type { CaseToday, QuizMode, QuizQuestion, QuizSession, QuizWorkspace } from '@/api/quiz'
import { getCaseToday } from '@/api/quiz'
import { STUDY_DAILY_GOAL, STUDY_PLAN_TARGETS, STUDY_SECTION_SEPARATOR } from '@/modules/quiz/constants/gaoxiang'
import type { StudyView } from '@/modules/quiz/constants/gaoxiang'
import { roundPercent, roundStatus, studyDayCounts, studyGroups } from '@/modules/quiz/utils/gaoxiangReport'

const props = defineProps<{
  view: StudyView
  workspace: QuizWorkspace
  questions: QuizQuestion[]
  busy: boolean
  focusChapter?: string
}>()
const emit = defineEmits<{
  start: [mode: QuizMode, category?: string]
  navigate: [view: StudyView, chapter?: string]
  review: [session: QuizSession]
}>()
const route = useRoute()
const router = useRouter()

const groups = computed(() => studyGroups(props.questions, props.workspace.sessions, props.workspace.wrong))
const groupSummaries = computed(() => groups.value.map(group => {
  const total = group.chapters.length
  const passedCount = group.chapters.filter(chapter => roundStatus(chapter.tests[0]) === '合格').length
  const testedCount = group.chapters.filter(chapter => chapter.tests.length).length
  return { ...group, total, passedCount, testedCount, rate: total ? Math.round(passedCount / total * 100) : 0 }
}))
const chapters = computed(() => groups.value.flatMap(group => group.chapters))
const daily = computed(() => studyDayCounts(props.workspace.sessions, props.workspace.today))
const dailyPeak = computed(() => Math.max(4, ...daily.value.days.map(day => day.answered)))

const shanghaiDate = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
})
function dayOf(value?: string | null) {
  if (!value) return ''
  const time = new Date(value)
  return Number.isNaN(time.getTime()) ? '' : shanghaiDate.format(time)
}
/** 今日作答按模式拆开：错题复测与新知识各算各的，避免一项答完把另一项也点亮。 */
const todayAnswers = computed(() => {
  const today = daily.value.days[daily.value.days.length - 1]?.date ?? ''
  const counts = { fresh: 0, review: 0 }
  for (const session of props.workspace.sessions) {
    for (const item of session.items) {
      if (!item.selectedOption) continue
      if ((dayOf(item.answeredAt) || session.practiceDate) !== today) continue
      if (session.mode === 'wrong' || session.mode === 'chapter_wrong') counts.review += 1
      else counts.fresh += 1
    }
  }
  return counts
})
const caseToday = ref<CaseToday | null>(null)
function loadCaseToday() {
  void getCaseToday().then(value => { caseToday.value = value }).catch(() => { caseToday.value = null })
}
const PLAN_ITEMS = [
  { id: 'fresh', label: '新题／薄弱章 10 题', target: STUDY_PLAN_TARGETS.fresh, count: () => todayAnswers.value.fresh },
  { id: 'review', label: '错题复测 10 题', target: STUDY_PLAN_TARGETS.review, count: () => todayAnswers.value.review },
  { id: 'case', label: '案例小题 1 道（30 分钟）', target: STUDY_PLAN_TARGETS.case, count: () => caseToday.value?.sectionCount ?? 0 },
] as const
const todayDaily = computed(() => props.workspace.sessions.find(
  round => round.mode === 'daily' && round.practiceDate === props.workspace.today,
))
/** 每日 20 题固定队列自己的进度；与「今日全部模式总作答」是两个口径，别混用。 */
const dailyQueue = computed(() => {
  const round = todayDaily.value
  if (!round) return null
  const done = round.items.filter(item => item.selectedOption).length
  return { done, total: round.items.length, finished: round.status === 'finished' || done >= round.items.length }
})
const goalReached = computed(() => daily.value.todayAnswered >= STUDY_DAILY_GOAL)
const dailyLabel = computed(() => {
  const queue = dailyQueue.value
  if (!queue) return '开始今日学习'
  if (queue.finished) return `今日 ${queue.total} 题已完成`
  // 今日目标已达成时按钮不再带队列进度，避免和上面的 20/20 打架。
  return goalReached.value ? '继续刷题' : `继续今日学习（${queue.done}/${queue.total}）`
})
const todayGoalPercent = computed(() => Math.min(100, (daily.value.todayAnswered / STUDY_DAILY_GOAL) * 100))
onMounted(loadCaseToday)
watch(() => props.view, (v) => { if (v === 'report') loadCaseToday() })
const todayRate = computed(() => daily.value.todayAnswered
  ? Math.round((daily.value.todayAnswered - daily.value.todayWrong) / daily.value.todayAnswered * 100)
  : 0)
const weekRate = computed(() => daily.value.answered
  ? Math.round((daily.value.answered - daily.value.wrong) / daily.value.answered * 100)
  : 0)
const todayLabel = computed(() => {
  const [, month, day] = (daily.value.days[daily.value.days.length - 1]?.date ?? '').split('-')
  return month && day ? `${Number(month)} 月 ${Number(day)} 日` : ''
})
const statuses = ['全部', '合格', '未合格', '未测试'] as const
const filter = ref<typeof statuses[number]>('全部')
const testTab = computed(() => route.query.testScope === 'mock' ? 'mock' : 'chapter')
watch(() => props.view, () => {
  filter.value = '全部'
})

function selectTestScope(scope: 'chapter' | 'mock') {
  void router.push({ query: { ...route.query, testScope: scope === 'mock' ? scope : undefined } })
}

function matches(round?: QuizSession) {
  return filter.value === '全部' || roundStatus(round) === filter.value
}
function actionLabel(mode: QuizMode, scope?: string) {
  const active = props.workspace.sessions.some(round =>
    round.mode === mode && (round.category ?? undefined) === scope && round.status === 'active')
  return active ? '继续' : '开始'
}
function chartHeight(value: number) {
  return `${Math.max(0, Math.min(100, value / dailyPeak.value * 100))}%`
}
</script>

<template>
  <div v-if="view === 'report'" class="hub-report">
    <section class="hub-hero hub-hero--plan">
      <div class="hub-hero-copy">
        <p class="hub-eyebrow">学习计划 · {{ todayLabel }}</p>
        <h2 class="hub-hero-title">
          <template v-if="daily.todayAnswered">今天已刷 <em>{{ daily.todayAnswered }}</em> 题，正确率 <em>{{ todayRate }}%</em></template>
          <template v-else>今天还没开始刷题</template>
        </h2>
        <p class="hub-hero-sub">
          <template v-if="daily.todayAnswered">今日答错 <em>{{ daily.todayWrong }}</em> 道 · 错题本 <em>{{ workspace.wrong.length }}</em> 道</template>
          <template v-else>从每日 {{ STUDY_DAILY_GOAL }} 题或随手刷开始，先攒一点数据。</template>
        </p>
      </div>
      <div class="hub-ring" :style="`--ring-value:${todayRate}`" role="img" :aria-label="`今日正确率 ${todayRate}%`">
        <div class="hub-ring-inner"><strong>{{ todayRate }}<small>%</small></strong><span>今日正确率</span></div>
      </div>

      <div class="hub-plan-goal">
        <div class="hub-plan-goal-head">
          <div>
            <h3>今日目标</h3>
            <p>每日 {{ STUDY_DAILY_GOAL }} 题 · 按实际作答自动判定，次日重置</p>
          </div>
          <span class="hub-plan-count">{{ Math.min(daily.todayAnswered, STUDY_DAILY_GOAL) }}/{{ STUDY_DAILY_GOAL }}</span>
        </div>
        <div class="hub-plan-progress" role="progressbar" :aria-valuenow="daily.todayAnswered" aria-valuemin="0" :aria-valuemax="STUDY_DAILY_GOAL" aria-label="每日刷题目标">
          <span :style="{ width: todayGoalPercent + '%' }" />
        </div>
        <ul class="hub-plan-tasks">
          <li v-for="item in PLAN_ITEMS" :key="item.id">
            <label :class="{ 'is-done': item.count() >= item.target }">
              <input class="hub-plan-checkbox" type="checkbox" :checked="item.count() >= item.target" disabled />
              <span class="hub-plan-check" aria-hidden="true">
                <Check v-if="item.count() >= item.target" />
              </span>
              <span class="hub-plan-task-name">{{ item.label }}</span>
              <span class="hub-plan-task-count">{{ Math.min(item.count(), item.target) }}/{{ item.target }}</span>
            </label>
          </li>
        </ul>
        <div class="hub-plan-actions">
          <button type="button" class="hub-btn hub-btn--primary" :disabled="busy" @click="emit('navigate', 'daily')">{{ dailyLabel }}</button>
          <button type="button" class="hub-btn" :disabled="busy" @click="emit('navigate', 'wronground')">
            复习错题<span v-if="workspace.wrong.length" class="hub-btn-count">{{ workspace.wrong.length }}</span>
          </button>
          <button type="button" class="hub-btn" :disabled="busy" @click="emit('navigate', 'case')">练 1 道案例</button>
          <button type="button" class="hub-btn hub-btn--ghost" :disabled="busy" @click="emit('navigate', 'domain')">章节练习</button>
        </div>
        <p v-if="dailyQueue" class="hub-plan-queue">
          每日 {{ STUDY_DAILY_GOAL }} 题队列 <strong>{{ dailyQueue.done }}/{{ dailyQueue.total }}</strong>
          <template v-if="daily.todayAnswered !== dailyQueue.done"> · 今日全部模式已答 <strong>{{ daily.todayAnswered }}</strong> 题</template>
        </p>
      </div>
    </section>

    <div class="hub-kpis">
      <article class="hub-kpi"><p>7 天题量</p><strong>{{ daily.answered }}</strong><small>题</small></article>
      <article class="hub-kpi"><p>7 天答错</p><strong class="is-bad">{{ daily.wrong }}</strong><small>道</small></article>
      <article class="hub-kpi"><p>7 天正确率</p><strong>{{ weekRate }}<small>%</small></strong></article>
    </div>

    <div class="hub-grid hub-grid--split">
      <section class="hub-card hub-chart-card">
        <header class="hub-card-head">
          <div><h2>最近 7 天刷题</h2><p>按实际作答次数统计，同一天重复练习分别计数。</p></div>
          <div class="hub-legend"><span>已刷</span><span class="is-bad">答错</span></div>
        </header>
        <div v-if="daily.answered" class="hub-chart">
          <div
            v-for="(day, index) in daily.days"
            :key="day.date"
            class="hub-chart-day"
            :class="{ 'is-today': index === daily.days.length - 1 }"
            :title="`${day.date} · 已刷 ${day.answered} 题 · 答错 ${day.wrong} 道`"
          >
            <div class="hub-chart-bars">
              <span class="hub-chart-bar" :class="{ 'is-empty': !day.answered }" :style="{ height: chartHeight(day.answered) }"><i v-if="day.answered">{{ day.answered }}</i></span>
              <span class="hub-chart-bar is-bad" :class="{ 'is-empty': !day.wrong }" :style="{ height: chartHeight(day.wrong) }"><i v-if="day.wrong">{{ day.wrong }}</i></span>
            </div>
            <span class="hub-chart-label">{{ index === daily.days.length - 1 ? '今天' : day.date.slice(5).replace('-', '/') }}</span>
          </div>
        </div>
        <div v-else class="hub-chart-empty">最近 7 天还没有作答记录，刷几道题这里就有图了。</div>
        <p class="hub-chart-total">
          7 天共 <strong>{{ daily.answered }}</strong> 题 · 答错 <strong class="is-bad">{{ daily.wrong }}</strong> 道<template v-if="daily.answered"> · 正确率 {{ weekRate }}%</template>
        </p>
      </section>
    </div>

  </div>

  <div v-else class="hub-view">
    <template v-if="view === 'tests'">
      <div class="hub-segment" role="group" aria-label="测试范围">
        <button type="button" :aria-pressed="testTab === 'chapter'" @click="selectTestScope('chapter')">模块测 / 章测</button>
        <button type="button" :aria-pressed="testTab === 'mock'" @click="selectTestScope('mock')">模拟测试</button>
      </div>
      <div v-if="testTab === 'chapter'" class="hub-chips" role="group" aria-label="合格状态">
        <span>合格状态</span>
        <button v-for="status in statuses" :key="status" type="button" class="hub-chip-btn" :aria-pressed="filter === status" @click="filter = status">{{ status }}</button>
      </div>
      <section v-else class="hub-card hub-daily">
        <div class="hub-daily-copy">
          <p class="hub-eyebrow">综合知识</p>
          <h2>模拟测试</h2>
          <p>从现有题库抽取最多 75 题，交卷后查看报告。</p>
        </div>
        <button type="button" class="hub-btn hub-btn--primary" :disabled="busy || !questions.length" @click="emit('start', 'mock')">
          {{ actionLabel('mock') }}模测 <ArrowRight aria-hidden="true" />
        </button>
      </section>
      <p v-if="testTab === 'chapter' && !groupSummaries.some(group => matches(group.test) || group.chapters.some(chapter => matches(chapter.tests[0])))" class="hub-empty">没有符合筛选条件的模块或章节。</p>
    </template>

    <p v-if="view === 'wrong' && !workspace.wrong.length" class="hub-empty hub-empty--card">错题本是空的。</p>
    <p v-else-if="view === 'wrong'" class="hub-card hub-note">错题在答错之后的两个不同日期，于错题重练或测试中答对，即从错题本移出。原作答仍可回看。</p>

    <div v-if="view !== 'tests' || testTab === 'chapter'" class="hub-group-list">
      <template v-for="group in groupSummaries" :key="group.name">
        <section
          v-if="view === 'wrong' ? group.chapters.some(chapter => chapter.wrong) : view !== 'tests' || matches(group.test) || group.chapters.some(chapter => matches(chapter.tests[0]))"
          class="hub-card hub-group-card"
        >
          <details :open="focusChapter ? group.chapters.some(chapter => chapter.name === focusChapter) : view !== 'tests' || filter !== '全部'">
            <summary class="hub-group-summary">
              <span class="hub-group-title">
                <strong>{{ group.name }}</strong>
                <small>{{ group.chapters.length }} 章<template v-if="view === 'tests'"> · {{ roundStatus(group.test) }}</template></small>
              </span>
              <span class="hub-group-progress" aria-hidden="true"><i :style="{ width: group.rate + '%' }" /></span>
              <span class="hub-chevron" aria-hidden="true" />
            </summary>

            <div v-if="view === 'tests' && matches(group.test)" class="hub-module-row">
              <div class="hub-module-copy"><strong>模块测</strong><small>{{ group.test ? `最近成绩 ${roundPercent(group.test)}%` : '从模块内各章抽题' }}</small></div>
              <button type="button" class="hub-btn hub-btn--small" :disabled="busy || !group.chapters.length" @click="emit('start', 'module_test', group.name)">
                {{ actionLabel('module_test', group.name) }}模块测 <ArrowRight aria-hidden="true" />
              </button>
            </div>

            <template v-for="chapter in group.chapters" :key="chapter.name">
              <div v-if="view === 'wrong' ? chapter.wrong : view !== 'tests' || matches(chapter.tests[0])" class="hub-chapter" :class="{ 'study-focus': focusChapter === chapter.name }">
                <div class="hub-chapter-row">
                  <div class="hub-chapter-copy">
                    <strong>{{ chapter.name }}</strong>
                    <small v-if="view === 'wrong'">{{ chapter.wrong }} 道错题 · {{ roundStatus(chapter.tests[0]) }}</small>
                    <small v-else-if="view === 'tests'">{{ roundStatus(chapter.tests[0]) }}<template v-if="chapter.tests[0]"> · 最近 {{ roundPercent(chapter.tests[0]) }}% · {{ chapter.tests.length }} 次</template></small>
                    <small v-else>{{ chapter.count }} 题 · {{ chapter.sections.size }} 个知识点</small>
                  </div>
                  <div v-if="chapter.tests[0] && view !== 'wrong'" class="hub-chapter-meter" aria-hidden="true"><i :style="{ width: roundPercent(chapter.tests[0]) + '%' }" /></div>
                  <div class="hub-chapter-actions">
                    <button v-if="view === 'tests'" type="button" class="hub-btn hub-btn--small" :disabled="busy" @click="emit('start', 'chapter_test', chapter.name)">
                      {{ actionLabel('chapter_test', chapter.name) }}章测 <ArrowRight aria-hidden="true" />
                    </button>
                    <button v-if="view === 'tests' && chapter.tests[0]" type="button" class="hub-btn hub-btn--small hub-btn--ghost" @click="emit('review', chapter.tests[0])">答题报告</button>
                    <button v-if="view === 'domain' || view === 'wrong'" class="hub-btn hub-btn--small hub-btn--primary" :disabled="busy" @click="emit('start', 'chapter', chapter.name)">{{ actionLabel('chapter', chapter.name) }}章练</button>
                    <button v-if="chapter.wrong && (view === 'domain' || view === 'wrong')" class="hub-btn hub-btn--small" :disabled="busy" @click="emit('start', 'chapter_wrong', chapter.name)">练本章错题</button>
                  </div>
                </div>
                <details v-if="view === 'domain' && chapter.sections.size" class="hub-sections" :open="focusChapter === chapter.name">
                  <summary>按知识点练习</summary>
                  <div v-for="[section, count] in chapter.sections" :key="section" class="hub-section-row">
                    <div><strong>{{ section }}</strong><small>{{ count }} 题</small></div>
                    <button class="hub-btn hub-btn--small" :disabled="busy" @click="emit('start', 'section', `${chapter.name}${STUDY_SECTION_SEPARATOR}${section}`)">{{ actionLabel('section', `${chapter.name}${STUDY_SECTION_SEPARATOR}${section}`) }}节练</button>
                  </div>
                </details>
              </div>
            </template>
          </details>
        </section>
      </template>
    </div>
  </div>
</template>
