import { t } from '@/locales'
import { materialUnits, pageStock } from '@/api/wms'
import { qty, today } from '@/utils/format'
import { availableQty, locationText, qty4 } from '../mobile'

/**
 * 快速开单的明细行（与 Web 端 OrderForm 的辅助单位处理一致）：
 * row.exact 记录折算前的基本单位数量：按包装单位显示的数量有舍入（13 件 = 1.0833 箱），提交、累加、换单位都以它为准。
 * 行上的 qty / price 是所选单位（unitName，空为基本单位）的数量和含税单价，提交、默认价、促销、库存比较都折算为基本单位
 * （基本数量 = qty × 换算率，基本单价 = price ÷ 换算率）。序列号物料只按基本单位录入（数量 = 序列号个数）
 */

/** 所选单位的换算率，基本单位为 1 */
export const ratioOf = (row) => (row.unitName ? Number(row.unitRatio) || 1 : 1)

/** 基本单位数量；qty 是由基本数量折算来的且没有再改过时，直接取原来的基本数量，不经过舍入 */
export function baseQty(row) {
  const ratio = ratioOf(row)
  const e = row.exact
  return e && e.qty === row.qty && e.ratio === ratio ? e.base : qty4((Number(row.qty) || 0) * ratio)
}

/** 按包装录入的行混入了散件（或由基本单位换算而来）：数量以基本数量为准，换算率变化时不能按包装数重算；手工改过数量后不再算混合 */
const isMixed = (row) => !!row.exact?.mixed && row.exact.qty === row.qty

/** 按基本单位数量设置本行数量（扫码累加、步进、换单位）；mixed 为本次加入的不是所选包装的整数 */
export function setBaseQty(row, base, mixed = false) {
  const ratio = ratioOf(row)
  const kept = mixed || isMixed(row)
  row.qty = qty4(base / ratio)
  row.exact = { qty: row.qty, ratio, base: qty4(base), mixed: kept }
}

/** 扫码累加：扫到的不是所选包装（散件、其他包装）时为混合录入 */
export const addBaseQty = (row, n) => setBaseQty(row, baseQty(row) + n, n !== ratioOf(row))

/** 基本单位含税单价（四位小数，与后端保存的单价一致） */
export const basePrice = (row) => (row.price == null ? null : qty4(Number(row.price) / ratioOf(row)))

/** 行金额：按后端的口径（基本数量 × 基本单价，四舍五入到分） */
export const lineAmount = (row) => Math.round(baseQty(row) * (Number(basePrice(row)) || 0) * 100) / 100

/** 单位选项：第一项为基本单位 */
export function unitRange(row) {
  return [
    { unit: '', ratio: 1, label: row.unit || t('wms.sale.baseUnit') },
    ...(row.units || []).map((u) => ({ ...u, label: t('wms.sale.unitOption', { unit: u.unit, ratio: `${qty(u.ratio)}${row.unit || ''}` }) }))
  ]
}

/** 切换录入单位：数量、单价按新单位折算（基本数量、基本单价不变） */
export function changeUnit(row, unit) {
  const base = baseQty(row)
  const price = basePrice(row)
  row.unitName = unit?.unit || null
  row.unitRatio = unit?.unit ? Number(unit.ratio) || 1 : 1
  setBaseQty(row, base, true)
  if (price != null) row.price = qty4(price * row.unitRatio)
}

const fetchUnits = async (materialId) =>
  ((await materialUnits(materialId)) || []).map((u) => ({ unit: u.unit, ratio: Number(u.ratio) })).filter((u) => u.unit && u.ratio > 0)

/**
 * 明细行的辅助单位（每个开单页面各用一份）。换算率可能在开单期间被修改，不跨页面缓存，保存前用 changedRow 重新核对。
 *
 *   const units = useUnits()
 *   units.attach(row)                  // 加入商品后读取可选单位
 *   await units.changedRow(rows)       // 保存前：换算率已变的第一行（已更新并弹窗列出全部变化，由用户核对后重新保存），没有时为 null；读取失败时抛错
 *
 * 整包装录入的行保留包装数、按新换算率计算；混合录入的行（13 件 = 1.0833 箱）保留精确的基本数量，改为按基本单位录入
 */
