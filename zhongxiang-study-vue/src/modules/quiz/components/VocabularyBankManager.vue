<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElLoading, ElAlert, ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElPagination, ElSwitch, ElTable, ElTableColumn, ElTag } from 'element-plus'
import { fetchVocabularyWords, importVocabularyWords, saveVocabularyWord } from '@/modules/quiz/api/vocabulary'
import { VOCABULARY_PAGE_SIZE, VOCABULARY_ENGLISH_LIMIT, VOCABULARY_MEANING_LIMIT, VOCABULARY_CATEGORY_LIMIT, VOCABULARY_IMPORT_LIMIT } from '@/modules/quiz/constants/vocabulary'
import type { VocabularyWord, VocabularyWordInput } from '@/modules/quiz/types/vocabulary'

const vLoading = ElLoading.directive

const rows = ref<VocabularyWord[]>([])
const keyword = ref('')
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const editOpen = ref(false)
const importOpen = ref(false)
const editingId = ref<number | null>(null)
const importText = ref('')
const draft = reactive<VocabularyWordInput>({ english: '', meaning: '', category: '课本单词', enabled: true, explanation: '' })
let generation = 0
async function load() {
  const current = ++generation
  loading.value = true
  error.value = ''
  try {
    const result = await fetchVocabularyWords(page.value, keyword.value.trim())
    if (current === generation) {
      rows.value = result.records
      total.value = result.total
      page.value = result.page
    }
  } catch (cause) {
    if (current === generation) {
      rows.value = []
      error.value = cause instanceof Error ? cause.message : '单词库读取失败'
    }
  } finally {
    if (current === generation) {
      loading.value = false
    }
  }
}
function search() {
  page.value = 1
  void load()
}
function edit(word?: VocabularyWord) {
  editingId.value = word?.id ?? null
  Object.assign(draft, word ?? { english: '', meaning: '', category: '课本单词', enabled: true, explanation: '' })
  error.value = ''
  editOpen.value = true
}
async function save() {
  if (busy.value) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    await saveVocabularyWord(editingId.value, { ...draft })
    editOpen.value = false
    notice.value = '单词已保存；调整英文或中文后，该词会重新安排复习。'
    await load()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败'
  } finally {
    busy.value = false
  }
}
async function importWords() {
  if (busy.value) {
    return
  }
  busy.value = true
  error.value = ''
  try {
    const result = await importVocabularyWords(importText.value)
    notice.value = `新增 ${result.inserted} 个单词，跳过 ${result.skipped} 个重复词条，原词条保持不变。`
    importOpen.value = false
    importText.value = ''
    page.value = 1
    await load()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '导入失败'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>

<template>
  <div class="quiz-bank-toolbar">
    <ElInput v-model="keyword" aria-label="搜索英文或中文" placeholder="搜索英文或中文" clearable @keyup.enter="search" @clear="search" />
    <ElButton :loading="loading" @click="search">搜索单词</ElButton>
    <ElButton type="primary" @click="edit()">新增单词</ElButton>
    <ElButton @click="importOpen = true">批量导入</ElButton>
  </div>
  <p class="quiz-bank-caption">基础词库用于四年级复习，不冒充教材词表。每个单词可生成汉译英、英译汉两种选择题。</p>
  <ElAlert v-if="error && !editOpen && !importOpen" :title="error" type="error" :closable="false" show-icon />
  <ElAlert v-if="notice" :title="notice" type="success" :closable="false" show-icon />
  <ElTable v-loading="loading" :data="rows" class="quiz-bank-table" stripe empty-text="没有匹配的单词">
    <ElTableColumn prop="english" label="英文" min-width="160" />
    <ElTableColumn prop="meaning" label="中文" min-width="190" />
    <ElTableColumn prop="category" label="分类" width="120" />
    <ElTableColumn label="状态" width="90"><template #default="{ row }"><ElTag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</ElTag></template></ElTableColumn>
    <ElTableColumn label="操作" width="110"><template #default="{ row }"><ElButton size="small" plain @click="edit(row)">编辑单词</ElButton></template></ElTableColumn>
  </ElTable>
  <ElPagination v-model:current-page="page" :page-size="VOCABULARY_PAGE_SIZE" :total="total" layout="total, prev, pager, next" @current-change="load" class="quiz-bank-pager" />
  <ElDialog v-model="editOpen" :title="editingId === null ? '新增单词' : '编辑单词'" width="520px" align-center :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <ElForm label-position="top" @submit.prevent="save">
      <ElFormItem label="英文"><ElInput v-model="draft.english" :maxlength="VOCABULARY_ENGLISH_LIMIT" placeholder="例如 rabbit" /></ElFormItem>
      <ElFormItem label="中文含义"><ElInput v-model="draft.meaning" :maxlength="VOCABULARY_MEANING_LIMIT" placeholder="例如 兔子" /></ElFormItem>
      <ElFormItem label="分类／单元"><ElInput v-model="draft.category" :maxlength="VOCABULARY_CATEGORY_LIMIT" placeholder="例如 四年级上册 Unit 1" /></ElFormItem>
      <ElFormItem label="解析（可留空）"><ElInput v-model="draft.explanation" type="textarea" :rows="4" /></ElFormItem>
      <ElFormItem label="参与训练"><ElSwitch v-model="draft.enabled" aria-label="启用单词" /></ElFormItem>
    </ElForm>
    <template #footer><ElButton :disabled="busy" @click="editOpen = false">取消</ElButton><ElButton type="primary" :loading="busy" @click="save">保存单词</ElButton></template>
  </ElDialog>
  <ElDialog v-model="importOpen" title="批量导入单词" width="680px" align-center :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <p>从表格复制“英文、中文、分类”三列粘贴，每行一个单词，用Tab分隔。分类可省略，每次最多300行；重复英文跳过，格式有误则整包不导入。</p>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <ElInput v-model="importText" type="textarea" :rows="10" :maxlength="VOCABULARY_IMPORT_LIMIT" aria-label="单词导入内容" placeholder="从表格复制单词列并粘贴到这里" />
    <template #footer><ElButton :disabled="busy" @click="importOpen = false">取消</ElButton><ElButton type="primary" :loading="busy" @click="importWords">导入单词</ElButton></template>
  </ElDialog>
</template>
