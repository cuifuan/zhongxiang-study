<script setup lang="ts">
import { MNEMONIC_STATUS_LABELS } from '@/modules/quiz/constants/mnemonic'
import type { MnemonicItem } from '@/modules/quiz/types/mnemonic'

defineProps<{ items: MnemonicItem[] }>()

const emit = defineEmits<{ retest: []; close: [] }>()

/** 只显示日期与时刻，避免整串 ISO 时间占满列宽。 */
function formatTime(value: string | null) {
  if (value === null) {
    return '—'
  }
  const date = new Date(value)
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${month}-${day}`
}
</script>

<template>
  <section class="mnemonic-panel mnemonic-wrongbook">
    <header class="mnemonic-wrongbook-head">
      <div>
        <h2>错题本 <span class="mnemonic-wrongbook-count">{{ items.length }}</span></h2>
        <p class="mnemonic-note">标为「模糊」和「不会」的条目，按错误次数排序。</p>
      </div>
      <div class="mnemonic-wrongbook-actions">
        <button type="button" class="mnemonic-chip is-primary" @click="emit('retest')">只测这些</button>
        <button type="button" class="mnemonic-chip" @click="emit('close')">返回</button>
      </div>
    </header>

    <p v-if="items.length === 0" class="mnemonic-note">暂时没有错题。评过「模糊」或「不会」后会出现在这里。</p>

    <template v-else>
      <div class="mnemonic-wrong-columns" aria-hidden="true">
        <span>题号</span>
        <span>考点</span>
        <span>归类</span>
        <span>状态</span>
        <span>错次</span>
        <span>下次复习</span>
      </div>
      <ol class="mnemonic-wrong-list">
        <li v-for="item in items" :key="item.id">
          <span class="mnemonic-wrong-seq">#{{ item.seq }}</span>
          <span class="mnemonic-wrong-keyword">{{ item.keyword }}</span>
          <span class="mnemonic-wrong-category">{{ item.category }}</span>
          <span class="mnemonic-wrong-status" :data-status="item.status">{{ item.status ? MNEMONIC_STATUS_LABELS[item.status] : '' }}</span>
          <span class="mnemonic-wrong-count">错 {{ item.wrongCount }} 次</span>
          <span class="mnemonic-wrong-next">下次 {{ formatTime(item.nextReviewAt) }}</span>
        </li>
      </ol>
    </template>
  </section>
</template>
