/**
 * A+ 模块的定义：能在页面上编辑的模块类型、字段与图片尺寸（卖家后台的最小尺寸）。
 * 内容按亚马逊的 contentDocument 结构直接编辑；其他类型的模块（高级 A+、品牌故事等）只能移动、删除，内容原样保留
 *
 * block：图文块（图片、标题、正文），body：正文，headline：标题
 */
const imageText = (field, width, height) => ({ field, width, height })

export const MODULES = {
  STANDARD_HEADER_IMAGE_TEXT: { key: 'standardHeaderImageText', headline: true, blocks: [imageText('block', 970, 600)] },
  STANDARD_SINGLE_SIDE_IMAGE: { key: 'standardSingleSideImage', side: true, blocks: [imageText('block', 300, 300)] },
  STANDARD_THREE_IMAGE_TEXT: { key: 'standardThreeImageText', headline: true, blocks: ['block1', 'block2', 'block3'].map((b) => imageText(b, 300, 300)) },
  STANDARD_FOUR_IMAGE_TEXT: { key: 'standardFourImageText', headline: true, blocks: ['block1', 'block2', 'block3', 'block4'].map((b) => imageText(b, 220, 220)) },
  STANDARD_COMPARISON_TABLE: { key: 'standardComparisonTable', comparison: true, width: 150, height: 300 },
  STANDARD_TEXT: { key: 'standardText', headline: true, body: true },
  STANDARD_PRODUCT_DESCRIPTION: { key: 'standardProductDescription', body: true },
  STANDARD_COMPANY_LOGO: { key: 'standardCompanyLogo', logo: true, width: 600, height: 180 }
}
export const MAX_MODULES = 7
export const MAX_COLUMNS = 6
export const MAX_METRICS = 10
export const LOCALES = [
  'en-US', 'en-GB', 'en-CA', 'en-AU', 'en-IN', 'en-AE', 'en-SG', 'de-DE', 'fr-FR', 'fr-CA', 'fr-BE', 'it-IT', 'es-ES', 'es-MX', 'es-US',
  'nl-NL', 'nl-BE', 'sv-SE', 'pl-PL', 'tr-TR', 'pt-BR', 'ja-JP', 'ar-AE'
]

const clone = (v) => JSON.parse(JSON.stringify(v))

export const newDocument = () => ({ contentType: 'EBC', contentModuleList: [] })

/** 补齐支持的模块中缺少的字段，方便绑定表单；其他内容不变 */
function ensureModule(m) {
  const def = MODULES[m.contentModuleType]
  if (!def) return m
  const d = (m[def.key] ||= {})
  for (const b of def.blocks || []) d[b.field] ||= {}
  if (def.side) d.imagePositionType ||= 'LEFT'
  if (def.comparison) {
    d.productColumns ||= []
    d.metricRowLabels ||= []
  }
  return m
}
export function ensureDocument(doc) {
  const d = clone(doc || newDocument())
  d.contentModuleList = (d.contentModuleList || []).map(ensureModule)
  return d
}

export function newModule(type) {
  const m = ensureModule({ contentModuleType: type })
  if (MODULES[type].comparison) {
    addColumn(m.standardComparisonTable)
    addColumn(m.standardComparisonTable)
  }
  return m
}

const emptyText = (t) => !t?.value?.trim()
/** 去掉空段落（亚马逊要求每段至少一个字符） */
const trimParagraph = (p) => p?.textList && (p.textList = p.textList.filter((t) => t.value))
const emptyParagraph = (p) => !p?.textList?.some((t) => !emptyText(t))

/** 保存前去掉支持的模块中没有填写的部分（亚马逊不接受空文字、空图片） */
export function cleanDocument(doc) {
  const d = clone(doc)
  for (const m of d.contentModuleList) {
    const def = MODULES[m.contentModuleType]
    if (!def) continue
    const x = m[def.key]
    if (emptyText(x.headline)) delete x.headline
    trimParagraph(x.body)
    if (def.body && emptyParagraph(x.body)) delete x.body
    for (const b of def.blocks || []) {
      const block = x[b.field]
      if (!block) continue
      if (emptyText(block.headline)) delete block.headline
      trimParagraph(block.body)
      if (emptyParagraph(block.body)) delete block.body
      if (!block.image?.uploadDestinationId) delete block.image
      if (!Object.keys(block).length) delete x[b.field]
    }
    if (def.comparison) {
      x.metricRowLabels = x.metricRowLabels.filter((l) => l.value?.trim())
      const labels = x.metricRowLabels.map((l) => l.position)
      x.productColumns.forEach((c) => {
        if (!c.title?.trim()) delete c.title
        if (!c.asin?.trim()) delete c.asin
        if (!c.image?.uploadDestinationId) delete c.image
        c.metrics = (c.metrics || []).filter((v) => v.value?.trim() && labels.includes(v.position))
      })
    }
  }
  return d
}

// ---------------------------------------------------------------- 文字

/** 标题等单段文字：改动后去掉原有格式（格式按字符位置记录，文字变了就对不上） */
export const textOf = (t) => t?.value || ''
export const toText = (value, old) => (old && old.value === value ? old : { value, decoratorSet: [] })

/** 正文：每行一段；没有改动的段落保留原有格式 */
export const paragraphOf = (p) => (p?.textList || []).map((t) => t.value).join('\n')
export function toParagraph(text, old) {
  const olds = [...(old?.textList || [])]
  return {
    ...(old || {}),
    textList: text.split('\n').map((line) => {
      const i = olds.findIndex((o) => o.value === line)
      return i >= 0 ? olds.splice(i, 1)[0] : { value: line, decoratorSet: [] }
    })
  }
}
export const hasFormat = (p) => (p?.textList || [p]).some((t) => t?.decoratorSet?.length)

// ---------------------------------------------------------------- 图片

const px = (value) => ({ value, units: 'pixels' })
/** 按模块的宽高比居中裁剪 */
export function toImage(img, width, height, altText) {
  const ratio = width / height
  let w = img.width
  let h = Math.round(w / ratio)
  if (h > img.height) {
    h = img.height
    w = Math.round(h * ratio)
  }
  return {
    uploadDestinationId: img.uploadId,
    imageCropSpecification: { size: { width: px(w), height: px(h) }, offset: { x: px(Math.floor((img.width - w) / 2)), y: px(Math.floor((img.height - h) / 2)) } },
    altText: altText || ''
  }
}

// ---------------------------------------------------------------- 对比表

const reposition = (list) => list.forEach((x, i) => (x.position = i + 1))
export function addColumn(table) {
  table.productColumns.push({ position: table.productColumns.length + 1, highlight: false, title: '', asin: '', metrics: [] })
}
export function removeColumn(table, index) {
  table.productColumns.splice(index, 1)
  reposition(table.productColumns)
}
export function addMetric(table) {
  table.metricRowLabels.push({ position: table.metricRowLabels.length + 1, value: '' })
}
/** 删除一行：各商品对应位置的值一并删除，后面的前移 */
export function removeMetric(table, index) {
  const pos = table.metricRowLabels[index].position
  table.metricRowLabels.splice(index, 1)
  reposition(table.metricRowLabels)
  table.productColumns.forEach((c) => {
    c.metrics = (c.metrics || []).filter((m) => m.position !== pos).map((m) => (m.position > pos ? { ...m, position: m.position - 1 } : m))
  })
}
export const metricOf = (column, position) => column.metrics?.find((m) => m.position === position)?.value || ''
export function setMetric(column, position, value) {
  const m = (column.metrics ||= []).find((x) => x.position === position)
  if (m) m.value = value
  else column.metrics.push({ position, value })
}
