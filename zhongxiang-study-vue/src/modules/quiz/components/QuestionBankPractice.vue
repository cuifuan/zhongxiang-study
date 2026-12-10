<script setup lang="ts">
import { computed, defineAsyncComponent, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton } from 'element-plus'
import { fetchBanks } from '@/modules/quiz/api/banks'
import { PRACTICE_QUERY_VALUE } from '@/modules/quiz/constants/banks'
import type { QuestionBank } from '@/modules/quiz/types/banks'
import MobileChoicePractice from '@/modules/quiz/components/MobileChoicePractice.vue'
import MobileVocabularyPractice from '@/modules/quiz/components/MobileVocabularyPractice.vue'
const QuizStudySummary = defineAsyncComponent(() => import('@/modules/quiz/components/QuizStudySummary.vue'))
const route = useRoute()
const router = useRouter()
const banks = ref<QuestionBank[]>([])
const error = ref('')
const loading = ref(true)
const practicing = computed(() => route.query.practice === PRACTICE_QUERY_VALUE)
const bank = computed(() => banks.value.find(item => String(item.id) === route.query.bank))
async function load() {
  loading.value = true
  error.value = ''
  try {
    banks.value = await fetchBanks()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '题库读取失败'
  } finally {
    loading.value = false
  }
}
async function enterBank(item: QuestionBank) {
  await router.push({ query: { bank: String(item.id), direction: route.query.direction, practice: PRACTICE_QUERY_VALUE } })
}
onMounted(load)
</script>
<template>
  <div v-if="!practicing" class="quiz-bank-home">
  <QuizStudySummary v-if="!loading" />
  <section class="quiz-bank-list-page" aria-labelledby="bank-list-title">
    <header class="quiz-bank-list-heading">
      <div><h1 id="bank-list-title">我的题库</h1><p>选择题库，开始练习</p></div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </header>
    <p v-if="loading" class="quiz-bank-list-state" role="status">正在读取题库…</p>
    <div v-else-if="error" class="quiz-bank-list-state" role="alert">
      <p>{{ error }}</p><el-button @click="load">重试</el-button>
    </div>
    <template v-else-if="banks.length">
      <div class="quiz-bank-list-columns" aria-hidden="true"><span>题库名称</span><span>题型</span><span>操作</span></div>
      <ul class="quiz-bank-list">
        <li v-for="item in banks" :key="item.id" class="quiz-bank-list-row">
          <span class="quiz-bank-icon" :class="{ vocabulary: item.bankType === 'vocabulary' }" aria-hidden="true">{{ item.bankType === 'vocabulary' ? 'Aa' : '题' }}</span>
          <div class="quiz-bank-list-name"><h2>{{ item.name }}</h2>
          </div>
          <span class="quiz-bank-list-type">{{ item.bankType === 'vocabulary' ? '单词练习' : '选择题' }}</span>
          <button type="button" class="quiz-bank-enter" :aria-label="`进入刷题：${item.name}`" @click="enterBank(item)">进入刷题</button>
        </li>
      </ul>
    </template>
    <p v-else class="quiz-bank-list-state">当前账号还没有题库，请先到学习模块的题库管理新增。</p>
  </section>
  </div>
  <p v-else-if="loading" class="quiz-mobile-message" role="status">正在读取题库…</p>
  <div v-else-if="error" class="quiz-mobile-message" role="alert">
    <p>{{ error }}</p><el-button @click="load">重试</el-button>
  </div>
  <MobileVocabularyPractice v-else-if="bank?.bankType === 'vocabulary'" :key="bank.id" />
  <MobileChoicePractice v-else-if="bank" :key="bank.id" :bank-id="bank.id" />
  <div v-else class="quiz-mobile-message"><p>题库不存在或当前账号无法访问。</p><RouterLink :to="{ query: {} }">返回题库列表</RouterLink></div>
</template>
