<script setup lang="ts">
import { computed } from 'vue'
import { ElButton, ElTooltip } from 'element-plus'
import { Moon, Sunny, View } from '@element-plus/icons-vue'
import { useTheme } from '@/shared/composables/useTheme'
import type { ThemeMode } from '@/shared/composables/useTheme'

const { theme, toggleTheme } = useTheme()

const THEME_LABELS: Record<ThemeMode, string> = { light: '白天', dark: '黑夜', sepia: '护眼' }
const THEME_ICONS = { light: Sunny, dark: Moon, sepia: View }

/** 单按钮循环切换：显示当前模式图标，提示下一步会切到什么。 */
const currentLabel = computed(() => THEME_LABELS[theme.value])
const nextLabel = computed(() => {
  if (theme.value === 'light') {
    return THEME_LABELS.dark
  }
  if (theme.value === 'dark') {
    return THEME_LABELS.sepia
  }
  return THEME_LABELS.light
})
const label = computed(() => `当前${currentLabel.value}，点击切换为${nextLabel.value}`)
</script>

<template>
  <ElTooltip :content="label" placement="bottom">
    <ElButton class="theme-toggle" :icon="THEME_ICONS[theme]" :aria-label="label" :title="label" @click="toggleTheme" />
  </ElTooltip>
</template>

<style scoped>
.theme-toggle.el-button { width: 32px; height: 32px; padding: 7px; border-radius: 6px; color: var(--app-secondary); background: var(--app-surface); border-color: var(--app-border); box-shadow: none; }
.theme-toggle.el-button:hover { color: var(--app-primary); border-color: var(--el-color-primary-light-5); background: var(--el-color-primary-light-9); }
</style>
