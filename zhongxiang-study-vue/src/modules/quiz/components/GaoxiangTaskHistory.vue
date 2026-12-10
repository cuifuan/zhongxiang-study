<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Check, Clock } from '@element-plus/icons-vue'
import { getCaseHistory, type QuizWorkspace } from '@/api/quiz'
import { STUDY_PLAN_TARGETS } from '@/modules/quiz/constants/gaoxiang'
import { taskHistory, type TaskDayRow } from '@/modules/quiz/utils/gaoxiangReport'

const props = defineProps<{ workspace: QuizWorkspace }>()

const caseDays = ref<{ date: string; sectionCount: number }[]>([])
onMounted(() => { void loadCaseDays() })

async function loadCaseDays() {
  try {
    caseDays.value = (await getCaseHistory()).map(day => ({ date: day.date, sectionCount: day.sectionCount ?? 0 }))
  } catch {
    caseDays.value = []
  }
}

const summary = computed(() => taskHistory(props.workspace.sessions, caseDays.value, props.workspace.today))

const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
function weekday(date: string) {
  const [year, month, day] = date.split('-').map(Number)
  if (!year || !month || !day) return ''
  return WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()]
}
function monthDay(date: string) {
  const [, month, day] = date.split('-')
  return month && day ? `${Number(month)} 月 ${Number(day)} 日` : date
}
function clamp(value: number, target: number) {
  return Math.min(value, target)
}
/** 每条计划一行徽章：达标 = 绿 + 对号，未达标 = 灰。 */
function planChips(day: TaskDayRow) {
  return [
    { key: 'fresh', label: '新题／薄弱章', value: day.fresh, target: STUDY_PLAN_TARGETS.fresh },
    { key: 'review', label: '错题复测', value: day.review, target: STUDY_PLAN_TARGETS.review },
    { key: 'case', label: '案例小题', value: day.cases, target: STUDY_PLAN_TARGETS.case },
  ].map(item => ({ ...item, done: item.value >= item.target }))
}
</script>

<template>
  <div class="task-history">
    <section class="hub-card task-summary">
      <div class="task-summary-copy">
        <p class="hub-eyebrow">任务记录</p>
        <h2>计划完成情况</h2>
        <p class="task-summary-sub">
          每日三条计划：新题／薄弱章 {{ STUDY_PLAN_TARGETS.fresh }} 题、错题复测 {{ STUDY_PLAN_TARGETS.review }} 题、案例小题 {{ STUDY_PLAN_TARGETS.case }} 道；三条都完成即记为「达标日」。
        </p>
      </div>
      <div class="task-kpis">
        <div class="task-kpi" :class="{ 'is-good': summary.passedDays > 0 }">
          <strong>{{ summary.passedDays }}</strong>
          <small>达标天数</small>
        </div>
        <div class="task-kpi">
          <strong>{{ summary.streak }}</strong>
          <small>连续达标</small>
        </div>
        <div class="task-kpi">
          <strong>{{ summary.totalDone }}</strong>
          <small>累计完成条数</small>
        </div>
        <div class="task-kpi">
          <strong>{{ summary.totalAnswered }}</strong>
          <small>累计选择题</small>
        </div>
      </div>
    </section>

    <section class="hub-card task-days-card">
      <header class="task-days-head">
        <h2>每日记录</h2>
        <p v-if="summary.days.length">共 {{ summary.days.length }} 天有记录<span v-if="summary.totalCases"> · 案例累计 {{ summary.totalCases }} 道</span></p>
      </header>

      <p v-if="!summary.days.length" class="task-days-empty">
        <Clock aria-hidden="true" />
        还没有任务记录，做完今天的计划，这里就会出现第一行。
      </p>

      <ul v-else class="task-days">
        <li
          v-for="day in summary.days"
          :key="day.date"
          :class="{ 'is-passed': day.passed, 'is-today': day.date === workspace.today }"
        >
          <div class="task-day-head">
            <span class="task-day-date">{{ monthDay(day.date) }}</span>
            <span class="task-day-week">{{ weekday(day.date) }}</span>
            <span class="task-day-score" :class="day.passed ? 'is-full' : day.done ? 'is-part' : 'is-none'">
              <Check v-if="day.passed" aria-hidden="true" />{{ day.done }}/3
            </span>
            <span v-if="day.date === workspace.today" class="task-day-tag">今天</span>
          </div>
          <div class="task-day-plans">
            <span
              v-for="chip in planChips(day)"
              :key="chip.key"
              class="task-chip"
              :class="{ 'is-done': chip.done }"
            >
              <Check v-if="chip.done" aria-hidden="true" />
              {{ chip.label }} {{ clamp(chip.value, chip.target) }}/{{ chip.target }}
            </span>
            <span class="task-day-total">{{ day.answered }} 题</span>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>
