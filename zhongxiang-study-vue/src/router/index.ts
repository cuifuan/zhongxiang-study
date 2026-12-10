import { createRouter, createWebHistory } from 'vue-router'
import { nextTick } from 'vue'
import { APP_NAME } from '@/shared/constants/app'
import { QUIZ_RECORDS_PATH } from '@/modules/quiz/constants/banks'
import { LEGACY_VOCABULARY_PATH, VOCABULARY_PATH, ZHONGXIANG_VOCABULARY_PATH, ZHONGXIANG_VOCABULARY_TITLE } from '@/modules/quiz/constants/vocabulary'
import { GAOXIANG_STUDY_PATH, QUIZ_ADMIN_PAGE_PATH, QUIZ_PAGE_PATH } from '@/modules/quiz/constants/routes'

export const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior(_to, _from, savedPosition) {
    return savedPosition ?? { top: 0 }
  },
  routes: [
    {
      path: GAOXIANG_STUDY_PATH,
      component: () => import('@/views/QuizView.vue'),
      meta: { title: '学习中心', favicon: `${import.meta.env.BASE_URL}favicon-zhongxiang.svg` },
      children: [
        {
          path: ZHONGXIANG_VOCABULARY_PATH,
          component: () => import('@/modules/quiz/views/VocabularyView.vue'),
          meta: { title: ZHONGXIANG_VOCABULARY_TITLE },
        },
        {
          // 相对 GAOXIANG_STUDY_PATH；嵌在 QuizView 内，左侧学习导航保持可见。
          path: 'mnemonic',
          component: () => import('@/modules/quiz/views/MnemonicTrainView.vue'),
          meta: { title: '口诀速练' },
        },
      ],
    },
    {
      path: QUIZ_ADMIN_PAGE_PATH,
      component: () => import('@/modules/quiz/views/QuizAdminView.vue'),
      meta: { title: '题库管理' },
    },
    {
      path: LEGACY_VOCABULARY_PATH,
      redirect: ZHONGXIANG_VOCABULARY_PATH,
    },
    {
      path: QUIZ_RECORDS_PATH,
      redirect: to => ({ path: GAOXIANG_STUDY_PATH, query: to.query, hash: to.hash }),
    },
    ...[QUIZ_PAGE_PATH, VOCABULARY_PATH].map(path => ({
      path,
      redirect: GAOXIANG_STUDY_PATH,
    })),
    {
      path: '/:pathMatch(.*)*',
      redirect: GAOXIANG_STUDY_PATH,
    },
  ],
})

router.afterEach(async (to, _from, failure) => {
  if (failure) {
    return
  }
  const favicon = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
  const faviconPath = String(to.meta.favicon ?? `${import.meta.env.BASE_URL}favicon-zhongxiang.svg`)
  if (favicon && favicon.getAttribute('href') !== faviconPath) {
    favicon.href = faviconPath
  }
  await nextTick()
  document.title = `${String(to.meta.title)} · ${APP_NAME}`
})