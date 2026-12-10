const CIRCLED_MARKERS = Array.from('①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳')
const CIRCLED_MARKER_PATTERN = /[①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳]/gu
const MIN_LIST_ITEMS = 2

// 只处理从①开始、连续编号且每项有正文的清单，保留组合答案等其他圈号用法。
export function renderCircledItems(text: string, escape: (value: string) => string): string | null {
  const markers = [...text.matchAll(CIRCLED_MARKER_PATTERN)]
  if (markers.length < MIN_LIST_ITEMS || markers.some((marker, index) => marker[0] !== CIRCLED_MARKERS[index])) {
    return null
  }
  const items = markers.map((marker, index) => ({
    marker: marker[0],
    text: text.slice(marker.index! + marker[0].length, markers[index + 1]?.index ?? text.length).trim(),
  }))
  if (items.some(item => !item.text)) return null

  const intro = text.slice(0, markers[0].index).trim()
  const heading = intro ? `<p class="stem-copy">${escape(intro)}</p>` : ''
  const list = items.map(item => `<li><span class="stem-item-marker">${escape(item.marker)}</span><span class="stem-item-text">${escape(item.text)}</span></li>`).join('')
  return `${heading}<ol class="stem-items">${list}</ol>`
}
