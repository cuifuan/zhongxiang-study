import { computed, ref } from 'vue'
import { fetchMnemonics, rateMnemonic, resetMnemonics, updateMnemonicAnswer } from '@/modules/quiz/api/mnemonics'
import { MNEMONIC_DAILY_SIZE, MNEMONIC_DAILY_STORAGE_KEY, MNEMONIC_GROUPS } from '@/modules/quiz/constants/mnemonic'
import type {
  MnemonicAnswerDraft,
  MnemonicItem,
  MnemonicMode,
  MnemonicRound,
  MnemonicStage,
  MnemonicStatus,
} from '@/modules/quiz/types/mnemonic'

/** 由状态推导出的统计，避免页面里重复遍历。 */
export interface MnemonicStats {
  total: number
  known: number
  fuzzy: number
  unknown: number
  untried: number
  due: number
}

/** 今日队列里的一条：为什么会被排进来，页面上要说清。 */
export interface DailyPlanEntry {
  id: number
  reason: DailyReason
}

/** 组队原因，顺序即优先级。 */
export type DailyReason = 'due' | 'weight' | 'wrong' | 'fresh' | 'keep'

export const DAILY_REASON_LABELS: Record<DailyReason, string> = {
  due: '到期复述',
  weight: '高频考点',
  wrong: '错得多',
  fresh: '还没学',
  keep: '巩固',
}

interface DailyMemory {
  date: string
  plan: DailyPlanEntry[]
  rated: number[]
}

/**
 * 训练页的全部状态与动作：加载条目、组队、判分、5-3-1 阶段流转。
 *
 * 页面只负责展示和点击，状态与请求都在这里，便于单独改规则。
 */
