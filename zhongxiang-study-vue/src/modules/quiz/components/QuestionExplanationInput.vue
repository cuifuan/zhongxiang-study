<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { readQuestionExplanation, renderQuestionExplanation } from '@/modules/quiz/utils/questionExplanation'

const props = defineProps<{ disabled?: boolean; autofocus?: boolean; label?: string }>()
const model = defineModel<string>({ required: true })
const input = ref<HTMLDivElement>()
const redTextColor = '#d04444'
let editorSelection: Range | undefined

onMounted(() => {
  const editor = input.value
  if (editor) {
    editor.innerHTML = renderQuestionExplanation(model.value)
    if (props.autofocus) {
      editor.focus()
    }
  }
})

function updateDraft() {
  if (input.value) {
    model.value = readQuestionExplanation(input.value)
  }
}

function rememberSelection() {
  const selection = window.getSelection()
  if (input.value && selection?.rangeCount && input.value.contains(selection.getRangeAt(0).commonAncestorContainer)) {
    editorSelection = selection.getRangeAt(0).cloneRange()
  }
}

function formatSelection(format: 'bold' | 'foreColor') {
  const editor = input.value
  const selection = window.getSelection()
  if (!editor || !selection || props.disabled) {
    return
  }
  rememberSelection()
  editor.focus()
  if (editorSelection && editor.contains(editorSelection.commonAncestorContainer)) {
    selection.removeAllRanges()
    selection.addRange(editorSelection)
  }
  // Native editing commands preserve the browser's undo history.
  document.execCommand('styleWithCSS', false, 'false')
  document.execCommand(format, false, format === 'foreColor' ? redTextColor : undefined)
  rememberSelection()
  updateDraft()
}

function pasteText(event: ClipboardEvent) {
  const text = event.clipboardData?.getData('text/plain')
  if (text) {
    document.execCommand('insertText', false, text)
    updateDraft()
  }
}

</script>

<template>
  <div class="study-explanation-format" role="group" aria-label="解析格式">
    <button type="button" class="btn" :disabled="disabled" @mousedown.prevent @click="formatSelection('bold')">
      <strong>加粗</strong>
    </button>
    <button type="button" class="btn" :disabled="disabled" @mousedown.prevent @click="formatSelection('foreColor')">
      <span :style="{ color: redTextColor }">标红</span>
    </button>
  </div>
  <div
    ref="input"
    class="study-explanation-input"
    role="textbox"
    aria-multiline="true"
    :aria-label="label ?? '解析'"
    :aria-readonly="disabled"
    :contenteditable="!disabled"
    @input="updateDraft"
    @blur="rememberSelection"
    @paste.prevent="pasteText"
    @drop.prevent
  />
</template>

<style scoped>
.study-explanation-format {
  display: flex;
  width: 100%;
  flex-wrap: wrap;
  gap: 6px;
}

.study-explanation-format .btn {
  min-height: 32px;
}

.study-explanation-input {
  width: 100%;
  min-width: 0;
  min-height: 125px;
  height: var(--question-explanation-height, 150px);
  box-sizing: border-box;
  margin: 6px 0 8px;
  padding: 8px 10px;
  overflow: auto;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  resize: vertical;
  border: 1px solid var(--line-strong);
  border-radius: 9px;
  background: var(--card);
  color: var(--text);
}

.study-explanation-input:focus-visible {
  outline: 2px solid var(--blue);
  outline-offset: 2px;
}
</style>
