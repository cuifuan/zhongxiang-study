<script setup lang="ts">
import { Moon, Sunny, View } from '@element-plus/icons-vue'
import { useTheme } from '@/shared/composables/useTheme'
import type { ThemeMode } from '@/shared/composables/useTheme'

const { theme, setTheme } = useTheme()

const THEME_OPTIONS: { mode: ThemeMode; label: string; icon: typeof Sunny }[] = [
  { mode: 'light', label: '白天', icon: Sunny },
  { mode: 'dark', label: '黑夜', icon: Moon },
  { mode: 'sepia', label: '护眼', icon: View },
]
</script>

<template>
  <div class="theme-switch" role="group" aria-label="主题模式">
    <button
      v-for="option in THEME_OPTIONS"
      :key="option.mode"
      type="button"
      class="theme-switch-option"
      :class="{ active: theme === option.mode }"
      :aria-pressed="theme === option.mode"
      :title="option.label"
      @click="setTheme(option.mode)"
    >
      <component :is="option.icon" aria-hidden="true" />
      <span class="theme-switch-label">{{ option.label }}</span>
    </button>
  </div>
</template>

<style scoped>
.theme-switch {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border: 1px solid var(--line-strong, var(--app-border));
  border-radius: 999px;
  background: var(--card, var(--app-surface));
}

.theme-switch .theme-switch-option {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-height: 30px;
  padding: 4px 10px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--muted, var(--app-secondary));
  font-size: 12.5px;
  font-weight: 600;
  line-height: 1;
  transition: background-color .16s ease, color .16s ease;
}

.theme-switch .theme-switch-option svg {
  width: 14px;
  height: 14px;
}

.theme-switch .theme-switch-option:hover {
  background: var(--nav-hover, var(--el-color-primary-light-9));
  color: var(--text, var(--app-text));
}

.theme-switch .theme-switch-option.active {
  background: var(--blue-soft, var(--el-color-primary-light-9));
  color: var(--blue, var(--app-primary));
}

.theme-switch .theme-switch-option:focus-visible {
  outline: 2px solid var(--blue, var(--app-primary));
  outline-offset: 2px;
}

@media (max-width: 600px) {
  .theme-switch .theme-switch-label {
    display: none;
  }

  .theme-switch .theme-switch-option {
    padding: 4px 9px;
  }
}
</style>
