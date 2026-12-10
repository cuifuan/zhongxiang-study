import { computed, onMounted, ref } from 'vue'
import { currentAccount } from '@/auth'
import { useRoute, useRouter } from 'vue-router'
import { answerVocabularyQuestion, fetchVocabularyWorkspace, nextVocabularyQuestion } from '@/modules/quiz/api/vocabulary'
import { VOCABULARY_ROUND_SIZE } from '@/modules/quiz/constants/vocabulary'
import type { VocabularyAnswer, VocabularyDirection, VocabularyQuestion, VocabularyWorkspace } from '@/modules/quiz/types/vocabulary'

/** 本组题目快照：回看时只展示，不再次提交。 */
interface RoundQuestion {
  question: VocabularyQuestion
  result: VocabularyAnswer | null
}

/** 桌面共用出题与判分；H5额外保存本组历史和当前位置。 */
export function useVocabularyPractice(persistRound = false, defaultDirection: VocabularyDirection = 'CN_EN') {
  const route = useRoute()
  const router = useRouter()
  const direction = ref<VocabularyDirection>(route.query.direction === 'EN_CN' || route.query.direction === 'CN_EN' ? route.query.direction : defaultDirection)
  const workspace = ref<VocabularyWorkspace | null>(null)
  const result = ref<VocabularyAnswer | null>(null)
  const selected = ref('')
  const busy = ref(false)
  const error = ref('')
  const answered = ref(0)
  const correctCount = ref(0)
  const roundComplete = ref(false)
  const finished = computed(() => roundComplete.value)
  const history = ref<RoundQuestion[]>([])
  const position = ref(0)
  const question = computed(() => persistRound ? history.value[position.value]?.question : workspace.value?.question)
  const canPrevious = computed(() => position.value > 0)
  const questionNumber = computed(() => position.value + 1)

  function storageKey() {
    return `zhongxiang.vocabulary.round.v1:${encodeURIComponent(currentAccount.value)}:${direction.value}`
  }
  function saveRound() {
    if (!persistRound) {
      return
    }
    try {
      localStorage.setItem(storageKey(), JSON.stringify({ history: history.value, position: position.value, roundComplete: roundComplete.value }))
    } catch {
      error.value = '本机无法保存本组位置，请检查浏览器存储设置；已提交的答案仍保存在账号中。'
    }
  }
  function showPosition() {
    result.value = history.value[position.value]?.result ?? null
    selected.value = result.value?.selectedOption ?? ''
  }
  function restoreRound(pending: VocabularyQuestion | null) {
    history.value = []
    position.value = 0
    try {
      const saved = JSON.parse(localStorage.getItem(storageKey()) || 'null')
      if (saved && Array.isArray(saved.history) && saved.history.length <= VOCABULARY_ROUND_SIZE
        && Number.isInteger(saved.position) && saved.position >= 0 && saved.position < saved.history.length
        && saved.history.every((item: RoundQuestion) => item.question?.direction === direction.value && Array.isArray(item.question.options))) {
        history.value = saved.history
        position.value = saved.position
        roundComplete.value = saved.roundComplete === true
      }
    } catch {
      // 损坏的本机快照不影响后端待答题和复习记录。
    }
    const last = history.value.at(-1)
    // 后端待答题变化代表其他页面已经推进练习，以后端为准。
    if (pending && last?.question.id !== pending.id) {
      history.value = [{ question: pending, result: null }]
      position.value = 0
      roundComplete.value = false
    } else if (!pending && last && !last.result) {
      history.value = []
      position.value = 0
      roundComplete.value = false
    }
    answered.value = history.value.filter(item => item.result).length
    correctCount.value = history.value.filter(item => item.result?.correct).length
    showPosition()
  }
  function previous() {
    if (busy.value || !canPrevious.value) {
      return
    }
    roundComplete.value = false
    position.value--
    showPosition()
    saveRound()
  }

  const nextReview = computed(() => workspace.value?.nextReviewAt ? dateTime(workspace.value.nextReviewAt) : '')

  function dateTime(value: string) {
    return new Intl.DateTimeFormat('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Shanghai' }).format(new Date(value))
  }
  async function load() {
    busy.value = true
    error.value = ''
    selected.value = ''
    result.value = null
    answered.value = 0
    correctCount.value = 0
    roundComplete.value = false
    try {
      workspace.value = await fetchVocabularyWorkspace(direction.value)
      if (persistRound) {
        restoreRound(workspace.value.question)
        saveRound()
      }
    } catch (cause) {
      workspace.value = null
      history.value = []
      position.value = 0
      error.value = cause instanceof Error ? cause.message : '练习读取失败'
    } finally {
      busy.value = false
    }
  }
  async function switchDirection(value: string | number | boolean | undefined) {
    if (busy.value || value === direction.value) {
      return
    }
    busy.value = true
    try {
      direction.value = value as VocabularyDirection
      await router.replace({ query: { ...route.query, direction: direction.value } })
      answered.value = 0
      correctCount.value = 0
      await load()
    } catch {
      error.value = '切换练习方向失败，请重试'
      busy.value = false
    }
  }
  async function next() {
    if (busy.value) {
      return
    }
    busy.value = true
    error.value = ''
    try {
      workspace.value = await nextVocabularyQuestion(direction.value)
      selected.value = ''
      result.value = null
      if (persistRound && workspace.value.question) {
        history.value.push({ question: workspace.value.question, result: null })
        position.value = history.value.length - 1
        saveRound()
      } else if (persistRound && history.value.length) {
        // 剩余单词不足一组时，保留已答结果并结束本组。
        showPosition()
        roundComplete.value = true
        saveRound()
      }
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '出题失败，请重试'
    } finally {
      busy.value = false
    }
  }
  async function submit() {
    if (busy.value || !question.value || !selected.value || result.value) {
      return
    }
    busy.value = true
    error.value = ''
    try {
      result.value = await answerVocabularyQuestion(question.value.id, selected.value)
      if (persistRound) {
        history.value[position.value]!.result = result.value
        saveRound()
      }
      answered.value++
      if (result.value.correct) {
        correctCount.value++
      }
      // 留住本题快照展示反馈，更新计数；只有主动点下一题才出题。
      const savedQuestion = workspace.value?.question ?? null
      try {
        const updated = await fetchVocabularyWorkspace(direction.value)
        workspace.value = { ...updated, question: savedQuestion }
      } catch {
        error.value = '答案已保存，进度刷新失败。可继续下一题，或刷新进度。'
      }
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '提交失败，请重试'
    } finally {
      busy.value = false
    }
  }
  function continuePractice() {
    if (busy.value) {
      return
    }
    if (persistRound && position.value < history.value.length - 1) {
      position.value++
      showPosition()
      saveRound()
      return
    }
    if (!result.value) {
      return
    }
    if (answered.value >= VOCABULARY_ROUND_SIZE) {
      roundComplete.value = true
      saveRound()
    } else {
      void next()
    }
  }
  async function anotherRound() {
    if (busy.value) {
      return
    }
    history.value = []
    position.value = 0
    roundComplete.value = false
    answered.value = 0
    correctCount.value = 0
    saveRound()
    await next()
  }
  onMounted(load)
  return { previous, canPrevious, questionNumber, direction, workspace, result, selected, busy, error, answered, correctCount, finished, question, nextReview, dateTime, load, switchDirection, next, submit, continuePractice, anotherRound }
}