export function useUnits() {
  /** 当前单位不在设置中时也保留，保存时由后端提示 */
  const withCurrent = (row, list) => (row.unitName && !list.some((u) => u.unit === row.unitName) ? [...list, { unit: row.unitName, ratio: row.unitRatio }] : list)

  async function attach(row) {
    const list = await fetchUnits(row.materialId).catch(() => [])
    row.units = withCurrent(row, list)
  }

  async function changedRow(rows) {
    const used = rows.filter((r) => r.unitName)
    if (!used.length) return null
    const ids = [...new Set(used.map((r) => r.materialId))]
    // 核对期间不能再修改明细
    uni.showLoading({ title: t('common.processing'), mask: true })
    let latest
    try {
      latest = new Map(await Promise.all(ids.map(async (id) => [id, await fetchUnits(id)])))
    } finally {
      uni.hideLoading()
    }
    let first = null
    const notes = []
    used.forEach((row) => {
      const list = latest.get(row.materialId)
      const unit = list.find((u) => u.unit === row.unitName)
      row.units = withCurrent(row, list)
      if (!unit || unit.ratio === ratioOf(row)) return
      const price = basePrice(row)
      const text = { name: row.materialName, unit: row.unitName, ratio: `${qty(unit.ratio)}${row.unit || ''}` }
      if (isMixed(row)) {
        // 不能用显示的包装数（有舍入）乘新换算率
        const base = baseQty(row)
        Object.assign(row, { unitName: null, unitRatio: 1, qty: base, exact: null, price })
        notes.push(t('wms.sale.unitChangedMixed', { ...text, qty: `${qty(base)}${row.unit || ''}` }))
      } else {
        // 包装数不变，基本数量按新换算率；基本单价不变
        row.unitRatio = unit.ratio
        row.exact = null
        if (price != null) row.price = qty4(price * unit.ratio)
        notes.push(t('wms.sale.unitChangedPack', { ...text, n: qty(row.qty), qty: `${qty(baseQty(row))}${row.unit || ''}` }))
      }
      first = first || row
    })
    if (notes.length) uni.showModal({ title: t('wms.sale.unitChangedTitle'), content: notes.join('\n'), showCancel: false })
    return first
  }

  return { attach, changedRow }
}

/**
 * 库位 / 批次：指定仓库中该物料的可用库存，先到期先出（过期的排最后），默认第一项；
 * keep 为原来选中的 { locationId, batchNo }，仍有库存时保持选中
 */
export async function loadSlots(row, warehouseId, keep) {
  // 连续切换仓库时只采用最后一次查询的结果
  const seq = (row.slotSeq = (row.slotSeq || 0) + 1)
  row.slots = []
  row.slotIndex = 0
  row.slotsLoading = false
  if (!warehouseId) return
  row.slotsLoading = true
  try {
    const res = await pageStock({ warehouseId, materialId: row.materialId, current: 1, size: 200 })
    if (seq !== row.slotSeq) return
    const todayStr = today()
    const rank = (s) => (s.expiryDate && s.expiryDate < todayStr ? 2 : s.expiryDate ? 0 : 1)
    row.slots = (res.records || [])
      .filter((s) => availableQty(s) > 0)
      .sort((a, b) => rank(a) - rank(b) || String(a.expiryDate || '').localeCompare(String(b.expiryDate || '')))
      .map((s) => ({
        locationId: s.locationId || null,
        batchNo: s.batchNo || null,
        available: availableQty(s),
        label: [locationText(s.locationCode), s.batchNo, t('wms.common.availableN', { n: qty(availableQty(s)) })].filter(Boolean).join(' · ')
      }))
    if (keep) row.slotIndex = Math.max(0, row.slots.findIndex((s) => s.locationId === keep.locationId && s.batchNo === keep.batchNo))
  } catch {
    // 错误已提示
  } finally {
    if (seq === row.slotSeq) row.slotsLoading = false
  }
}

/** 所选库位批次的可用数量不足（按基本单位比较） */
export const overStock = (row) => baseQty(row) > (row.slots[row.slotIndex]?.available || 0)
