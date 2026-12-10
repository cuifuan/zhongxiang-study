<script setup lang="ts">
import { ref, watch } from 'vue'
import { readQuizFigure } from '@/modules/quiz/api/figures'
import type { QuizFigure, QuizFigureState } from '@/modules/quiz/types/figures'

const props = defineProps<{ figures: QuizFigure[] }>()
const images = ref<QuizFigureState[]>([])
let activeController: AbortController | undefined

async function load(image: QuizFigureState, controller: AbortController) {
  image.loading = true
  image.error = ''
  try {
    const blob = await readQuizFigure(image, controller.signal)
    if (controller.signal.aborted) return
    if (image.url) URL.revokeObjectURL(image.url)
    image.url = URL.createObjectURL(blob)
  } catch (error) {
    if (!controller.signal.aborted) image.error = error instanceof Error ? error.message : '题图加载失败'
  } finally {
    if (!controller.signal.aborted) image.loading = false
  }
}

function retry(image: QuizFigureState) {
  if (activeController && !activeController.signal.aborted) void load(image, activeController)
}

watch(() => props.figures, (figures, _, onCleanup) => {
  const controller = new AbortController()
  activeController = controller
  images.value = [...figures].sort((a, b) => a.sortOrder - b.sortOrder).map(f => ({ ...f, url: '', loading: true, error: '' }))
  const current = images.value
  onCleanup(() => {
    controller.abort()
    current.forEach(image => { if (image.url) URL.revokeObjectURL(image.url) })
  })
  current.forEach(image => { void load(image, controller) })
}, { immediate: true })
</script>

<template>
  <div class="quiz-figures">
    <figure v-for="image in images" :key="image.fileId" class="quiz-figure">
      <p v-if="image.loading" class="figure-status" role="status">题图加载中…</p>
      <p v-else-if="image.error" class="figure-error" role="alert">{{ image.error }}。本题需要题图，请先跳过或<button type="button" @click="retry(image)">重试</button>。</p>
      <a v-else :href="image.url" target="_blank" rel="noopener" aria-label="查看题图原图">
        <img :src="image.url" :alt="image.caption || '题目配图'" @error="image.error = '题图解码失败'">
      </a>
      <figcaption>{{ image.caption }}<span v-if="image.url && !image.error"> · 点击图片查看原图</span></figcaption>
    </figure>
  </div>
</template>

<style scoped>
.quiz-figures{margin:18px 0 24px}.quiz-figure{margin:0 0 16px;padding:14px;border:1px solid #e5e8ee;border-radius:8px;background:#fff}.quiz-figure a{display:block}.quiz-figure img{display:block;max-width:100%;height:auto;margin:0 auto}.quiz-figure figcaption{margin-top:10px;font-size:12px;line-height:1.7;color:#6b7280;overflow-wrap:anywhere}.figure-status{color:#6b7280;font-size:14px}.figure-error{color:#a52d27;font-size:14px}.figure-error button{display:inline;background:transparent;border:0;padding:0;color:inherit;text-decoration:underline;font:inherit;cursor:pointer}@media(max-width:600px){.quiz-figure{padding:8px}}
</style>