export function useMnemonicTrainer() {
  const items = ref<MnemonicItem[]>([])
  const loading = ref(false)
  const error = ref('')
  const mode = ref<MnemonicMode>('daily')
  const groupKey = ref('all')
  const stage = ref<MnemonicStage>('test')
  const queue = ref<MnemonicItem[]>([])
  const position = ref(0)
  const busy = ref(false)
  /** 保存标准答案时的独立加载态，不拖住判分按钮。 */
  const answering = ref(false)
  const started = ref(false)
  const finished = ref(false)
  const round = ref<MnemonicRound>({ known: 0, fuzzy: 0, unknown: 0 })
  /** 本轮逐条命中数与要点数，结果页据此算命中率。 */
  const roundHits = ref<{ hit: number; total: number }[]>([])
  /** 本轮判过的条目，与 roundHits 同下标，结果页拿来标「漏得最多」。 */
  const roundItems = ref<MnemonicItem[]>([])

  const memory = ref<DailyMemory | null>(readMemory())

  const currentItem = computed<MnemonicItem | null>(() => queue.value[position.value] ?? null)
  const total = computed(() => queue.value.length)

  const stats = computed<MnemonicStats>(() => {
    const now = Date.now()
    return {
      total: items.value.length,
      known: items.value.filter(item => item.status === 'known').length,
      fuzzy: items.value.filter(item => item.status === 'fuzzy').length,
      unknown: items.value.filter(item => item.status === 'unknown').length,
      untried: items.value.filter(item => item.status === null).length,
      due: items.value.filter(item => item.nextReviewAt !== null && new Date(item.nextReviewAt).getTime() <= now).length,
    }
  })

  const masteredPercent = computed(() =>
    stats.value.total === 0 ? 0 : Math.round((stats.value.known / stats.value.total) * 100),
  )

  /** 错题本：模糊与不会，按错误次数从多到少。 */
  const wrongItems = computed(() =>
    items.value
      .filter(item => item.status === 'unknown' || item.status === 'fuzzy')
      .sort((left, right) => right.wrongCount - left.wrongCount || left.seq - right.seq),
  )

  /** A—E 五组的掌握进度。 */
  const groupProgress = computed(() =>
    MNEMONIC_GROUPS.filter(group => group.key !== 'all').map(group => {
      const inGroup = items.value.filter(item => item.seq >= group.from && item.seq <= group.to)
      return {
        key: group.key,
        label: group.label,
        total: inGroup.length,
        known: inGroup.filter(item => item.status === 'known').length,
      }
    }),
  )

  /** 今日计划：当天第一次打开时定下来，之后改判分也不再重排，免得一天里名单乱跳。 */
  const dailyPlan = computed<DailyPlanEntry[]>(() => {
    const stored = memory.value
    if (stored !== null && stored.date === todayKey() && stored.plan.length > 0) {
      return stored.plan.filter(entry => items.value.some(item => item.id === entry.id))
    }
    return buildDailyPlan()
  })

  /** 今日已评条数，按「计划内且已评」算，重复评同一张不叠加。 */
  const dailyRatedIds = computed<number[]>(() => {
    const stored = memory.value
    if (stored === null || stored.date !== todayKey()) {
      return []
    }
    return stored.rated
  })

  const dailyDone = computed(() => {
    const planIds = new Set(dailyPlan.value.map(entry => entry.id))
    return dailyRatedIds.value.filter(id => planIds.has(id)).length
  })

  const dailyRemaining = computed(() => Math.max(dailyPlan.value.length - dailyDone.value, 0))

  /** 队列里还没练的条目，按计划顺序。 */
  const dailyQueue = computed<MnemonicItem[]>(() => {
    const rated = new Set(dailyRatedIds.value)
    return dailyPlan.value
      .filter(entry => !rated.has(entry.id))
      .map(entry => items.value.find(item => item.id === entry.id))
      .filter((item): item is MnemonicItem => item !== undefined)
  })

  /** 池子里还有没有没学的东西；没有就别让「今日训练」空转。 */
  const hasPracticeLeft = computed(() => stats.value.untried + stats.value.fuzzy + stats.value.unknown > 0)

  async function load() {
    loading.value = true
    error.value = ''
    try {
      items.value = await fetchMnemonics()
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '助记词加载失败'
    } finally {
      loading.value = false
    }
  }

  /**
   * 今日 10 条：先排今天该复述的，再排近 5 年考得最多但还没学的，最后才轮到错得多的。
   * 「会了还再考」的条目排在最后，只用来补满，不占名额。
   */
  function buildDailyPlan(): DailyPlanEntry[] {
    const now = Date.now()
    const picked: DailyPlanEntry[] = []
    const used = new Set<number>()
    const take = (list: MnemonicItem[], reason: DailyReason) => {
      for (const item of list) {
        if (picked.length >= MNEMONIC_DAILY_SIZE) {
          return
        }
        if (used.has(item.id)) {
          continue
        }
        used.add(item.id)
        picked.push({ id: item.id, reason })
      }
    }
    const due = items.value
      .filter(item => item.nextReviewAt !== null && new Date(item.nextReviewAt).getTime() <= now)
      .sort((left, right) => (left.nextReviewAt ?? '').localeCompare(right.nextReviewAt ?? ''))
    take(due, 'due')
    const untried = items.value
      .filter(item => item.status === null)
      .sort((left, right) => right.examWeight - left.examWeight || left.seq - right.seq)
    take(untried, 'weight')
    const wrong = items.value
      .filter(item => item.status === 'fuzzy' || item.status === 'unknown')
      .sort((left, right) => right.wrongCount - left.wrongCount || left.seq - right.seq)
    take(wrong, 'wrong')
    const keep = items.value
      .filter(item => item.status === 'known')
      .sort((left, right) => right.examWeight - left.examWeight || left.seq - right.seq)
    take(keep, 'keep')
    return picked
  }

  /** 当天第一次组队时落盘，之后每次刷新读同一份。 */
  function ensureDailyPlan() {
    const stored = memory.value
    if (stored !== null && stored.date === todayKey() && stored.plan.length > 0) {
      return
    }
    memory.value = { date: todayKey(), plan: buildDailyPlan(), rated: [] }
    writeMemory(memory.value)
  }

  function startDaily() {
    ensureDailyPlan()
    start('daily', groupKey.value, dailyQueue.value)
  }

  /** 按当前模式和分组取这一轮要练的条目。 */
  function buildQueue(): MnemonicItem[] {
    const group = MNEMONIC_GROUPS.find(entry => entry.key === groupKey.value) ?? MNEMONIC_GROUPS[0]
    const inGroup = items.value.filter(item => item.seq >= group.from && item.seq <= group.to)
    if (mode.value === 'new') {
      return inGroup.filter(item => item.status === null)
    }
    if (mode.value === 'wrong') {
      return inGroup.filter(item => item.status === 'unknown' || item.status === 'fuzzy')
    }
    if (mode.value === 'shuffle') {
      return shuffle(inGroup)
    }
    return inGroup
  }

  function start(nextMode: MnemonicMode, nextGroup: string, givenQueue?: MnemonicItem[]) {
    mode.value = nextMode
    groupKey.value = nextGroup
    round.value = { known: 0, fuzzy: 0, unknown: 0 }
    roundHits.value = []
    roundItems.value = []
    position.value = 0
    finished.value = false
    error.value = ''
    queue.value = givenQueue ?? buildQueue()
    if (queue.value.length === 0) {
      error.value = nextMode === 'daily'
        ? '今天的 10 条已经练完了，明天见'
        : '这个模式在当前分组里没有可练的条目'
      started.value = false
      return
    }
    stage.value = nextMode === 'fiveThreeOne' ? 'browse' : 'test'
    started.value = true
  }

  /** 提交判定并推进到下一条；队列走完时处理 5-3-1 的阶段切换。 */
  async function rate(status: MnemonicStatus, hits?: { hit: number; total: number }) {
    const current = currentItem.value
    if (current === null || busy.value) {
      return
    }
    busy.value = true
    error.value = ''
    try {
      const updated = await rateMnemonic(current.id, status)
      replaceItem(updated)
      round.value[status] += 1
      roundHits.value.push(hits ?? { hit: 0, total: current.terms.length })
      roundItems.value.push(updated)
      markDailyRated(current.id)
      advance()
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '判定没保存上，请重试'
    } finally {
      busy.value = false
    }
  }

  /** 保存标准答案；成功就同步到列表和队列，失败留下错误提示。 */
  async function saveAnswer(id: number, draft: MnemonicAnswerDraft): Promise<boolean> {
    answering.value = true
    error.value = ''
    try {
      const updated = await updateMnemonicAnswer(id, draft)
      replaceItem(updated)
      return true
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '答案没保存上，请重试'
      return false
    } finally {
      answering.value = false
    }
  }

  function advance() {
    if (position.value + 1 < queue.value.length) {
      position.value += 1
      return
    }
    if (mode.value === 'fiveThreeOne' && stage.value === 'browse') {
      stage.value = 'test'
      position.value = 0
      queue.value = buildQueue()
      return
    }
    if (mode.value === 'fiveThreeOne' && stage.value === 'test') {
      const wrong = queue.value.filter(item => item.status === 'unknown' || item.status === 'fuzzy')
      if (wrong.length > 0) {
        stage.value = 'retest'
        queue.value = wrong
        position.value = 0
        return
      }
    }
    finished.value = true
  }

  function previous() {
    if (position.value === 0) {
      return
    }
    position.value -= 1
  }

  function skip() {
    if (busy.value) {
      return
    }
    advance()
  }

  function exit() {
    started.value = false
    finished.value = false
    queue.value = []
    position.value = 0
  }

  /** 结果页的「再测错的」按钮。 */
  function restartWrong() {
    start('wrong', groupKey.value)
  }

  /** 结果页「继续今日训练」：还剩几条就从哪条接着来。 */
  function resumeDaily() {
    start('daily', groupKey.value, dailyQueue.value)
  }

  async function resetProgress() {
    busy.value = true
    error.value = ''
    try {
      await resetMnemonics()
      memory.value = { date: todayKey(), plan: buildDailyPlan(), rated: [] }
      writeMemory(memory.value)
      await load()
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '重置失败，请重试'
    } finally {
      busy.value = false
    }
  }

  function markDailyRated(id: number) {
    if (mode.value !== 'daily') {
      return
    }
    ensureDailyPlan()
    const stored = memory.value
    if (stored === null || stored.date !== todayKey() || stored.rated.includes(id)) {
      return
    }
    memory.value = { ...stored, rated: [...stored.rated, id] }
    writeMemory(memory.value)
  }

  function replaceItem(updated: MnemonicItem) {
    const index = items.value.findIndex(item => item.id === updated.id)
    if (index >= 0) {
      items.value[index] = updated
    }
    const queued = queue.value.findIndex(item => item.id === updated.id)
    if (queued >= 0) {
      queue.value[queued] = updated
    }
  }

  return {
    items,
    loading,
    error,
    mode,
    groupKey,
    stage,
    queue,
    position,
    busy,
    answering,
    started,
    finished,
    round,
    roundHits,
    roundItems,
    stats,
    masteredPercent,
    wrongItems,
    groupProgress,
    dailyPlan,
    dailyDone,
    dailyRemaining,
    dailyQueue,
    hasPracticeLeft,
    currentItem,
    total,
    load,
    start,
    startDaily,
    rate,
    saveAnswer,
    previous,
    skip,
    exit,
    restartWrong,
    resumeDaily,
    resetProgress,
  }
}

