<script setup lang="ts">
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useVocabularyPractice } from '@/modules/quiz/composables/useVocabularyPractice'
import { VOCABULARY_DIRECTIONS, VOCABULARY_ROUND_SIZE, VOCABULARY_PRACTICE_QUERY_VALUE } from '@/modules/quiz/constants/vocabulary'

const props = defineProps<{ embedded?: boolean }>()
const route = useRoute()
const router = useRouter()
const practicing = computed(() => props.embedded || route.query.practice === VOCABULARY_PRACTICE_QUERY_VALUE)
const {
  direction, workspace, result, selected, busy, error, answered, correctCount,
  finished, question, questionNumber, canPrevious, previous, nextReview,
  load, switchDirection, next, submit, continuePractice, anotherRound,
} = useVocabularyPractice(true, props.embedded ? 'EN_CN' : 'CN_EN')
const progressPercent = computed(() => Math.min(answered.value / VOCABULARY_ROUND_SIZE, 1) * 100)

// 从题库列表进入后直接出题；方向切换后同样复用已恢复的本组进度。
watch(busy, (pending) => {
  if (!pending && practicing.value && workspace.value && !error.value && !question.value && !finished.value
    && (workspace.value.dueCount || workspace.value.newCount)) {
    void next()
  }
})

async function startPractice() {
  if (busy.value) {
    return
  }
  if (!question.value && !finished.value) {
    await next()
  }
  if (question.value || finished.value) {
    await router.push({ query: { ...route.query, practice: VOCABULARY_PRACTICE_QUERY_VALUE } })
  }
}
async function chooseAnswer(key: string) {
  if (busy.value || result.value) {
    return
  }
  selected.value = key
  await submit()
}
</script>

