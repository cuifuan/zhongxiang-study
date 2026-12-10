<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Check, CircleCheck, CircleClose, EditPen, Edit, Hide, View, ArrowRight } from '@element-plus/icons-vue'
import { judgeByHits, guessHits, reverseHits } from '@/modules/quiz/utils/mnemonicHits'
import type {
  MnemonicAnswerDraft,
  MnemonicItem,
  MnemonicMode,
  MnemonicPhase,
  MnemonicStatus,
} from '@/modules/quiz/types/mnemonic'

const props = defineProps<{
  item: MnemonicItem
  mode: MnemonicMode
  /** false 表示只看不写（5-3-1 的浏览阶段）。 */
  recall: boolean
  /** 正在保存标准答案。 */
  saving: boolean
  /** 保存标准答案；返回 true 表示已写入，卡片退出编辑态。 */
  submitAnswer: (draft: MnemonicAnswerDraft) => Promise<boolean>
}>()

const emit = defineEmits<{
  judge: [status: MnemonicStatus, hits: { hit: number; total: number }]
  skip: []
}>()

/** 三拍由父级一起管，键盘推进才和按钮走同一条路。 */
const phase = defineModel<MnemonicPhase>('phase', { default: 'cue' })

const isReverse = computed(() => props.mode === 'reverse')
const canEdit = computed(() => !isReverse.value)

/** 作答按条目存档，翻回去看还能见到刚才写的。 */
const answerBook = new Map<number, string>()
const answer = ref(answerBook.get(props.item.id) ?? '')

/** 逐点命中的初判，核对时可点着改。 */
const hits = ref<boolean[]>([])
const activeIndex = ref<number | null>(null)
/** 默写时默认收起口诀：先自己想，想不起再点开。 */
const cueHidden = ref(true)

const draftMnemonic = ref('')
const draftTerms = ref('')
const editError = ref('')
const editing = ref(false)

const weightLabel = computed(() => `近 5 年考 ${props.item.examWeight} 次`)

/** 口诀拆成单字：只有字数与要点条数相同时才做「一字一点」的映射，否则不硬凑。 */
const chantChars = computed<string[] | null>(() => {
  const chant = props.item.mnemonic?.trim()
  if (!chant) {
    return null
  }
  const chars = Array.from(chant)
  if (chars.length !== props.item.terms.length) {
    return null
  }
  if (chars.some(char => /[\s，。、；：（）()·…—]/.test(char))) {
    return null
  }
  return chars
})

const chantText = computed(() => props.item.mnemonic?.trim() ?? '')

/** 要核对的点：反向测试只核考点这一条。 */
const checkTargets = computed(() =>
  isReverse.value ? [props.item.keyword] : props.item.terms,
)

const hitCount = computed(() => hits.value.filter(Boolean).length)
const verdict = computed<MnemonicStatus>(() => judgeByHits(hitCount.value, checkTargets.value.length))
const verdictLabel = computed(() => ({ known: '会', fuzzy: '模糊', unknown: '不会' })[verdict.value])
const ratioLabel = computed(() => `${hitCount.value}/${checkTargets.value.length}`)

const hasAnswer = computed(() => answer.value.trim().length > 0)

watch(() => props.item.id, () => {
  answer.value = answerBook.get(props.item.id) ?? ''
  hits.value = []
  activeIndex.value = null
  cueHidden.value = true
  editing.value = false
  editError.value = ''
  phase.value = 'cue'
})

watch(phase, next => {
  if (next !== 'check') {
    return
  }
  answerBook.set(props.item.id, answer.value)
  hits.value = isReverse.value ? reverseHits(answer.value, props.item) : guessHits(answer.value, props.item.terms)
}, { immediate: true })

function toggleHit(index: number) {
  const next = [...hits.value]
  next[index] = !next[index]
  hits.value = next
}

function toRecall() {
  phase.value = 'recall'
}

function toCheck() {
  phase.value = 'check'
}

function submit() {
  emit('judge', verdict.value, { hit: hitCount.value, total: checkTargets.value.length })
}

