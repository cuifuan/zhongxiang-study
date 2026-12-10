import type { QuizQuestion, QuizSession, QuizWrong } from '@/api/quiz'
import { QUICK_PRACTICE_MODE, STUDY_GROUPS, STUDY_PASS_PERCENT, STUDY_PLAN_TARGETS } from '@/modules/quiz/constants/gaoxiang'

export function roundPercent(session: QuizSession) {
  const total = session.mode === QUICK_PRACTICE_MODE
    ? session.items.filter(item => item.selectedOption).length
    : session.items.length
  return total ? Math.round(session.items.filter(item => item.isCorrect).length / total * 100) : 0
}

export function roundStatus(session?: QuizSession) {
  if (!session) {
    return '未测试'
  }
  const correct = session.items.filter(item => item.isCorrect).length
  return correct * 100 >= session.items.length * STUDY_PASS_PERCENT && session.items.length
    ? '合格'
    : '未合格'
}

export function studyGroups(questions: QuizQuestion[], sessions: QuizSession[], wrong: QuizWrong[]) {
  const chapters = new Map<string, QuizQuestion[]>()
  const questionByCode = new Map(questions.map(question => [question.code, question]))
  const wrongCounts = new Map<string, number>()
  for (const question of questions) {
    const chapter = chapters.get(question.category) ?? []
    chapter.push(question)
    chapters.set(question.category, chapter)
  }
  for (const item of wrong) {
    const category = questionByCode.get(item.code)?.category
    if (category) {
      wrongCounts.set(category, (wrongCounts.get(category) ?? 0) + 1)
    }
  }
  const groups = STUDY_GROUPS.map(group => ({ name: group.name, chapters: [...group.chapters] as string[] }))
  const known = new Set(groups.flatMap(group => group.chapters))
  for (const category of chapters.keys()) {
    if (!known.has(category)) {
      groups[groups.length - 1].chapters.push(category)
    }
  }
  return groups.map(group => {
    const test = sessions.find(round =>
      round.mode === 'module_test' && round.category === group.name && round.status === 'finished')
    return {
      name: group.name,
      test,
      chapters: group.chapters.filter(name => chapters.has(name)).map(name => {
        const questions = chapters.get(name) ?? []
        const sections = new Map<string, number>()
        for (const question of questions) {
          const section = question.subcategory?.trim()
          if (section && section !== 'other') {
            sections.set(section, (sections.get(section) ?? 0) + 1)
          }
        }
        const tests = sessions.filter(round =>
          round.mode === 'chapter_test' && round.category === name && round.status === 'finished')
        return { name, count: questions.length, sections, tests, wrong: wrongCounts.get(name) ?? 0 }
      }),
    }
  })
}

const shanghaiDate = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
})
const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/
const STUDY_DAY_SPAN = 7

export interface StudyDayCount {
  date: string
  answered: number
  wrong: number
}

function dayOf(date: string, offset: number) {
  const [year, month, day] = date.split('-').map(Number)
  return new Date(Date.UTC(year, month - 1, day + offset)).toISOString().slice(0, 10)
}

function answeredDate(session: QuizSession, answeredAt: string | null | undefined) {
  if (answeredAt) {
    const time = new Date(answeredAt)
    if (!Number.isNaN(time.getTime())) {
      return shanghaiDate.format(time)
    }
  }
  return session.practiceDate
}

