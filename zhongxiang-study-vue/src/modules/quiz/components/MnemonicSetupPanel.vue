<script setup lang="ts">
import { computed } from 'vue'
import type { Component } from 'vue'
import { ArrowRight, Back, Files, MagicStick, RefreshRight, Right, Sort, Warning } from '@element-plus/icons-vue'
import { MNEMONIC_GROUPS, MNEMONIC_MODES } from '@/modules/quiz/constants/mnemonic'
import type { MnemonicMode } from '@/modules/quiz/types/mnemonic'

const props = defineProps<{
  groupProgress: { key: string; label: string; total: number; known: number }[]
  groupKey: string
  busy: boolean
}>()

const emit = defineEmits<{
  start: [mode: MnemonicMode, group: string]
  selectGroup: [group: string]
}>()

/** 每个模式配一个图标，卡片才不像是表格里的单元格。 */
const modeIcons: Record<string, Component> = {
  new: MagicStick,
  fiveThreeOne: RefreshRight,
  forward: Right,
  reverse: Back,
  shuffle: Sort,
  wrong: Warning,
  all: Files,
}

/** 分组行合并「全部」与 A—E，顺手把区间拼出来，省得去读 label 字符串。 */
const groupRows = computed(() => {
  const progress = new Map(props.groupProgress.map(group => [group.key, group]))
  return MNEMONIC_GROUPS.map(group => {
    const own = group.key === 'all'
      ? {
          total: props.groupProgress.reduce((sum, item) => sum + item.total, 0),
          known: props.groupProgress.reduce((sum, item) => sum + item.known, 0),
        }
      : progress.get(group.key) ?? { total: 0, known: 0 }
    return {
      key: group.key,
      badge: group.key === 'all' ? '全' : group.key,
      range: `${group.from}—${group.to}`,
      total: own.total,
      known: own.known,
      percent: own.total === 0 ? 0 : Math.round((own.known / own.total) * 100),
    }
  })
})
</script>

<template>
  <div class="mn-free">
    <p class="mn-free-hint">日常不用来这里，首页的「今天 10 条」会自己排。想按组补课再挑。</p>

    <section class="mn-free-block">
      <h3>挑一段</h3>
      <div class="mn-groups">
        <button
          v-for="group in groupRows"
          :key="group.key"
          type="button"
          class="mn-group"
          :class="{ active: groupKey === group.key }"
          :aria-pressed="groupKey === group.key"
          :disabled="busy"
          @click="emit('selectGroup', group.key)"
        >
          <span class="mn-group-badge">{{ group.badge }}</span>
          <span class="mn-group-range">{{ group.range }}</span>
          <span class="mn-group-bar"><i :style="{ width: group.percent + '%' }"></i></span>
          <span class="mn-group-value">{{ group.known }}/{{ group.total }}</span>
        </button>
      </div>
    </section>

    <section class="mn-free-block">
      <h3>挑玩法</h3>
      <div class="mn-modes">
        <button
          v-for="option in MNEMONIC_MODES"
          :key="option.key"
          type="button"
          class="mn-mode"
          :disabled="busy"
          @click="emit('start', option.key, groupKey)"
        >
          <span class="mn-mode-icon"><component :is="modeIcons[option.key]" aria-hidden="true" /></span>
          <span class="mn-mode-text">
            <strong>{{ option.label }}</strong>
            <span>{{ option.hint }}</span>
          </span>
          <ArrowRight class="mn-mode-arrow" aria-hidden="true" />
        </button>
      </div>
    </section>
  </div>
</template>
