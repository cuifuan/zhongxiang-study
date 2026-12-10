<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElButton } from 'element-plus'
import type { ButtonInstance } from 'element-plus'
import { useVocabularyPractice } from '@/modules/quiz/composables/useVocabularyPractice'
import { VOCABULARY_DIRECTIONS, VOCABULARY_ROUND_SIZE } from '@/modules/quiz/constants/vocabulary'

const [chineseToEnglish, englishToChinese] = VOCABULARY_DIRECTIONS
const {
  direction, workspace, result, selected, busy, error, answered, correctCount,
  finished, question, questionNumber, canPrevious, previous, nextReview, dateTime,
  load, switchDirection, next, submit, continuePractice, anotherRound,
} = useVocabularyPractice(true, englishToChinese.value)

const isEnglishPrompt = computed(() => direction.value === englishToChinese.value)
const hasAvailableWords = computed(() => Boolean(workspace.value?.dueCount || workspace.value?.newCount))
const nextLabel = computed(() => answered.value >= VOCABULARY_ROUND_SIZE && questionNumber.value === answered.value
  ? '查看本组结果'
  : '下一题')
const advanceButton = ref<ButtonInstance>()

async function chooseAnswer(key: string) {
  if (busy.value || result.value) {
    return
  }
  selected.value = key
  await submit()
  if (result.value) {
    advanceButton.value?.ref?.focus({ preventScroll: true })
  }
}
</script>

<template>
  <div class="vocabulary-workspace">
    <section class="vocabulary-card vocabulary-controls" aria-labelledby="vocabulary-progress-title">
      <h2 id="vocabulary-progress-title">练习进度</h2>
      <div class="vocabulary-directions" role="group" aria-label="翻译方向">
        <button
          v-for="item in [englishToChinese, chineseToEnglish]"
          :key="item.value"
          type="button"
          :aria-pressed="direction === item.value"
          :disabled="busy"
          @click="switchDirection(item.value)"
        >{{ item.label }}</button>
      </div>

      <dl class="vocabulary-stats">
        <div><dt>到期复习</dt><dd>{{ workspace?.dueCount ?? '—' }}</dd></div>
        <div><dt>待学新词</dt><dd>{{ workspace?.newCount ?? '—' }}</dd></div>
        <div><dt>已练词数</dt><dd>{{ workspace?.reviewedCount ?? '—' }}</dd></div>
        <div><dt>本组正确</dt><dd>{{ correctCount }} <small>/ {{ answered }}</small></dd></div>
      </dl>
      <ElButton text class="vocabulary-refresh" :loading="busy" @click="load">刷新进度</ElButton>
    </section>

    <section class="vocabulary-card vocabulary-practice" aria-label="单词练习" :aria-busy="busy">
      <div class="vocabulary-practice-header">
        <span>{{ question && !finished ? question.category : '单词练习' }}</span>
        <span v-if="question && !finished">第 {{ questionNumber }} / {{ VOCABULARY_ROUND_SIZE }} 题</span>
        <span v-else>每组最多 {{ VOCABULARY_ROUND_SIZE }} 题</span>
      </div>
      <progress
        v-if="question || finished"
        class="vocabulary-progress"
        aria-label="本组答题进度"
        :value="answered"
        :max="VOCABULARY_ROUND_SIZE"
      />

      <p v-if="error" class="vocabulary-error" role="alert">{{ error }}</p>

      <div v-if="finished" class="vocabulary-state" aria-live="polite">
        <h2>本组练习完成</h2>
        <p>答对 <strong>{{ correctCount }}</strong> / {{ answered }} 题</p>
        <ElButton v-if="hasAvailableWords" type="primary" :loading="busy" @click="anotherRound">再练一组</ElButton>
        <p v-else-if="nextReview">下次复习 {{ nextReview }}（北京时间）</p>
      </div>

      <template v-else-if="question">
        <p class="vocabulary-prompt-label">{{ isEnglishPrompt ? '选出对应的中文' : '选出对应的英文' }}</p>
        <h2 class="vocabulary-prompt" :lang="isEnglishPrompt ? 'en' : 'zh-CN'">{{ question.prompt }}</h2>

        <div class="vocabulary-options" role="group" aria-label="单词选项">
          <button
            v-for="option in question.options"
            :key="option.key"
            type="button"
            class="vocabulary-option"
            :class="{
              selected: !result && selected === option.key,
              correct: result?.correctOption === option.key,
              incorrect: result && !result.correct && result.selectedOption === option.key,
            }"
            :aria-pressed="selected === option.key"
            :disabled="busy || !!result"
            @click="chooseAnswer(option.key)"
          >
            <span class="vocabulary-option-key">{{ option.key }}</span>
            <span :lang="isEnglishPrompt ? 'zh-CN' : 'en'">{{ option.text }}</span>
            <span v-if="result?.correctOption === option.key" class="vocabulary-option-mark" aria-label="正确答案">✓</span>
            <span v-else-if="result && !result.correct && result.selectedOption === option.key" class="vocabulary-option-mark" aria-label="本次错选">×</span>
          </button>
        </div>

        <div v-if="result" class="vocabulary-feedback" :class="{ incorrect: !result.correct }" role="status">
          <strong>{{ result.correct ? '答对了' : '答错了' }} · <span lang="en">{{ result.english }}</span> · {{ result.meaning }}</strong>
          <p v-if="result.explanation">{{ result.explanation }}</p>
          <p class="vocabulary-review-time">下次复习 {{ dateTime(result.nextReviewAt) }}（北京时间）</p>
        </div>

        <div class="vocabulary-actions">
          <ElButton :disabled="busy || !canPrevious" @click="previous">上一题</ElButton>
          <ElButton
            ref="advanceButton"
            type="primary"
            :disabled="busy || !result"
            @click="continuePractice"
          >{{ nextLabel }} <span class="vocabulary-advance-arrow" aria-hidden="true">→</span></ElButton>
        </div>
      </template>

      <div v-else-if="workspace" class="vocabulary-state">
        <h2>{{ hasAvailableWords ? '开始本组练习' : '当前方向已练完' }}</h2>
        <p v-if="!hasAvailableWords && nextReview">下次复习 {{ nextReview }}（北京时间）</p>
        <ElButton v-if="hasAvailableWords" type="primary" :loading="busy" @click="next">开始练习</ElButton>
      </div>

      <p v-else-if="busy" class="vocabulary-state" role="status">正在读取练习进度…</p>
      <div v-else-if="error" class="vocabulary-state">
        <ElButton @click="load">重新读取进度</ElButton>
      </div>
    </section>
  </div>
</template>
