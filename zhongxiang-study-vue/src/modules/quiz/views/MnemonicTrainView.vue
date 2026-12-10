<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ArrowRight, Collection, RefreshLeft, Setting } from '@element-plus/icons-vue'
import { DAILY_REASON_LABELS, useMnemonicTrainer } from '@/modules/quiz/composables/useMnemonicTrainer'
import { judgeByHits } from '@/modules/quiz/utils/mnemonicHits'
import { MNEMONIC_MODES, MNEMONIC_STAGE_LABELS } from '@/modules/quiz/constants/mnemonic'
import type { MnemonicMode, MnemonicPhase, MnemonicStatus } from '@/modules/quiz/types/mnemonic'
import MnemonicCard from '@/modules/quiz/components/MnemonicCard.vue'
import MnemonicSetupPanel from '@/modules/quiz/components/MnemonicSetupPanel.vue'
import MnemonicWrongBook from '@/modules/quiz/components/MnemonicWrongBook.vue'
import '@/modules/quiz/styles/mnemonic.css'

const {
  loading,
  error,
  mode,
  stage,
  started,
  finished,
  position,
  busy,
  answering,
  round,
  roundHits,
  roundItems,
  stats,
  masteredPercent,
  wrongItems,
  groupProgress,
  groupKey,
  dailyPlan,
  dailyDone,
  dailyRemaining,
  queue,
  currentItem,
  total,
  items,
  load,
  start,
  startDaily,
  rate,
  saveAnswer,
  previous,
  exit,
  restartWrong,
  resumeDaily,
  resetProgress,
} = useMnemonicTrainer()

const showWrong = ref(false)
const showFree = ref(false)
const cardPhase = ref<MnemonicPhase>('cue')
const cardRef = ref<InstanceType<typeof MnemonicCard> | null>(null)

/** 5-3-1 的浏览阶段只看不写。 */
const needRecall = computed(() => !(mode.value === 'fiveThreeOne' && stage.value === 'browse'))
const modeLabel = computed(() => (
  mode.value === 'daily'
    ? '今日训练'
    : MNEMONIC_MODES.find(option => option.key === mode.value)?.label ?? '训练'
))
const stageLabel = computed(() => (mode.value === 'fiveThreeOne' ? MNEMONIC_STAGE_LABELS[stage.value] : ''))

const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
const todayText = computed(() => {
  const stamp = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
  const [year, month, day] = stamp.split('-').map(Number)
  const week = WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()]
  return `${month} 月 ${day} 日 · ${week}`
})

/** 计划里的条目与原因，页面直接照着渲染。 */
const planRows = computed(() => {
  const rows = dailyPlan.value.map(entry => {
    const item = items.value.find(candidate => candidate.id === entry.id)
    return item === undefined ? null : { ...entry, item }
  }).filter((row): row is NonNullable<typeof row> => row !== null)
  /** 连续相同的组队原因只标一次，十条都写「到期复述」等于没写。 */
  return rows.map((row, index) => ({ ...row, showReason: index === 0 || rows[index - 1].reason !== row.reason }))
})

/** 本轮进度格：只反映这一轮判过的结果，不掺历史状态。 */
const roundJudged = computed(() => {
  const map = new Map<number, MnemonicStatus>()
  roundItems.value.forEach((item, index) => {
    const row = roundHits.value[index]
    if (row !== undefined) {
      map.set(item.id, row.total === 0 ? 'unknown' : judgeByHits(row.hit, row.total))
    }
  })
  return map
})

const trackCells = computed(() => queue.value.map((item, index) => ({
  id: item.id,
  keyword: item.keyword,
  judged: roundJudged.value.get(item.id) ?? null,
  current: index === position.value,
})))

/** 计划构成的一句话说明，说人话，别堆标签。 */
const planDigest = computed(() => {
  const counts: Record<string, number> = {}
  for (const entry of dailyPlan.value) {
    counts[entry.reason] = (counts[entry.reason] ?? 0) + 1
  }
  if (dailyPlan.value.length === 0) {
    return '还没有可练的条目，先去题库做题'
  }
  const parts: string[] = []
  if (counts.due) parts.push(`${counts.due} 条到期该复述了`)
  if (counts.weight) parts.push(`${counts.weight} 条高频考点还没学`)
  if (counts.wrong) parts.push(`${counts.wrong} 条错得多，回头补`)
  if (counts.fresh) parts.push(`${counts.fresh} 条新学`)
  if (counts.keep) parts.push(`${counts.keep} 条巩固`)
  return parts.join(' · ')
})

const planSize = computed(() => dailyPlan.value.length)

const primaryLabel = computed(() => {
  if (dailyRemaining.value > 0) {
    return dailyDone.value === 0 ? `开始今天的 ${dailyRemaining.value} 条` : `接着练，还剩 ${dailyRemaining.value} 条`
  }
  return wrongItems.value.length > 0 ? `今天练完了，复习错题 ${wrongItems.value.length} 条` : '今天的任务清空了'
})

const canStartDaily = computed(() => dailyRemaining.value > 0 || wrongItems.value.length > 0)

