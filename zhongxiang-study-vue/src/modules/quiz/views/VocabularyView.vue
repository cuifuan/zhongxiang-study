<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton } from 'element-plus'
import { fetchBanks } from '@/modules/quiz/api/banks'
import GaoxiangVocabularyPractice from '@/modules/quiz/components/GaoxiangVocabularyPractice.vue'
import { GAOXIANG_STUDY_PATH } from '@/modules/quiz/constants/routes'
import { VOCABULARY_BANK_CODE, ZHONGXIANG_VOCABULARY_TITLE } from '@/modules/quiz/constants/vocabulary'
import '@/modules/quiz/styles/vocabulary.css'

const checkingBank = ref(true)
const hasBank = ref(false)
const error = ref('')

async function checkBank() {
  checkingBank.value = true
  error.value = ''
  try {
    const banks = await fetchBanks()
    hasBank.value = banks.some(bank => bank.code === VOCABULARY_BANK_CODE)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '题库读取失败，请重试'
  } finally {
    checkingBank.value = false
  }
}

onMounted(checkBank)
</script>

<template>
  <section class="vocabulary-page" aria-labelledby="vocabulary-title">
    <header class="vocabulary-header">
      <div>
        <h1 id="vocabulary-title">{{ ZHONGXIANG_VOCABULARY_TITLE }}</h1>
        <p>练习真题里的英语术语，先复习到期单词，再学新词。</p>
      </div>
      <RouterLink v-if="hasBank" class="vocabulary-study-link" :to="GAOXIANG_STUDY_PATH">
        返回中项学习中心 <span aria-hidden="true">↗</span>
      </RouterLink>
    </header>

    <p v-if="checkingBank" class="vocabulary-card" role="status">正在读取题库…</p>
    <div v-else-if="error" class="vocabulary-card" role="alert">
      <p>{{ error }}</p>
      <ElButton @click="checkBank">重试</ElButton>
    </div>
    <GaoxiangVocabularyPractice v-else-if="hasBank" />
    <div v-else class="vocabulary-card">
      <h2>当前账号没有单词题库</h2>
    </div>
  </section>
</template>
