<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElAlert, ElButton, ElForm, ElFormItem, ElInput, ElIcon, ElSkeleton } from 'element-plus'
import { User, Lock, Reading, Grid, Setting, Right } from '@element-plus/icons-vue'
import { createAccount, firstRunPending, signIn } from '@/auth'
import { APP_NAME } from '@/shared/constants/app'
import ThemeToggle from '@/shared/components/ThemeToggle.vue'
import '@/modules/auth/styles/login.css'

const mode = ref<'checking' | 'login' | 'setup'>('checking')
const checkError = ref('')

const account = ref('')
const password = ref('')
const confirmPassword = ref('')
const error = ref('')
const submitting = ref(false)

async function checkFirstRun() {
  mode.value = 'checking'
  checkError.value = ''
  try {
    mode.value = (await firstRunPending()) ? 'setup' : 'login'
  } catch (cause) {
    checkError.value = cause instanceof Error ? cause.message : '无法确认账号状态'
    mode.value = 'login'
  }
}

onMounted(checkFirstRun)

function validate(): boolean {
  error.value = ''
  const name = account.value.trim()
  if (!name) {
    error.value = '请输入用户名'
    return false
  }
  if (mode.value === 'setup' && (name.length < 2 || name.length > 32)) {
    error.value = '用户名长度需在 2 到 32 之间'
    return false
  }
  if (!password.value) {
    error.value = '请输入密码'
    return false
  }
  if (mode.value === 'setup') {
    if (password.value.length < 8 || password.value.length > 20) {
      error.value = '密码长度需在 8 到 20 之间'
      return false
    }
    if (password.value !== confirmPassword.value) {
      error.value = '两次输入的密码不一致'
      return false
    }
  }
  return true
}

async function submit() {
  if (submitting.value || mode.value === 'checking' || !validate()) {
    return
  }
  submitting.value = true
  try {
    if (mode.value === 'setup') {
      await createAccount(account.value.trim(), password.value)
    } else {
      await signIn(account.value.trim(), password.value)
    }
    password.value = ''
    confirmPassword.value = ''
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '请求失败，请检查后端连接'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-theme-toggle"><ThemeToggle /></div>
    <a class="login-skip" href="#login-form">跳到登录表单</a>
    <div class="login-identity">
      <span class="login-brand-mark" aria-hidden="true">中<span /></span>
      <span>{{ APP_NAME }}</span>
    </div>
    <div class="login-brand-panel">
      <div class="login-brand-content">
        <span class="login-brand-label">ZHONGXIANG STUDY</span>
        <h1>刷题有据，<br />进度可见。</h1>
        <p>选择题、案例与口诀，都保存在这台电脑上。</p>
        <div class="login-features">
          <span><ElIcon><Reading /></ElIcon>每日练测</span>
          <span><ElIcon><Grid /></ElIcon>错题追踪</span>
          <span><ElIcon><Setting /></ElIcon>本机存储</span>
        </div>
      </div>
      <span class="login-brand-foot">系统集成项目管理工程师 · 第 3 版</span>
    </div>
    <main class="login-form-panel">
      <div class="login-form-container">
        <template v-if="mode === 'checking'">
          <h2>正在检查本机账号</h2>
          <p class="login-form-description">首次启动需要先创建一个账号</p>
          <ElSkeleton :rows="3" animated />
        </template>

        <template v-else>
          <h2>{{ mode === 'setup' ? '首次使用，创建账号' : '欢迎回来' }}</h2>
          <p class="login-form-description">
            {{ mode === 'setup' ? '账号与学习数据只保存在这台电脑上' : `登录${APP_NAME}` }}
          </p>
          <ElAlert
            v-if="checkError"
            class="login-check-error"
            :title="checkError"
            type="warning"
            :closable="false"
            show-icon
          >
            <template #default>
              仍可尝试登录；若确实没有账号，请确认后台服务已启动后
              <ElButton link type="primary" @click="checkFirstRun">重新检查</ElButton>
            </template>
          </ElAlert>
          <ElForm id="login-form" class="login-form" label-position="top" novalidate @submit.prevent="submit">
            <ElFormItem :label="mode === 'setup' ? '用户名' : '账号'" for="login-account">
              <ElInput
                id="login-account"
                v-model="account"
                size="large"
                :prefix-icon="User"
                autocomplete="username"
                :placeholder="mode === 'setup' ? '2–32 位，例如 ekko' : '请输入账号'"
                :disabled="submitting"
              />
            </ElFormItem>
            <ElFormItem :label="mode === 'setup' ? '密码（8–20 位）' : '密码'" for="login-password">
              <ElInput
                id="login-password"
                v-model="password"
                size="large"
                :prefix-icon="Lock"
                type="password"
                show-password
                :autocomplete="mode === 'setup' ? 'new-password' : 'current-password'"
                :placeholder="mode === 'setup' ? '设置 8–20 位密码' : '请输入密码'"
                :disabled="submitting"
              />
            </ElFormItem>
            <ElFormItem v-if="mode === 'setup'" label="确认密码" for="login-password-confirm">
              <ElInput
                id="login-password-confirm"
                v-model="confirmPassword"
                size="large"
                :prefix-icon="Lock"
                type="password"
                show-password
                autocomplete="new-password"
                placeholder="再输入一次密码"
                :disabled="submitting"
              />
            </ElFormItem>
            <div class="login-feedback" aria-live="polite">
              <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
            </div>
            <ElButton class="login-submit" type="primary" native-type="submit" size="large" :loading="submitting">
              <template v-if="submitting">{{ mode === 'setup' ? '正在创建' : '正在登录' }}</template>
              <template v-else>{{ mode === 'setup' ? '创建并进入' : '登 录' }}</template>
              <ElIcon v-if="!submitting" class="login-submit-arrow"><Right /></ElIcon>
            </ElButton>
          </ElForm>
          <p v-if="mode === 'setup'" class="login-session-note">
            <ElIcon><Lock /></ElIcon>账号只保存在本机，请记牢密码，忘记后无法找回
          </p>
          <p v-else class="login-session-note"><ElIcon><Lock /></ElIcon>登录后继续学习</p>
        </template>
      </div>
      <footer class="login-footer">ZHONGXIANG STUDY · 中项学习中心</footer>
    </main>
  </div>
</template>