/** 结果页命中率：逐条累加，不用平均，长的条目不会被短的带偏。 */
const hitSummary = computed(() => {
  const hit = roundHits.value.reduce((sum, row) => sum + row.hit, 0)
  const all = roundHits.value.reduce((sum, row) => sum + row.total, 0)
  return { hit, total: all, percent: all === 0 ? 0 : Math.round((hit / all) * 100) }
})

const weakRows = computed(() => roundItems.value
  .map((item, index) => ({ item, row: roundHits.value[index] }))
  .filter(entry => entry.row !== undefined && entry.row.total > 0 && entry.row.hit / entry.row.total < 0.8)
  .sort((left, right) => left.row.hit / left.row.total - right.row.hit / right.row.total)
  .slice(0, 4))

onMounted(() => {
  void load()
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})

watch(() => currentItem.value?.id, () => {
  cardPhase.value = 'cue'
}, { immediate: true })

/** 左右箭头回看、Esc 退出、核对阶段回车提交。默写时不拦键盘。 */
function onKeydown(event: KeyboardEvent) {
  if (!started.value || finished.value || showWrong.value) {
    return
  }
  if (event.key === 'Escape') {
    exit()
    return
  }
  const target = event.target as HTMLElement | null
  const typing = target !== null && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)
  if (typing) {
    return
  }
  if (event.key === 'ArrowLeft' && cardPhase.value !== 'check') {
    event.preventDefault()
    previous()
    return
  }
  if (event.key === 'Enter' && cardPhase.value === 'check') {
    event.preventDefault()
    cardRef.value?.submit()
  }
}

function enterDaily() {
  showWrong.value = false
  showFree.value = false
  if (dailyRemaining.value === 0 && wrongItems.value.length > 0) {
    start('wrong', 'all')
    return
  }
  startDaily()
}

function startMode(nextMode: MnemonicMode, group: string) {
  showWrong.value = false
  start(nextMode, group)
}

function selectGroup(key: string) {
  groupKey.value = key
}

function judge(status: MnemonicStatus, hits: { hit: number; total: number }) {
  void rate(status, hits)
}

function retestWrong() {
  showWrong.value = false
  restartWrong()
}

function resetAll() {
  if (window.confirm('确定清空全部掌握进度？这一步不能撤销。')) {
    void resetProgress()
  }
}

function backHome() {
  exit()
  showFree.value = false
}
</script>

