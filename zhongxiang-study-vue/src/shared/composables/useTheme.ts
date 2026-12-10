import { computed, ref } from 'vue'

export type ThemeMode = 'light' | 'dark' | 'sepia'

/** 切换顺序：白天 → 黑夜 → 护眼 → 白天。 */
const THEME_ORDER: ThemeMode[] = ['light', 'dark', 'sepia']
const THEME_STORAGE_KEY = 'zhongxiang.ui.theme'
const DEFAULT_THEME: ThemeMode = 'light'
const theme = ref<ThemeMode>(DEFAULT_THEME)
const isDark = computed(() => theme.value === 'dark')
const isSepia = computed(() => theme.value === 'sepia')

function isThemeMode(value: string | null): value is ThemeMode {
  return value === 'light' || value === 'dark' || value === 'sepia'
}

function applyTheme() {
  document.documentElement.classList.toggle('dark', isDark.value)
  document.documentElement.dataset.theme = theme.value
  // 护眼仍是浅色底，只是换成暖色纸面。
  document.documentElement.style.colorScheme = isDark.value ? 'dark' : 'light'
}

function persistTheme() {
  try {
    localStorage.setItem(THEME_STORAGE_KEY, theme.value)
  } catch {
    // 浏览器禁用存储时，只影响刷新后的记忆，不影响当前页面切换。
  }
}

export function initializeTheme() {
  try {
    const savedTheme = localStorage.getItem(THEME_STORAGE_KEY)
    if (isThemeMode(savedTheme)) {
      theme.value = savedTheme
    }
  } catch {
    // 浏览器禁用存储时，仍允许本次页面切换主题。
  }
  applyTheme()
}

export function setTheme(mode: ThemeMode) {
  theme.value = mode
  applyTheme()
  persistTheme()
}

function toggleTheme() {
  const currentIndex = THEME_ORDER.indexOf(theme.value)
  const nextIndex = (currentIndex + 1) % THEME_ORDER.length
  setTheme(THEME_ORDER[nextIndex])
}

export function useTheme() {
  return { theme, isDark, isSepia, setTheme, toggleTheme }
}
