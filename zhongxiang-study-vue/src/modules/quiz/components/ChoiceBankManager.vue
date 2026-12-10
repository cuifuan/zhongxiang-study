<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElAlert, ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElOption, ElPagination, ElSelect, ElTable, ElTableColumn } from 'element-plus'
import { fetchBankQuestions, saveBankQuestion } from '@/modules/quiz/api/banks'
import { BANK_OPTION_KEYS, BANK_PAGE_SIZE } from '@/modules/quiz/constants/banks'
import QuestionExplanationInput from '@/modules/quiz/components/QuestionExplanationInput.vue'
import { renderQuestionExplanation } from '@/modules/quiz/utils/questionExplanation'
import type { QuizQuestion } from '@/api/quiz'
import type { BankQuestionInput } from '@/modules/quiz/types/banks'
const props = defineProps<{ bankId: number }>()
const rows = ref<QuizQuestion[]>([])
const keyword = ref('')
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const open = ref(false)
const editing = ref<number | null>(null)
const draft = reactive<BankQuestionInput>({ stem: '', category: '通用', explanation: '', options: ['', '', '', ''], correctOption: 'A' })
let originalQuestion: BankQuestionInput | undefined
let generation = 0
async function load() {
  const current = ++generation
  loading.value = true
  error.value = ''
  try {
    const result = await fetchBankQuestions(props.bankId, keyword.value, page.value)
    if (current === generation) {
      rows.value = result.records
      total.value = result.total
    }
  } catch (cause) {
    if (current === generation) {
      rows.value = []
      error.value = cause instanceof Error ? cause.message : '题目读取失败'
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
function edit(question?: QuizQuestion) {
  editing.value = question?.id ?? null
  const initial: BankQuestionInput = {
    stem: question?.stem ?? '',
    category: question?.category ?? '通用',
    explanation: question?.explanation ?? '',
    options: BANK_OPTION_KEYS.map(key => question?.options.find(option => option.optionKey === key)?.content ?? ''),
    correctOption: question?.options.find(option => option.isCorrect)?.optionKey ?? 'A',
  }
  originalQuestion = question ? initial : undefined
  Object.assign(draft, { ...initial, options: [...initial.options] })
  error.value = ''
  open.value = true
}
async function save() {
  if (busy.value) {
    return
  }
  const original = originalQuestion
  const editsOnlyCategoryAndExplanation = original !== undefined
    && draft.stem === original.stem
    && draft.correctOption === original.correctOption
    && draft.options.every((option, index) => option === original.options[index])
  if (!draft.category.trim()) {
    error.value = '请填写分类'
    return
  }
  if (!editsOnlyCategoryAndExplanation && (!draft.stem.trim() || draft.options.some(option => !option.trim()))) {
    error.value = '请填写题干、分类和四个选项'
    return
  }
  busy.value = true
  error.value = ''
  try {
    const payload = editsOnlyCategoryAndExplanation
      ? { category: draft.category, explanation: draft.explanation }
      : { ...draft, options: [...draft.options] }
    await saveBankQuestion(props.bankId, editing.value, payload)
    open.value = false
    notice.value = '题目已保存'
    await load()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <form class="quiz-bank-toolbar" @submit.prevent="search">
    <ElInput v-model="keyword" placeholder="搜索题号或题干" aria-label="搜索题目" clearable @clear="search" />
    <ElButton native-type="submit" :loading="loading">
      搜索
    </ElButton>
    <ElButton type="primary" @click="edit()">
      新增题目
    </ElButton>
    <ElButton :loading="loading" @click="load">
      刷新
    </ElButton>
  </form>
  <ElAlert v-if="error && !open" :title="error" type="error" :closable="false" />
  <ElAlert v-if="notice" :title="notice" type="success" :closable="false" />
  <p class="quiz-bank-caption">
    共 {{ total }} 题 · 单项选择题 · 展开查看完整题目
  </p>
  <ElTable :data="rows" row-key="id" stripe class="quiz-bank-table" empty-text="暂无题目，可以点击新增题目">
    <ElTableColumn type="expand">
      <template #default="{ row }">
        <div class="quiz-bank-detail">
          <p class="quiz-bank-stem">
            {{ row.stem }}
          </p>
          <p v-for="option in row.options" :key="option.optionKey" :class="{ 'quiz-bank-correct': option.isCorrect }">
            {{ option.optionKey }}. {{ option.content }} {{ option.isCorrect ? '（正确答案）' : '' }}
          </p>
          <template v-if="row.explanation">
            <h3>
              解析
            </h3>
            <div class="quiz-bank-stem" v-html="renderQuestionExplanation(row.explanation)" />
          </template>
        </div>
      </template>
    </ElTableColumn>
    <ElTableColumn prop="stem" label="题干" min-width="260" show-overflow-tooltip />
    <ElTableColumn prop="category" label="分类" min-width="120" />
    <ElTableColumn label="答案" width="80">
      <template #default="{ row }">
        {{ row.options.find((option: { isCorrect: boolean }) => option.isCorrect)?.optionKey }}
      </template>
    </ElTableColumn>
    <ElTableColumn label="操作" width="100">
      <template #default="{ row }">
        <ElButton size="small" @click="edit(row)">
          编辑
        </ElButton>
      </template>
    </ElTableColumn>
  </ElTable>
  <ElPagination v-model:current-page="page" :page-size="BANK_PAGE_SIZE" :total="total" layout="total, prev, pager, next" class="quiz-bank-pager" @current-change="load" />
  <ElDialog v-model="open" :title="editing === null ? '新增选择题' : '编辑选择题'" width="720px" align-center :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <ElForm label-position="top" @submit.prevent="save">
      <ElFormItem label="题干">
        <ElInput v-model="draft.stem" type="textarea" :rows="4" />
      </ElFormItem>
      <ElFormItem label="分类">
        <ElInput v-model="draft.category" />
      </ElFormItem>
      <ElFormItem v-for="(key, index) in BANK_OPTION_KEYS" :key="key" :label="`选项 ${key}`">
        <ElInput v-model="draft.options[index]" type="textarea" :rows="2" />
      </ElFormItem>
      <ElFormItem label="正确答案">
        <ElSelect v-model="draft.correctOption">
          <ElOption v-for="key in BANK_OPTION_KEYS" :key="key" :value="key" :label="key" />
        </ElSelect>
      </ElFormItem>
      <ElFormItem label="解析（可留空）">
        <QuestionExplanationInput v-if="open" v-model="draft.explanation" :disabled="busy" />
      </ElFormItem>
    </ElForm>
    <template #footer>
      <ElButton :disabled="busy" @click="open = false">
        取消
      </ElButton>
      <ElButton type="primary" :loading="busy" @click="save">
        保存题目
      </ElButton>
    </template>
  </ElDialog>
</template>