<template>
  <component :is="embedded ? 'section' : 'main'" class="quiz-mobile-main">
    <nav v-if="practicing && (!embedded || (question && !finished))" class="quiz-mobile-top-navigation" aria-label="刷题导航">
      <RouterLink v-if="!embedded" class="quiz-mobile-home-banner" :to="{ query: { ...route.query, practice: undefined, direction } }">
        <span aria-hidden="true">←</span><span>返回题库列表</span>
      </RouterLink>
      <template v-if="question && !finished">
        <button class="quiz-mobile-secondary" :disabled="busy || !canPrevious" @click="previous">上一题</button>
        <button class="quiz-mobile-primary" :disabled="busy || !result" @click="continuePractice">下一题</button>
      </template>
    </nav>
    <template v-if="!practicing">
      <header class="quiz-mobile-heading">
        <div><span class="quiz-mobile-eyebrow">先复习，再学新词</span><h1>今天练一小组</h1></div>
        <button class="quiz-mobile-refresh" :disabled="busy" @click="load">刷新进度</button>
      </header>
      <section class="quiz-mobile-stats" aria-label="当前账号单词进度">
        <article><strong>{{ workspace?.dueCount ?? '—' }}</strong><span>到期复习</span></article>
        <article><strong>{{ workspace?.newCount ?? '—' }}</strong><span>待学新词</span></article>
        <article><strong>{{ workspace?.reviewedCount ?? '—' }}</strong><span>已经练过</span></article>
      </section>
      <button class="quiz-mobile-primary" :disabled="busy || !workspace || (!question && !finished && !workspace.dueCount && !workspace.newCount)" @click="startPractice">
        {{ busy ? '正在读取…' : '开始刷题' }}<span aria-hidden="true">→</span>
      </button>
      <p v-if="workspace && !question && !workspace.dueCount && !workspace.newCount" class="quiz-mobile-next-review">{{ nextReview ? `最近复习：${nextReview}` : '当前方向暂时练完了' }}</p>
    </template>
    <div v-else class="quiz-mobile-directions" role="group" aria-label="翻译方向">
      <button v-for="item in VOCABULARY_DIRECTIONS" :key="item.value" :aria-pressed="direction === item.value" :class="{ active: direction === item.value }" :disabled="busy" @click="switchDirection(item.value)">{{ item.label }}</button>
    </div>
    <p v-if="error" class="quiz-mobile-error" role="alert">{{ error }}</p>
    <template v-if="practicing">
      <section v-if="finished" class="quiz-mobile-card quiz-mobile-complete" aria-live="polite">
        <span class="quiz-mobile-eyebrow">这一组完成了</span><h2>{{ correctCount }}<small> / {{ answered }}</small></h2>
        <p>答对 {{ correctCount }} 题，下次按计划再复习。</p>
        <button class="quiz-mobile-primary" :disabled="busy" @click="anotherRound">再练一组<span aria-hidden="true">→</span></button>
        <RouterLink v-if="!embedded" class="quiz-mobile-home-link" :to="{ query: { ...route.query, practice: undefined, direction } }">返回题库列表</RouterLink>
      </section>
      <section v-else-if="question" class="quiz-mobile-card quiz-mobile-exercise" aria-label="单词选择题">
        <div class="quiz-mobile-question-meta"><span>{{ question.category }}</span><span>第 {{ questionNumber }} / {{ VOCABULARY_ROUND_SIZE }} 题</span></div>
        <div class="quiz-mobile-progress" role="progressbar" aria-label="本组练习进度" :aria-valuenow="answered" :aria-valuemin="0" :aria-valuemax="VOCABULARY_ROUND_SIZE"><span :style="{ width: `${progressPercent}%` }" /></div>
        <p class="quiz-mobile-question-label">{{ direction === 'CN_EN' ? '选出对应的英文' : '选出对应的中文' }}</p>
        <h2 :lang="direction === 'EN_CN' ? 'en' : 'zh-CN'">{{ question.prompt }}</h2>
        <div class="quiz-mobile-options" role="group" aria-label="单词选项">
          <button v-for="option in question.options" :key="option.key" :aria-pressed="selected === option.key" :disabled="busy || !!result" :class="{ selected: selected === option.key, correct: result?.correctOption === option.key, incorrect: result && !result.correct && result.selectedOption === option.key }" @click="chooseAnswer(option.key)">
            <span class="quiz-mobile-option-key">{{ option.key }}</span><span>{{ option.text }}</span>
            <span v-if="result?.correctOption === option.key" class="quiz-mobile-option-mark" aria-label="正确答案">✓</span>
            <span v-else-if="result && !result.correct && result.selectedOption === option.key" class="quiz-mobile-option-mark" aria-label="本次错选">×</span>
          </button>
        </div>
        <p v-if="result" class="quiz-mobile-verdict" :class="{ incorrect: !result.correct }" role="status">{{ result.correct ? '答对了' : `答错了，正确答案：${result.correctOption}` }}</p>
        <p v-else-if="busy" class="quiz-mobile-verdict" role="status">正在保存答案…</p>
        <section v-if="result?.explanation" class="quiz-mobile-explanation"><h3>解析</h3><p>{{ result.explanation }}</p></section>

      </section>
      <section v-else-if="workspace && !busy" class="quiz-mobile-card quiz-mobile-start">
        <h2>{{ workspace.dueCount || workspace.newCount ? '开始今天的练习' : '当前方向暂时练完了' }}</h2>
        <button v-if="workspace.dueCount || workspace.newCount" class="quiz-mobile-primary" @click="next">开始刷题<span aria-hidden="true">→</span></button>
        <RouterLink v-if="!embedded" class="quiz-mobile-home-link" :to="{ query: { ...route.query, practice: undefined, direction } }">返回题库列表</RouterLink>
      </section>
      <p v-else-if="busy" class="quiz-mobile-message" role="status">正在读取练习…</p>
    </template>
    <button v-if="error" class="quiz-mobile-secondary" :disabled="busy" @click="load">重新读取进度</button>
  </component>
</template>
