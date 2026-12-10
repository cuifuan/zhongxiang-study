import DOMPurify from 'dompurify'
import { marked } from 'marked'

// Older explanations are plain text, including any literal HTML characters.
const FORMATTED_PREFIX = '<!--quiz-explanation:v1-->'
const FORMATTED_TAGS = ['b', 'strong', 'font', 'div', 'p', 'br']

// 解析允许 Markdown（含 GFM 表格），渲染后只保留这些标签。
const MARKDOWN_TAGS = [
  'b', 'strong', 'em', 'i', 'del', 'code', 'pre',
  'ul', 'ol', 'li', 'p', 'br', 'blockquote', 'h3', 'h4', 'hr',
  'table', 'thead', 'tbody', 'tr', 'th', 'td',
]

// 出现下列任一标记才按 Markdown 渲染；没有标记的旧解析仍按纯文本转义，保持原样。
const MARKDOWN_HINT =
  /(\*\*[^*\n]+\*\*)|(`[^`\n]+`)|(^|\n)\s*[-*+]\s+\S|(^|\n)\s*\d+\.\s+\S|(^|\n)#{1,4}\s+\S|(^|\n)>\s+\S|(^|\n)```|(^|\n)---+\s*(\n|$)|(^|\n)[ \t]*\|?[ \t:]*-{3,}[ \t:|-]*\|?[ \t]*(\n|$)/m

function sanitizeHtml(html: string, allowedTags: string[], allowedAttrs: string[] = []): string {
  return DOMPurify.sanitize(html, {
    ALLOWED_TAGS: allowedTags,
    ALLOWED_ATTR: allowedAttrs,
    ALLOW_ARIA_ATTR: false,
    ALLOW_DATA_ATTR: false,
  })
}

// 容器带 white-space: pre-line，需要去掉块标签之间的换行，避免多出空行；pre 里的换行要保留。
function compactHtml(html: string): string {
  const codeBlocks: string[] = []
  const protectedHtml = html.replace(/<pre[\s\S]*?<\/pre>/g, block => {
    codeBlocks.push(block)
    return `\u0000pre${codeBlocks.length - 1}\u0000`
  })
  return protectedHtml
    .replace(/>\n\s*</g, '><')
    .replace(/\n\s*</g, '<')
    .replace(/>\s*\n/g, '>')
    .replace(/\u0000pre(\d+)\u0000/g, (_match, index: string) => codeBlocks[Number(index)])
}

function renderMarkdown(source: string): string {
  // 标题统一压到 h3/h4，保持反馈卡原来的视觉层级。
  const normalized = source
    .replace(/^ {0,3}#{1,3}\s+/gm, '### ')
    .replace(/^ {0,3}#{4,}\s+/gm, '#### ')
  const html = marked.parse(normalized, { gfm: true, breaks: true, async: false })
  const compacted = compactHtml(html)
  // 单行解析不包 <p>，避免给旧解析多出段落间距。
  const single = compacted.match(/^<p>(?:(?!<\/?p>)[\s\S])*<\/p>$/)
  return single ? compacted.slice(3, -4) : compacted
}

export function renderQuestionExplanation(explanation: string): string {
  if (explanation.startsWith(FORMATTED_PREFIX)) {
    return sanitizeHtml(explanation.slice(FORMATTED_PREFIX.length), FORMATTED_TAGS, ['color'])
  }
  if (MARKDOWN_HINT.test(explanation)) {
    return sanitizeHtml(renderMarkdown(explanation), MARKDOWN_TAGS, ['align'])
  }
  const text = document.createElement('div')
  text.textContent = explanation
  return text.innerHTML
}

export function readQuestionExplanation(editor: HTMLElement): string {
  const text = editor.innerText.trim()
  if (!text || !editor.querySelector('b, strong, font[color]')) {
    return text
  }
  return FORMATTED_PREFIX + sanitizeHtml(editor.innerHTML, FORMATTED_TAGS, ['color'])
}

export function plainQuestionExplanation(explanation: string): string {
  if (!explanation.startsWith(FORMATTED_PREFIX)) {
    return explanation
  }
  const text = document.createElement('div')
  text.innerHTML = renderQuestionExplanation(explanation)
    .replace(/<\/(td|th)>/g, ' | ')
    .replace(/<br\s*\/?>|<\/(?:div|p|li|tr|h3|h4|blockquote)>|<hr\s*\/?>/g, '\n')
  return (text.textContent ?? '')
    .replace(/[ \t]*\|[ \t]*(?=\n|$)/g, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
}
