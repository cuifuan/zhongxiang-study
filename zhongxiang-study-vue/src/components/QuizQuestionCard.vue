<script setup lang="ts">
import { computed } from 'vue'
import DOMPurify from 'dompurify'
import type { QuizQuestion } from '@/api/quiz'
import { renderQuizStem } from '@/lib/quizMaterial'
import QuizFigures from '@/modules/quiz/components/QuizFigures.vue'
import { renderQuestionExplanation } from '@/modules/quiz/utils/questionExplanation'
const props = defineProps<{
  question: QuizQuestion; selected?: string | null; answer?: string; revealed?: boolean; busy?: boolean
  showCode?: boolean; answerPreview?: boolean; wrongTimes?: number
  /** 每日 20 题等分栏版式：左栏只要题干与选项，解析交给右栏渲染。 */
  hideFeedback?: boolean
  /** 只渲染解析块（右侧解析面板用），题干与选项不重复出现。 */
  onlyFeedback?: boolean
}>()
const emit = defineEmits<{ choose: [key: string] }>()
const correct = computed(() => props.answer ?? props.question.options.find(o => o.isCorrect)?.optionKey)
const source = computed(() => props.question.sourceRef.replace(/#Q(\d+)$/, ' 第$1题'))
const optionNotes = computed(() => props.question.options
  .filter(o => o.analysis)
  .map(o => ({ optionKey: o.optionKey, analysis: DOMPurify.sanitize(o.analysis as string) })))
</script>

<template>
  <div class="question-card" :class="{ 'is-feedback-only': onlyFeedback }">
    <template v-if="!onlyFeedback">
      <div class="quiz-top">
        <span v-if="showCode" class="quiz-code">{{ question.code }}</span>
        <slot name="meta" />
        <span>{{ source }}</span><span class="pill">{{ question.category }}<template v-if="question.subcategory"> · {{ question.subcategory }}</template></span>
        <span v-if="question.textbookEdition === 3" class="pill edition">第 3 版口径</span>
        <span v-if="wrongTimes && wrongTimes > 0" class="pill wrong-times" :title="`历史答错 ${wrongTimes} 次`">错 {{ wrongTimes }} 次</span>
        <slot name="count" />
      </div>
      <slot name="progress" />
      <div class="stem" v-html="renderQuizStem(question)" />
      <QuizFigures v-if="question.figures?.length" :figures="question.figures" />
      <p v-if="!question.figures?.length && /图中|如[下上]?表|下表|表所示|如[下上]?图|图所示/.test(question.stem) && !question.stem.includes('\n')" class="table-hint">原卷此题含图表，请核对上方卷次题号；如题面缺少必要条件，先跳过。</p>
      <div class="options">
        <button v-for="option in question.options" :key="option.optionKey" class="opt"
          :class="{ 'is-picked': !revealed && option.optionKey === selected, 'is-right': revealed && option.optionKey === correct, 'is-wrong': revealed && option.optionKey === selected && selected !== correct }"
          :aria-pressed="revealed ? undefined : option.optionKey === selected" :disabled="revealed || busy" @click="emit('choose', option.optionKey)">
          <span class="letter">{{ option.optionKey }}</span><span>{{ option.content }}</span>
        </button>
      </div>
    </template>
    <div v-if="revealed && !hideFeedback" class="feedback show" :class="selected === correct || answerPreview ? 'ok' : 'no'" role="status">
      <div v-if="answerPreview">正确答案 {{ correct }}</div>
      <div v-else>{{ selected ? (selected === correct ? '回答正确' : '回答错误') + '：你选 ' + selected + '，答案 ' + correct : '答案 ' + correct + '（旧记录没有保存当时所选）' }}</div>
      <ul v-if="optionNotes.length" class="option-notes">
        <li v-for="note in optionNotes" :key="note.optionKey"
          :class="{ 'is-answer': note.optionKey === correct, 'is-pick': note.optionKey === selected && selected !== correct }">
          <span class="letter">{{ note.optionKey }}</span><span class="note" v-html="note.analysis"></span>
        </li>
      </ul>
      <div class="exp" v-html="renderQuestionExplanation(question.explanation || '原卷未提供解析。')" />
    </div>
    <slot />
  </div>
</template>
