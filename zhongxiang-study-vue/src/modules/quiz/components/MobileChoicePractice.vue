<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import DOMPurify from 'dompurify'
import { PRACTICE_QUERY_VALUE, QUIZ_ACTIVE_STATUS, QUIZ_DAILY_MODE } from '@/modules/quiz/constants/banks'
import { useRoute, useRouter } from 'vue-router'
import type { QuizQuestion, QuizWorkspace } from '@/api/quiz'
import { fetchBankWorkspace, fetchPracticeQuestions, startBankPractice, answerBankQuestion, moveBankQuestion, finishBankPractice } from '@/modules/quiz/api/banks'
import { renderQuizStem } from '@/lib/quizMaterial'
import { renderQuestionExplanation } from '@/modules/quiz/utils/questionExplanation'
import QuizFigures from '@/modules/quiz/components/QuizFigures.vue'
const props = defineProps<{ bankId: number }>()
const route = useRoute()
const router = useRouter()
const practicing = computed(() => route.query.practice === PRACTICE_QUERY_VALUE)
const questions = ref<QuizQuestion[]>([])
const workspace = ref<QuizWorkspace | null>(null)
const busy = ref(false)
const error = ref('')
const position = ref(0)
const selectedSessionId = ref<number | null>(null)
const session = computed(() => workspace.value?.sessions.find(candidate => candidate.id === selectedSessionId.value))
const item = computed(() => session.value?.items[position.value])
const question = computed(() => questions.value.find(q => q.code === item.value?.code))
const answered = computed(() => session.value?.items.filter(q => q.selectedOption).length ?? 0)
const correct = computed(() => session.value?.items.filter(q => q.isCorrect).length ?? 0)
const finished = computed(() => session.value?.status === 'finished')
const total = computed(() => session.value?.items.length ?? 0)
const optionNotes = computed(() => question.value?.options.filter(option => option.analysis).map(option => ({ key: option.optionKey, html: DOMPurify.sanitize(option.analysis ?? '') })) ?? [])
const startLabel = computed(() => {
  if (busy.value) {
    return '正在读取…'
  }
  if (session.value && !finished.value) {
    return '继续刷题'
  }
  return '开始刷题'
})
const progress = computed(() => total.value ? answered.value / total.value * 100 : 0)
function selectPracticeSession() {
  // 选今天的每日练习：往日没答完的轮次仍是 active，不能让它顶替今天这一组。
  const sessions = workspace.value?.sessions ?? []
  const today = workspace.value?.today
  const selectedSession =
    sessions.find(candidate => candidate.mode === QUIZ_DAILY_MODE && candidate.status === QUIZ_ACTIVE_STATUS && candidate.practiceDate === today) ??
    sessions.find(candidate => candidate.mode === QUIZ_DAILY_MODE && candidate.practiceDate === today) ??
    sessions.find(candidate => candidate.mode === QUIZ_DAILY_MODE) ??
    sessions[0]
  selectedSessionId.value = selectedSession?.id ?? null
  position.value = selectedSession?.cursor ?? 0
}
async function load() {
  if (busy.value) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    const [bankQuestions, state] = await Promise.all([fetchPracticeQuestions(props.bankId), fetchBankWorkspace(props.bankId)])
    questions.value = bankQuestions
    workspace.value = state
    selectPracticeSession()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '练习读取失败'
  } finally {
    busy.value = false
  }
}
async function start() {
  if (busy.value) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    workspace.value = await startBankPractice(props.bankId)
    selectPracticeSession()
    await router.push({ query: { ...route.query, practice: PRACTICE_QUERY_VALUE } })
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '出题失败'
  } finally {
    busy.value = false
  }
}
async function choose(key: string) {
  if (busy.value || !session.value || !question.value || item.value?.selectedOption || finished.value) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    workspace.value = await answerBankQuestion(props.bankId, session.value.id, question.value.code, key)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '答案保存失败，请重试'
  } finally {
    busy.value = false
  }
}
async function move(offset: number) {
  if (busy.value || !session.value) {
    return
  }
  const target = position.value + offset
  if (target < 0) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    if (target >= total.value) {
      workspace.value = await finishBankPractice(props.bankId, session.value.id)
    } else {
      workspace.value = await moveBankQuestion(props.bankId, session.value.id, target)
      position.value = target
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '进度保存失败'
  } finally {
    busy.value = false
  }
}
onMounted(async () => {
  await load()
  if (practicing.value && !error.value && questions.value.length && (!session.value || finished.value)) {
    await start()
  }
})
</script>
<template>
  <main class="quiz-mobile-main">
    <nav v-if="practicing" class="quiz-mobile-top-navigation" aria-label="刷题导航">
      <RouterLink class="quiz-mobile-home-banner" :to="{ query: { bank: String(bankId) } }">
        <span aria-hidden="true">←</span><span>返回题库列表</span>
      </RouterLink>
      <template v-if="question && item && !finished">
        <button class="quiz-mobile-secondary" :disabled="busy || position === 0" @click="move(-1)">上一题</button>
        <button class="quiz-mobile-primary" :disabled="busy || !item.selectedOption" @click="move(1)">{{ position + 1 === total ? '完成本组' : '下一题' }}</button>
      </template>
    </nav>
    <p v-if="error" class="quiz-mobile-error" role="alert">
      {{ error }}
    </p>
    <template v-if="!practicing">
      <header class="quiz-mobile-heading">
        <div>
          <span class="quiz-mobile-eyebrow">
            选择题练习
          </span>
          <h1>
            今天练一小组
          </h1>
        </div>
        <button class="quiz-mobile-refresh" :disabled="busy" @click="load">
          刷新进度
        </button>
      </header>
      <section class="quiz-mobile-stats">
        <article>
          <strong>
            {{ questions.length }}
          </strong>
          <span>
            题库题数
          </span>
        </article>
        <article>
          <strong>
            {{ answered }}
          </strong>
          <span>
            本组已答
          </span>
        </article>
        <article>
          <strong>
            {{ correct }}
          </strong>
          <span>
            本组正确
          </span>
        </article>
      </section>
      <button class="quiz-mobile-primary" :disabled="busy || !questions.length" @click="start">
        {{ startLabel }}
        <span>
          →
        </span>
      </button>
      <p v-if="!busy && !questions.length && !error" class="quiz-mobile-next-review">
        题库还没有题目，请先在题库管理中添加。
      </p>
    </template>
    <section v-else-if="finished" class="quiz-mobile-card quiz-mobile-complete">
      <span class="quiz-mobile-eyebrow">
        这一组完成了
      </span>
      <h2>
        {{ correct }}
        <small>
          / {{ answered }}
        </small>
      </h2>
      <p>
        本组进度已保存到当前账号。
      </p>
      <button class="quiz-mobile-primary" :disabled="busy" @click="start">
        再练一组
      </button>
    </section>
    <section v-else-if="question && item" class="quiz-mobile-card quiz-mobile-exercise">
      <div class="quiz-mobile-question-meta">
        <span>
          {{ question.category }}
        </span>
        <span>
          第 {{ position + 1 }} / {{ total }} 题
        </span>
      </div>
      <div class="quiz-mobile-progress" role="progressbar" aria-label="本组进度" :aria-valuenow="answered" :aria-valuemin="0" :aria-valuemax="total">
        <span :style="{ width: `${progress}%` }" />
      </div>
      <div class="quiz-mobile-stem" v-html="renderQuizStem(question)" />
      <QuizFigures v-if="question.figures?.length" :figures="question.figures" />
      <div class="quiz-mobile-options" role="group" aria-label="题目选项">
        <button v-for="option in question.options" :key="option.optionKey" :disabled="busy || !!item.selectedOption" :aria-pressed="item.selectedOption === option.optionKey" :class="{ correct: item.selectedOption && item.correctOption === option.optionKey, incorrect: item.selectedOption === option.optionKey && !item.isCorrect }" @click="choose(option.optionKey)">
          <span class="quiz-mobile-option-key">
            {{ option.optionKey }}
          </span>
          <span>
            {{ option.content }}
          </span>
        </button>
      </div>
      <template v-if="item.selectedOption">
        <p class="quiz-mobile-verdict" :class="{ incorrect: !item.isCorrect }" role="status">
          {{ item.isCorrect ? '答对了' : `答错了，正确答案：${item.correctOption}` }}
        </p>
        <section v-for="note in optionNotes" :key="note.key" class="quiz-mobile-explanation">
          <h3>
            选项 {{ note.key }}
          </h3>
          <div v-html="note.html" />
        </section>
        <section v-if="question.explanation" class="quiz-mobile-explanation">
          <h3>
            解析
          </h3>
          <div class="quiz-mobile-explanation-text" v-html="renderQuestionExplanation(question.explanation)" />
        </section>
      </template>

    </section>
    <button v-else-if="!busy" class="quiz-mobile-primary" @click="start">
      开始刷题
    </button>
    <p v-if="busy" role="status">
      正在保存或读取进度…
    </p>
    <button v-if="error" class="quiz-mobile-secondary" :disabled="busy" @click="load">
      重新读取
    </button>
  </main>
</template>