/** 按自然日统计最近 7 天（含今天）的作答量与答错量，没有作答的日子补 0。 */
export function studyDayCounts(sessions: QuizSession[], today: string) {
  const counts = new Map<string, { answered: number; wrong: number }>()
  for (const session of sessions) {
    for (const item of session.items) {
      if (!item.selectedOption) {
        continue
      }
      const date = answeredDate(session, item.answeredAt)
      const day = counts.get(date) ?? { answered: 0, wrong: 0 }
      day.answered += 1
      day.wrong += Number(item.isCorrect === false)
      counts.set(date, day)
    }
  }
  const end = DATE_PATTERN.test(today) ? today : shanghaiDate.format(new Date())
  const days: StudyDayCount[] = []
  for (let offset = 1 - STUDY_DAY_SPAN; offset <= 0; offset += 1) {
    const date = dayOf(end, offset)
    days.push({ date, answered: counts.get(date)?.answered ?? 0, wrong: counts.get(date)?.wrong ?? 0 })
  }
  const sum = (field: 'answered' | 'wrong') => days.reduce((total, day) => total + day[field], 0)
  const latest = days[days.length - 1]
  return { days, answered: sum('answered'), wrong: sum('wrong'), todayAnswered: latest.answered, todayWrong: latest.wrong }
}

export interface TaskDayRow {
  /** 自然日，形如 2026-12-10。 */
  date: string
  /** 非错题类作答数（新题／薄弱章）。 */
  fresh: number
  /** 错题复测作答数。 */
  review: number
  /** 当天完成的案例小题数。 */
  cases: number
  /** 当天选择题总作答数。 */
  answered: number
  /** 三条计划里达标的条数，0-3。 */
  done: number
  /** 三条全部达标。 */
  passed: boolean
}

export interface TaskHistorySummary {
  /** 有记录的日期，按日期倒序。 */
  days: TaskDayRow[]
  /** 三条全达标的天数。 */
  passedDays: number
  /** 当前连续达标天数（今天尚未达标不打断）。 */
  streak: number
  /** 累计达标的任务项次数。 */
  totalDone: number
  /** 累计选择题作答数。 */
  totalAnswered: number
  /** 累计案例小题数。 */
  totalCases: number
}

/**
 * 把练习会话与案例历史按自然日聚合成「每天三条计划」的完成记录。
 * 口径与学习计划页的今日任务保持一致，达标线统一取 STUDY_PLAN_TARGETS。
 */
export function taskHistory(
  sessions: QuizSession[],
  caseDays: { date: string; sectionCount: number }[],
  today: string,
): TaskHistorySummary {
  const counts = new Map<string, { fresh: number; review: number; cases: number }>()
  const touch = (date: string) => {
    const row = counts.get(date) ?? { fresh: 0, review: 0, cases: 0 }
    counts.set(date, row)
    return row
  }
  for (const session of sessions) {
    const isReview = session.mode === 'wrong' || session.mode === 'chapter_wrong'
    for (const item of session.items) {
      if (!item.selectedOption) {
        continue
      }
      const row = touch(answeredDate(session, item.answeredAt))
      if (isReview) {
        row.review += 1
      } else {
        row.fresh += 1
      }
    }
  }
  for (const entry of caseDays) {
    if (entry?.date) {
      touch(entry.date).cases += entry.sectionCount ?? 0
    }
  }
  const days: TaskDayRow[] = [...counts.entries()]
    .map(([date, row]) => {
      const done = Number(row.fresh >= STUDY_PLAN_TARGETS.fresh)
        + Number(row.review >= STUDY_PLAN_TARGETS.review)
        + Number(row.cases >= STUDY_PLAN_TARGETS.case)
      return {
        date,
        fresh: row.fresh,
        review: row.review,
        cases: row.cases,
        answered: row.fresh + row.review,
        done,
        passed: done >= 3,
      }
    })
    .sort((left, right) => right.date.localeCompare(left.date))

  // 连续达标：今天还没达标不算断（当天可能还在进行），往前数到第一次断档为止。
  let streak = 0
  for (const [index, day] of days.entries()) {
    if (day.passed) {
      streak += 1
      continue
    }
    if (index === 0 && day.date === today) {
      continue
    }
    break
  }

  return {
    days,
    passedDays: days.filter(day => day.passed).length,
    streak,
    totalDone: days.reduce((total, day) => total + day.done, 0),
    totalAnswered: days.reduce((total, day) => total + day.answered, 0),
    totalCases: days.reduce((total, day) => total + day.cases, 0),
  }
}
