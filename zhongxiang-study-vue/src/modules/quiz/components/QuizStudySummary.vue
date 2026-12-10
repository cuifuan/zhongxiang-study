<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use, type EChartsType } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, AriaComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import { fetchStudyStats } from '@/modules/quiz/api/banks'
import type { QuizStudyStats } from '@/modules/quiz/types/banks'

use([BarChart, GridComponent, TooltipComponent, AriaComponent, SVGRenderer])
const stats = ref<QuizStudyStats | null>(null)
const loading = ref(false)
const error = ref('')
const chartElement = ref<HTMLDivElement>()
const weekAnswered = computed(() => stats.value?.days.reduce((sum, day) => sum + day.answered, 0) ?? 0)
let chart: EChartsType | undefined
let resizeObserver: ResizeObserver | undefined
let themeObserver: MutationObserver | undefined

function draw() {
  if (!chartElement.value || !stats.value) {
    return
  }
  chart ??= init(chartElement.value, undefined, { renderer: 'svg' })
  const styles = getComputedStyle(chartElement.value)
  const muted = styles.getPropertyValue('--quiz-mobile-muted').trim() || '#888888'
  const line = styles.getPropertyValue('--quiz-mobile-line').trim() || '#ededed'
  chart.setOption({
    animation: false,
    aria: { enabled: true, label: { description: stats.value.days.map(day => `${day.date}，已刷 ${day.answered} 题，答错 ${day.wrong} 题`).join('；') } },
    grid: { top: 22, right: 8, bottom: 26, left: 30 },
    tooltip: { trigger: 'axis', confine: true, valueFormatter: (value: number) => `${value} 题` },
    xAxis: { type: 'category', data: stats.value.days.map(day => day.date.slice(5).replace('-', '/')),
      axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: muted, fontSize: 11, interval: 0 } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { color: muted, fontSize: 11 },
      splitLine: { lineStyle: { color: line, type: 'dashed' } } },
    series: [
      { name: '答对', type: 'bar', stack: 'answers', barMaxWidth: 20,
        itemStyle: { color: '#07c160' }, data: stats.value.days.map(day => day.answered - day.wrong) },
      { name: '答错', type: 'bar', stack: 'answers', barMaxWidth: 20,
        itemStyle: { color: '#fa9d3b', borderRadius: [3, 3, 0, 0] }, data: stats.value.days.map(day => day.wrong) },
    ],
  })
}
async function load() {
  if (loading.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    stats.value = await fetchStudyStats()
  } catch (cause) {
    stats.value = null
    error.value = cause instanceof Error ? cause.message : '学习统计读取失败'
  } finally {
    loading.value = false
  }
}
watch([chartElement, stats], draw, { flush: 'post' })
onMounted(() => {
  void load()
  resizeObserver = new ResizeObserver(() => chart?.resize())
  if (chartElement.value) {
    resizeObserver.observe(chartElement.value)
  }
  themeObserver = new MutationObserver(draw)
  themeObserver.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  themeObserver?.disconnect()
  chart?.dispose()
})
</script>

<template>
  <section class="quiz-study-summary" aria-label="我的学习统计" :aria-busy="loading">
    <div class="quiz-study-totals">
      <div><strong>{{ stats?.totalQuestions ?? '—' }}</strong><span>题目总数</span></div>
      <div><strong class="quiz-study-wrong">{{ stats?.wrongQuestions ?? '—' }}</strong><span>曾答错题数</span></div>
      <div><strong class="quiz-study-today">{{ stats?.todayAnswered ?? '—' }}</strong><span>今日已刷</span></div>
    </div>
    <div class="quiz-study-chart-heading"><h2>每日刷题</h2><span>近 7 天 · {{ weekAnswered }} 题</span></div>
    <div class="quiz-study-legend"><span>答对</span><span>答错</span></div>
    <div ref="chartElement" class="quiz-study-chart" role="img" :aria-label="stats ? `最近七天共刷 ${weekAnswered} 题` : '每日刷题统计'"></div>
    <p v-if="loading" class="quiz-study-note" role="status">正在读取统计…</p>
    <p v-else-if="error" class="quiz-study-note quiz-study-error" role="alert">{{ error }} <button @click="load">重试</button></p>
    <p v-else class="quiz-study-note">{{ weekAnswered ? '按实际作答次数统计，重复练习分别计数。' : '这周还没有作答记录，从下面的题库开始吧。' }}</p>
    <details v-if="stats" class="quiz-study-data"><summary>查看每日题数与统计说明</summary>
      <p>题量汇总本人可用题库；曾答错题数按题目去重，单词双向合并。日期按北京时间统计。</p>
      <table><thead><tr><th>日期</th><th>已刷</th><th>答错</th></tr></thead><tbody><tr v-for="day in stats.days" :key="day.date"><td>{{ day.date }}</td><td>{{ day.answered }}</td><td>{{ day.wrong }}</td></tr></tbody></table>
    </details>
  </section>
</template>
