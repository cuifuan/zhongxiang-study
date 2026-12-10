<script setup lang="ts">
import { ref } from 'vue'
import { EditPen } from '@element-plus/icons-vue'
import { saveQuestionExplanation } from '@/modules/quiz/api/admin'
import QuestionExplanationInput from '@/modules/quiz/components/QuestionExplanationInput.vue'
import type { QuizQuestion } from '@/api/quiz'

const props = defineProps<{ question: QuizQuestion }>()
const emit = defineEmits<{ saved: [question: QuizQuestion] }>()
const editing = ref(false)
const saving = ref(false)
const draft = ref('')
const error = ref('')
const notice = ref('')
function begin() {
  draft.value = props.question.explanation ?? ''
  editing.value = true
  error.value = ''
  notice.value = ''
}

async function save() {
  if (saving.value) {
    return
  }
  saving.value = true
  error.value = ''
  try {
    const updated = await saveQuestionExplanation(props.question.id, draft.value)
    emit('saved', updated)
    editing.value = false
    notice.value = `${updated.code} 解析已保存`
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '解析保存失败，请重试'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="study-explanation-editor">
    <template v-if="editing">
      <p class="study-explanation-label">修改 {{ question.code }} 的解析</p>
      <QuestionExplanationInput v-model="draft" :disabled="saving" autofocus :label="`修改 ${question.code} 的解析`" />
      <p v-if="error" class="error-panel" role="alert">{{ error }}</p>
      <div class="study-actions">
        <button type="button" class="btn primary" :disabled="saving || draft.trim() === (question.explanation ?? '')" @click="save">
          {{ saving ? '保存中…' : '保存解析' }}
        </button>
        <button type="button" class="btn" :disabled="saving" @click="editing = false">取消</button>
      </div>
    </template>
    <template v-else>
      <button type="button" class="btn study-edit-explanation" @click="begin"><EditPen aria-hidden="true" /> 修改解析</button>
      <span v-if="notice" class="study-save-notice" role="status">{{ notice }}</span>
    </template>
  </div>
</template>
