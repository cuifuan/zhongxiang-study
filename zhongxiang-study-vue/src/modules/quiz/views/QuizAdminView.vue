<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElAlert, ElButton, ElDialog, ElInput, ElOption, ElSelect } from 'element-plus'
import { createBank, fetchBanks } from '@/modules/quiz/api/banks'
import type { QuestionBank } from '@/modules/quiz/types/banks'
import { BANK_NAME_LIMIT } from '@/modules/quiz/constants/banks'
import ChoiceBankManager from '@/modules/quiz/components/ChoiceBankManager.vue'
import VocabularyBankManager from '@/modules/quiz/components/VocabularyBankManager.vue'
import ThemeToggle from '@/shared/components/ThemeToggle.vue'
import { GAOXIANG_STUDY_PATH } from '@/modules/quiz/constants/routes'
import { currentAccount, signOut } from '@/auth'
import '@/modules/quiz/styles/quizAdmin.css'
const banks = ref<QuestionBank[]>([])
const selected = ref<number>()
const bank = computed(() => banks.value.find(item => item.id === selected.value))
const error = ref('')
const loading = ref(false)
const saving = ref(false)
const leaving = ref(false)
async function logout() {
  if (leaving.value) {
    return
  }
  leaving.value = true
  try {
    await signOut()
  } finally {
    leaving.value = false
  }
}
const open = ref(false)
const name = ref('')
async function load() {
  loading.value = true
  error.value = ''
  try {
    banks.value = await fetchBanks()
    if (!banks.value.some(item => item.id === selected.value)) {
      selected.value = banks.value[0]?.id
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '题库读取失败'
  } finally {
    loading.value = false
  }
}
async function create() {
  if (saving.value) {
    return
  }
  if (!name.value.trim()) {
    error.value = '请输入题库名称'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const created = await createBank(name.value.trim())
    banks.value.push(created)
    selected.value = created.id
    open.value = false
    name.value = ''
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '新增题库失败'
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>
<template>
  <main class="quiz-bank-page">
    <nav class="quiz-bank-nav" aria-label="学习项目导航">
      <RouterLink :to="GAOXIANG_STUDY_PATH">返回学习中心</RouterLink>
      <span class="quiz-bank-account">{{ currentAccount }}</span>
      <ThemeToggle />
      <ElButton size="small" :loading="leaving" @click="logout">
        退出
      </ElButton>
    </nav>
    <header class="quiz-bank-header">
      <div>
        <h1>
          题库管理
        </h1>
        <p>
          管理自己账号下的题库与选择题。
        </p>
      </div>
      <ElButton :loading="loading" @click="load">
        刷新题库
      </ElButton>
    </header>
    <div class="quiz-bank-toolbar">
      <ElSelect v-model="selected" aria-label="选择题库" placeholder="选择题库" :loading="loading" filterable>
        <ElOption v-for="item in banks" :key="item.id" :label="item.name" :value="item.id" />
      </ElSelect>
      <ElButton type="primary" @click="open = true; error = ''">
        新增题库
      </ElButton>
    </div>
    <ElAlert v-if="error && !open" :title="error" type="error" :closable="false" />
    <VocabularyBankManager v-if="bank?.bankType === 'vocabulary'" :key="bank.id" />
    <ChoiceBankManager v-else-if="bank" :key="bank.id" :bank-id="bank.id" />
    <p v-else-if="!loading && !error" class="quiz-bank-caption">
      还没有题库，点击“新增题库”开始添加选择题。
    </p>
    <ElDialog v-model="open" title="新增题库" width="460px" align-center :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving">
      <ElAlert v-if="error" :title="error" type="error" :closable="false" />
      <label for="bank-name">
        题库名称
      </label>
      <ElInput id="bank-name" v-model="name" :maxlength="BANK_NAME_LIMIT" placeholder="例如 项目管理、英语练习" @keyup.enter="create" />
      <p class="quiz-bank-caption">
        题型：单项选择题。题库保存在当前账号下。
      </p>
      <template #footer>
        <ElButton :disabled="saving" @click="open = false">
          取消
        </ElButton>
        <ElButton type="primary" :loading="saving" @click="create">
          创建题库
        </ElButton>
      </template>
    </ElDialog>
  </main>
</template>
