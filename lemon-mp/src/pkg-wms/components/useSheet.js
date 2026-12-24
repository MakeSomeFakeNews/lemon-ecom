import { reactive } from 'vue'
import { OPTION_PAGE_SIZE, materialOptions } from '@/api/wms'

/**
 * 搜索弹层（SearchSheet）的状态和分页查询，一个页面共用一个弹层：
 *   const sheet = useSheet({ customer: async (keyword, page) => ({ items, hasMore }) })
 *   sheet.open('customer')；sheet.open('material', '关键字') 以初始关键字打开；只采用最后一次查询的结果
 */
export function useSheet(loaders) {
  const sheet = reactive({ type: '', initial: '', keyword: '', items: [], loading: false, hasMore: false })
  let page = 1
  let seq = 0

  async function load(keyword, more) {
    const { type } = sheet
    if (!type) return
    const current = ++seq
    const next = more ? page + 1 : 1
    if (!more) sheet.keyword = keyword
    sheet.loading = true
    try {
      const { items, hasMore } = await loaders[type](keyword, next)
      if (current !== seq || type !== sheet.type) return
      page = next
      sheet.items = more ? [...sheet.items, ...items.filter((it) => !sheet.items.some((x) => x.id === it.id))] : items
      sheet.hasMore = hasMore
    } finally {
      if (current === seq) sheet.loading = false
    }
  }

  // 打开后由 SearchSheet 触发一次 search(initial)
  sheet.open = (type, initial = '') => Object.assign(sheet, { items: [], hasMore: false, initial, type })
  sheet.close = () => (sheet.type = '')
  sheet.search = (keyword) => load(keyword, false)
  sheet.more = () => load(sheet.keyword, true)
  return sheet
}

/** 编码 + 名称的选项（客户、供应商、承运商） */
export const partnerItems = (list) => list.map((p) => ({ id: p.id, title: p.name, sub: [p.code, p.contact, p.phone].filter(Boolean).join(' · '), raw: p }))

/** 商品：主图（物料资料中排在第一张的图片）作为缩略图 */
export async function loadMaterials(keyword, page) {
  const list = (await materialOptions(keyword, page).catch(() => [])) || []
  return {
    items: list.map((m) => ({ id: m.id, title: m.name, sub: [m.code, m.spec, m.unit].filter(Boolean).join(' · '), image: m.imageUrl, raw: m })),
    hasMore: list.length >= OPTION_PAGE_SIZE
  }
}