/** 上海时区的自然日，跨零点自动换一份计划。 */
export function todayKey(): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
}

function readMemory(): DailyMemory | null {
  try {
    const raw = window.localStorage.getItem(MNEMONIC_DAILY_STORAGE_KEY)
    if (raw === null) {
      return null
    }
    const parsed = JSON.parse(raw) as Partial<DailyMemory>
    if (typeof parsed.date !== 'string' || !Array.isArray(parsed.plan) || !Array.isArray(parsed.rated)) {
      return null
    }
    return { date: parsed.date, plan: parsed.plan, rated: parsed.rated }
  } catch {
    return null
  }
}

function writeMemory(memory: DailyMemory) {
  try {
    window.localStorage.setItem(MNEMONIC_DAILY_STORAGE_KEY, JSON.stringify(memory))
  } catch {
    /* 隐私模式写不进去就退化成内存态，不影响这一轮 */
  }
}

/** Fisher-Yates 洗牌，返回新数组。 */
function shuffle(source: MnemonicItem[]): MnemonicItem[] {
  const result = [...source]
  for (let index = result.length - 1; index > 0; index -= 1) {
    const swap = Math.floor(Math.random() * (index + 1))
    const temp = result[index]
    result[index] = result[swap]
    result[swap] = temp
  }
  return result
}