function startEdit() {
  if (!canEdit.value) {
    return
  }
  draftMnemonic.value = props.item.mnemonic ?? ''
  draftTerms.value = props.item.terms.join('\n')
  editError.value = ''
  editing.value = true
}

async function saveEdit() {
  const terms = draftTerms.value
    .split('\n')
    .map(line => line.trim())
    .filter(line => line.length > 0)
  if (terms.length === 0) {
    editError.value = '至少要留一条要点'
    return
  }
  editError.value = ''
  const saved = await props.submitAnswer({ mnemonic: draftMnemonic.value.trim(), terms })
  if (saved) {
    editing.value = false
  }
}

/** 父级的键盘（核对阶段回车）从这里提交，跟按钮走同一条路。 */
defineExpose({ submit })
</script>

<template>
  <article class="mn-card" :class="[`is-${phase}`, { 'is-reverse': isReverse }]">
    <header class="mn-card-head">
      <span class="mn-seq">第 {{ item.seq }} 条</span>
      <span class="mn-cat">{{ item.category }}</span>
      <span class="mn-weight">{{ weightLabel }}</span>
      <span v-if="item.status" class="mn-state" :data-state="item.status">
        {{ { known: '会', fuzzy: '模糊', unknown: '不会' }[item.status] }}
      </span>
    </header>

    <div class="mn-card-body">
    <!-- 第一拍：先看口诀，把字和要点对上 -->
    <section v-if="phase === 'cue'" class="mn-cue">
      <template v-if="isReverse">
        <p class="mn-kicker">这 {{ item.terms.length }} 条要点属于哪个考点？</p>
        <ul class="mn-terms">
          <li v-for="(term, index) in item.terms" :key="term"><span class="mn-term-num">{{ index + 1 }}</span>{{ term }}</li>
        </ul>
      </template>
      <template v-else>
        <p class="mn-kicker">这条的答案要点是什么？</p>
        <h2 class="mn-key">{{ item.keyword }}</h2>
        <p v-if="chantText" class="mn-chant" :class="{ 'is-mapped': chantChars }">
          <span v-for="(char, index) in (chantChars ?? Array.from(chantText))" :key="index + char" class="mn-chant-char" :class="{ 'is-on': activeIndex === index }">{{ char }}</span>
        </p>
        <p v-if="chantChars" class="mn-chant-hint">口诀一个字对应一条要点，先出声念一遍再往下。</p>
        <ol class="mn-points">
          <li
            v-for="(term, index) in item.terms"
            :key="term"
            :class="{ 'is-on': activeIndex === index }"
            @mouseenter="activeIndex = index"
            @mouseleave="activeIndex = null"
          >
            <span v-if="chantChars" class="mn-point-char">{{ chantChars[index] }}</span>
            <span class="mn-point-num">{{ index + 1 }}</span>
            <span class="mn-point-text">{{ term }}</span>
          </li>
        </ol>
      </template>
    </section>

    <!-- 第二拍：合上口诀，凭记忆写出来 -->
    <section v-else-if="phase === 'recall'" class="mn-recall">
      <template v-if="isReverse">
        <p class="mn-kicker">凭记忆写出考点名称</p>
        <ul class="mn-terms is-compact">
          <li v-for="term in item.terms" :key="term">{{ term }}</li>
        </ul>
      </template>
      <template v-else>
        <p class="mn-kicker">默写这条的要点，一条一行</p>
        <h2 class="mn-key">{{ item.keyword }}</h2>
        <div v-if="chantText" class="mn-chant-lock">
          <button type="button" class="mn-eye" @click="cueHidden = !cueHidden">
            <Hide v-if="!cueHidden" aria-hidden="true" />
            <View v-else aria-hidden="true" />
            {{ cueHidden ? '看口诀' : '收起口诀' }}
          </button>
          <p v-if="!cueHidden" class="mn-chant is-small">
            <span v-for="char in Array.from(chantText)" :key="char" class="mn-chant-char">{{ char }}</span>
          </p>
        </div>
      </template>
      <textarea
        v-model="answer"
        class="mn-write"
        rows="6"
        :placeholder="isReverse ? '考点名称' : '一条要点一行，想到几条写几条'"
        aria-label="默写区"
      ></textarea>
      <p class="mn-hint-line">写不全没关系，漏掉的点正是下次要补的。</p>
    </section>

    <!-- 第三拍：逐点核对，判定有据可查 -->
    <section v-else class="mn-check">
      <div class="mn-verdict" :data-state="verdict">
        <span class="mn-verdict-score">写出 {{ ratioLabel }}</span>
        <span class="mn-verdict-tag">
          <Check v-if="verdict === 'known'" aria-hidden="true" />{{ verdictLabel }}
        </span>
        <span class="mn-verdict-hint">逐点核对，点一下可改</span>
      </div>

      <div class="mn-compare">
        <div class="mn-compare-col">
          <p class="mn-col-title">我写的</p>
          <p v-if="hasAnswer" class="mn-mine">{{ answer }}</p>
          <p v-else class="mn-mine is-empty">没写</p>
        </div>
        <div class="mn-compare-col">
          <p class="mn-col-title">
            标准{{ isReverse ? '考点' : '要点' }}
            <button v-if="canEdit && !editing" type="button" class="mn-edit-link" @click="startEdit">
              <EditPen aria-hidden="true" />改
            </button>
          </p>
          <template v-if="editing">
            <textarea v-model="draftMnemonic" class="mn-write is-small" rows="2" placeholder="口诀，可留空" aria-label="口诀"></textarea>
            <textarea v-model="draftTerms" class="mn-write is-small" rows="6" placeholder="一条要点一行" aria-label="要点"></textarea>
            <p v-if="editError" class="mn-edit-error">{{ editError }}</p>
            <div class="mn-edit-foot">
              <button type="button" class="mn-mini" :disabled="saving" @click="editing = false">取消</button>
              <button type="button" class="mn-mini is-primary" :disabled="saving" @click="saveEdit">
                {{ saving ? '保存中…' : '保存' }}
              </button>
            </div>
          </template>
          <ol v-else class="mn-hits">
            <li
              v-for="(target, index) in checkTargets"
              :key="target"
              :class="{ 'is-hit': hits[index] }"
              role="button"
              tabindex="0"
              :aria-pressed="hits[index]"
              @click="toggleHit(index)"
              @keydown.enter.prevent="toggleHit(index)"
              @keydown.space.prevent="toggleHit(index)"
            >
              <CircleCheck v-if="hits[index]" class="mn-hit-icon" aria-hidden="true" />
              <CircleClose v-else class="mn-hit-icon" aria-hidden="true" />
              <span class="mn-point-num">{{ index + 1 }}</span>
              <span class="mn-point-text">{{ target }}</span>
            </li>
          </ol>
        </div>
      </div>

      <p v-if="item.pitfalls" class="mn-pitfall">易错：{{ item.pitfalls }}</p>
      <p v-if="chantText && !isReverse" class="mn-chant-foot">口诀：{{ chantText }}</p>
    </section>
    </div>

    <footer class="mn-card-foot">
      <template v-if="!recall">
        <button type="button" class="mn-btn is-primary" @click="emit('skip')">
          下一条 <ArrowRight aria-hidden="true" />
        </button>
      </template>
      <template v-else-if="phase === 'cue'">
        <button type="button" class="mn-btn is-primary" @click="toRecall">
          记住了，开始默写 <ArrowRight aria-hidden="true" />
        </button>
      </template>
      <template v-else-if="phase === 'recall'">
        <button type="button" class="mn-btn is-primary" @click="toCheck">
          <View aria-hidden="true" />对答案
        </button>
      </template>
      <template v-else>
        <button type="button" class="mn-btn is-primary" :disabled="saving" @click="submit">
          记下「{{ verdictLabel }}」，下一条 <ArrowRight aria-hidden="true" />
        </button>
        <button type="button" class="mn-btn is-quiet" @click="phase = 'recall'">
          <Edit aria-hidden="true" />再改改
        </button>
      </template>
    </footer>
  </article>
</template>
