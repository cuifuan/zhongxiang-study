<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton, ElIcon } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { currentAccount, restoreSession } from '@/auth'
import LoginView from '@/views/LoginView.vue'

const router = useRouter()
const checkingSession = ref(true)
const sessionError = ref('')

async function checkSession() {
  checkingSession.value = true
  sessionError.value = ''
  try {
    await router.isReady()
    await restoreSession()
  } catch {
    sessionError.value = '暂时无法验证登录状态，请检查后端连接后重试。'
  } finally {
    checkingSession.value = false
  }
}

onMounted(checkSession)
</script>

<template>
  <div v-if="checkingSession" class="session-check" role="status">
    <ElIcon class="is-loading"><Loading /></ElIcon>
    <p>正在验证登录状态…</p>
  </div>
  <div v-else-if="sessionError" class="session-check" role="alert">
    <p>{{ sessionError }}</p>
    <ElButton type="primary" @click="checkSession">重新连接</ElButton>
  </div>
  <LoginView v-else-if="!currentAccount" />
  <RouterView v-else />
</template>

<style scoped>
.session-check { min-height: 100dvh; display: flex; flex-direction: column; justify-content: center; align-items: center; gap: 12px; padding: 32px; color: var(--app-secondary); }
.session-check p { margin: 0; }
.session-check > .el-icon { color: var(--app-primary); font-size: 26px; }
</style>