<template>
  <div class="mnemonic-shell" :class="{ 'is-stage': started && !finished }">
    <h1 class="mnemonic-sr-only">口诀速练</h1>
    <p v-if="error" class="mn-error" role="alert">{{ error }}</p>
    <p v-if="loading" class="mn-note">正在读取口诀与进度…</p>

    <template v-else>
      <MnemonicWrongBook
        v-if="showWrong"
        :items="wrongItems"
        @retest="retestWrong"
        @close="showWrong = false"
      />

      <!-- 首页：不再是一排设置项，只回答「今天练什么」 -->
      <div v-else-if="!started" class="mn-home">
        <section class="mn-today">
          <p class="mn-eyebrow">{{ todayText }}</p>

          <h2 class="mn-today-title">
            {{ dailyRemaining > 0 ? `今天练 ${planSize} 条` : `今天的 ${planSize} 条练完了` }}
          </h2>
          <p class="mn-today-sub">{{ planDigest }}</p>

          <div class="mn-today-meter">
            <div class="mn-ticks" aria-hidden="true">
              <i v-for="index in planSize" :key="index" :class="{ 'is-on': index <= dailyDone }"></i>
            </div>
            <span class="mn-today-count">{{ dailyDone }} / {{ planSize }} · 掌握 {{ masteredPercent }}%</span>
          </div>

          <div class="mn-today-actions">
            <button type="button" class="mn-btn is-primary is-lg" :disabled="busy || !canStartDaily" @click="enterDaily">
              {{ primaryLabel }} <ArrowRight aria-hidden="true" />
            </button>
            <button type="button" class="mn-today-link" :disabled="busy" @click="showFree = !showFree">
              <Setting aria-hidden="true" />自选练习
            </button>
          </div>

          <ol class="mn-steps">
            <li><span>1</span>看口诀</li>
            <li><span>2</span>默写要点</li>
            <li><span>3</span>逐点核对</li>
          </ol>
        </section>

        <section class="mn-plan">
          <header class="mn-plan-head">
            <h3>今天这 {{ planSize }} 条</h3>
            <p>按「到期 → 高频 → 错得多」排，明天重排。</p>
          </header>
          <ol class="mn-plan-list">
            <li v-for="(row, index) in planRows" :key="row.id" :class="{ 'is-done': row.item.status !== null }">
              <span class="mn-plan-num">{{ index + 1 }}</span>
              <span class="mn-plan-key">{{ row.item.keyword }}</span>
              <span class="mn-plan-reason" :class="{ 'is-quiet': !row.showReason }">{{ row.showReason ? DAILY_REASON_LABELS[row.reason] : '' }}</span>
              <span v-if="row.item.status" class="mn-plan-state" :data-state="row.item.status">
                {{ { known: '会', fuzzy: '模糊', unknown: '不会' }[row.item.status] }}
              </span>
              <span v-else class="mn-plan-state is-empty">未练</span>
            </li>
          </ol>
          <p v-if="!planRows.length" class="mn-note">没有待练条目，先去题库做题或重置进度。</p>
        </section>

        <aside class="mn-rail">
          <button type="button" class="mn-rail-card" :disabled="busy" @click="showWrong = true">
            <Collection aria-hidden="true" />
            <span class="mn-rail-main">
              <strong>{{ wrongItems.length }} 条待补</strong>
              <small>模糊与不会的都在这里</small>
            </span>
            <ArrowRight aria-hidden="true" />
          </button>
          <div class="mn-rail-card is-static">
            <span class="mn-rail-main">
              <strong>今日到期 {{ stats.due }} 条</strong>
              <small>按 1、3、7、14、30 天复述</small>
            </span>
          </div>
          <button type="button" class="mn-rail-card is-muted" :disabled="busy" @click="resetAll">
            <RefreshLeft aria-hidden="true" />
            <span class="mn-rail-main">
              <strong>重置进度</strong>
              <small>清空全部掌握记录</small>
            </span>
          </button>
        </aside>

        <MnemonicSetupPanel
          v-if="showFree"
          class="mn-free-wrap"
          :group-progress="groupProgress"
          :group-key="groupKey"
          :busy="busy"
          @start="startMode"
          @select-group="selectGroup"
        />
      </div>

      <!-- 训练舞台：一屏一条，进度条当导航 -->
      <section v-else-if="!finished" class="mn-stage">
        <header class="mn-stage-head">
          <span class="mn-tag">{{ modeLabel }}</span>
          <span v-if="stageLabel" class="mn-tag is-soft">{{ stageLabel }}</span>
          <span class="mn-counter">第 {{ position + 1 }} / {{ total }} 条</span>
          <button type="button" class="mn-link" :disabled="busy" @click="backHome">退出本轮</button>
        </header>

        <div class="mn-track" role="tablist" aria-label="本轮进度">
          <i
            v-for="(cell, index) in trackCells"
            :key="cell.id"
            :class="[cell.judged ? `is-${cell.judged}` : '', cell.current ? 'is-current' : '', index < position ? 'is-passed' : '']"
            :title="cell.keyword"
          ></i>
        </div>

        <MnemonicCard
          v-if="currentItem"
          ref="cardRef"
          v-model:phase="cardPhase"
          :item="currentItem"
          :mode="mode"
          :recall="needRecall"
          :saving="answering"
          :submit-answer="draft => saveAnswer(currentItem!.id, draft)"
          @judge="judge"
          class="mn-stage-card"
        />

        <footer class="mn-stage-foot">
          <button type="button" class="mn-link" :disabled="busy || position === 0" @click="previous">← 上一条</button>
          <span class="mn-note">
            {{ cardPhase === 'recall' ? '写完点「对答案」，漏的点就是下次要补的' : cardPhase === 'check' ? 'Enter 记下结果，点要点可改判定' : '先念口诀，把字和要点对上' }}
          </span>
        </footer>
      </section>

      <!-- 结果：命中率说话 -->
      <section v-else class="mn-result">
        <p class="mn-eyebrow">本轮结束</p>
        <h2>写出 {{ hitSummary.hit }} / {{ hitSummary.total }} 个要点</h2>
        <p class="mn-result-sub">命中率 {{ hitSummary.percent }}%，已按命中率记进复习计划。</p>
        <div class="mn-result-grid">
          <div class="mn-result-item is-known"><strong>{{ round.known }}</strong><span>会</span></div>
          <div class="mn-result-item is-fuzzy"><strong>{{ round.fuzzy }}</strong><span>模糊</span></div>
          <div class="mn-result-item is-unknown"><strong>{{ round.unknown }}</strong><span>不会</span></div>
        </div>
        <div v-if="weakRows.length" class="mn-weak">
          <h3>这轮漏得最多</h3>
          <ul>
            <li v-for="row in weakRows" :key="row.item.id">
              <span class="mn-weak-key">{{ row.item.keyword }}</span>
              <span class="mn-weak-score">{{ row.row.hit }}/{{ row.row.total }}</span>
            </li>
          </ul>
        </div>
        <p class="mn-note">模糊与不会已按 1、3、7、14、30 天排入复习，明天会先考它们。</p>
        <div class="mn-actions">
          <button v-if="dailyRemaining > 0" type="button" class="mn-btn is-primary" @click="resumeDaily">
            继续今日训练（还剩 {{ dailyRemaining }} 条）
          </button>
          <button v-else-if="wrongItems.length > 0" type="button" class="mn-btn is-primary" @click="retestWrong">
            再测错的（{{ wrongItems.length }}）
          </button>
          <button type="button" class="mn-btn" @click="backHome">回到首页</button>
        </div>
      </section>
    </template>
  </div>
</template>
