<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listDialogueStudy, saveDialogueStudy } from '@/modules/quiz/api/dialogueStudy'
import type { DialogueStudyEntry, DialogueStudyRecord } from '@/modules/quiz/api/dialogueStudy'

const emit = defineEmits<{ synced: [] }>()
const records = ref<DialogueStudyEntry[]>([])
const input = ref('')
const loading = ref(false)
const syncing = ref(false)
const canLoadMore = ref(false)
const loadError = ref('')
const syncError = ref('')
const receipt = ref('')
const kindLabels: Record<DialogueStudyRecord['kind'], string> = {
  choice: '选择题',
  variation: '自编变式',
  case: '案例分析',
  essay: '论文',
}

async function load(before?: number) {
  loading.value = true
  loadError.value = ''
  try {
    const page = await listDialogueStudy(before)
    records.value = before === undefined ? page : [...records.value, ...page]
    canLoadMore.value = page.length > 0
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : '读取 AI 对话记录失败'
  } finally {
    loading.value = false
  }
}

async function sync() {
  if (!input.value.trim() || syncing.value || loading.value) {
    return
  }
  syncing.value = true
  syncError.value = ''
  receipt.value = ''
  let created = 0
  let existing = 0
  let hasChoice = false
  try {
    const parsed: unknown = JSON.parse(input.value)
    const batch = Array.isArray(parsed) ? parsed : [parsed]
    if (!batch.length || !batch.every(record => record && typeof record === 'object' && !Array.isArray(record))) {
      throw new Error('请粘贴一条记录，或由多条记录组成的 JSON 数组')
    }
    for (const record of batch) {
      const result = await saveDialogueStudy(record)
      hasChoice ||= result.sessionId !== null
      if (result.created) {
        created += 1
      } else {
        existing += 1
      }
    }
    input.value = ''
  } catch (error) {
    const detail = error instanceof SyntaxError
      ? '请粘贴 AI 提供的 JSON 内容'
      : error instanceof Error ? error.message : '同步失败'
    syncError.value = `第 ${created + existing + 1} 条未确认入库。\n${detail}`
  } finally {
    if (created + existing > 0) {
      receipt.value = `新增 ${created} 条，已同步过 ${existing} 条。`
      if (hasChoice) {
        emit('synced')
      }
      await load()
    }
    syncing.value = false
  }
}

function loadMore() {
  const last = records.value.at(-1)
  if (last) {
    void load(last.id)
  }
}

onMounted(() => void load())
</script>

<template>
  <section class="study-panel dialogue-study">
    <h2>AI 对话</h2>
    <details>
      <summary>同步学习</summary>
      <form class="dialogue-study-form" @submit.prevent="sync">
        <label for="dialogue-study-input">对话学习记录（JSON）</label>
        <textarea
          id="dialogue-study-input"
          v-model="input"
          rows="4"
          :disabled="syncing"
          spellcheck="false"
        />
        <button class="btn primary" type="submit" :disabled="syncing || loading || !input.trim()">
          {{ syncing ? '正在同步…' : '同步到当前账号' }}
        </button>
        <p v-if="receipt" role="status">{{ receipt }}</p>
        <p v-if="syncError" class="error-panel dialogue-study-text" role="alert">{{ syncError }}</p>
      </form>
    </details>
    <p v-if="loadError" class="error-panel" role="alert">{{ loadError }}</p>
    <button v-if="loadError" class="btn" :disabled="loading || syncing" @click="load()">重新加载</button>
    <p v-else-if="!records.length" role="status">
      {{ loading ? '正在读取对话学习记录…' : '暂无已同步的对话学习记录。' }}
    </p>
    <details v-for="entry in records" :key="entry.id" class="dialogue-study-entry">
      <summary>{{ entry.record.practiceDate }} · {{ kindLabels[entry.record.kind] }} · {{ entry.record.title }}</summary>
      <dl>
        <dt>题面或来源<span v-if="entry.record.questionCode"> · {{ entry.record.questionCode }}</span></dt>
        <dd>{{ entry.record.prompt }}</dd>
        <dt>你的作答</dt>
        <dd>{{ entry.record.answer }}</dd>
        <dt>批改</dt>
        <dd>{{ entry.record.assessment }}</dd>
        <dt>下次起点</dt>
        <dd>{{ entry.record.nextStep }}</dd>
      </dl>
    </details>
    <button v-if="canLoadMore && !loadError" class="btn" :disabled="loading || syncing" @click="loadMore">
      {{ loading ? '正在加载…' : '加载更早的同步记录' }}
    </button>
  </section>
</template>

<style scoped>
.dialogue-study-form {
  display: grid;
  gap: 0.5rem;
  margin-block: 0.75rem;
}
.dialogue-study-form .btn {
  justify-self: start;
}
.dialogue-study-form textarea {
  box-sizing: border-box;
  width: 100%;
  resize: vertical;
}
.dialogue-study-entry {
  margin-block: 0.75rem;
  overflow-wrap: anywhere;
}
.dialogue-study-entry dt {
  font-weight: 600;
}
.dialogue-study-entry dd {
  margin: 0 0 0.75rem;
  white-space: pre-wrap;
}
.dialogue-study-text {
  white-space: pre-line;
}
</style>
