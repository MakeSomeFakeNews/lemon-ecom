import { nextTick, reactive, ref, watch } from 'vue'
import { t } from '@/locales'
import { vibrate } from '@/composables/useAction'
import { materialByBarcode, materialOptions, suggestPutaway } from '@/api/wms'

/**
 * 扫码作业的公共逻辑（与 Web 端 components/mobile/mobile.js、components/wms/wms.js 一致）
 */

/**
 * 扫码解析：先按库位编码匹配当前仓库的库位，再按物料条码 / 包装条码 / 物料编码查物料；都不匹配时由页面按序列号等处理
 *
 * @param locations 当前仓库的库位选项 [{ id, code, name }]
 * @returns {{ type: 'location', location } | { type: 'material', material, unit, ratio } | { type: 'unknown', code, failed }}
 *   failed 为 true 表示查询条码的接口失败（断网等），不能当作「没有这个条码」处理
 */
export async function resolveScan(code, locations = []) {
  const location = locations.find((l) => l.code === code)
  if (location) return { type: 'location', location }
  let failed = false
  const hit = await materialByBarcode(code).catch(() => {
    failed = true
    return null
  })
  if (hit?.material) return { type: 'material', material: hit.material, unit: hit.unit, ratio: Number(hit.ratio) || 1 }
  return { type: 'unknown', code, failed }
}

/** 扫码结果提示：显示在扫码框下方，成功短震、失败长震。模板中 tip.text / tip.ok；tip.cls 为结果条 .m-result 的类，每次扫码交替，重新播放闪烁动画 */
export function useScanTip() {
  const tip = reactive({ text: '', ok: true, cls: '' })
  let n = 0
  tip.show = (text, ok = true) => {
    tip.text = text
    tip.ok = ok
    tip.cls = `m-result--${ok ? 'ok' : 'fail'} m-result--flash${++n % 2}`
    vibrate(ok)
  }
  return tip
}

/** 连续扫码按扫描的先后逐个处理：前一次还在查询条码时，后一次排队，避免「物料、库位」的先后颠倒 */
export function useScanQueue(handler) {
  let last = Promise.resolve()
  return (code) => {
    last = last.then(() => handler(code)).catch(() => {})
    return last
  }
}

/**
 * 开单扫码：连续扫「物料、序列号」共用同一组，解析物料后为后续码指定行。
 * 手工选择（包括重选同一行）开启新组。旧组不能切换当前行，但未录入的码始终要逐笔处理。
 */
export function useTradeScanQueue({ activeRow, saving, tip, sheet, rows, addMaterial, fillPrices, warehouseId, getLocations, currentLocation }) {
  const pending = ref(0)
  const issues = ref([])
  let group = { row: activeRow.value }
  let selection = 0
  function activateRow(row, manual = true) {
    group = { row, selected: manual && row ? ++selection : 0 }
    activeRow.value = row
    tip.ok = true
    tip.text = row?.serialEnabled === 1 ? t('wms.common.scanSerial', { name: row.materialName }) : ''
  }
  // 删除行、拆分赠品或校验定位也可能改变选中行。
  watch(activeRow, (row) => {
    if (row !== (group.unconfirmed ? null : group.row)) activateRow(row, false)
  }, { flush: 'sync' })

  // 切仓会清空库位或序列号。连同尚未执行的排队扫码一起作废，切回同仓也不能恢复。
  // 修改销售明细仓库只影响对应行。
  let warehouseVersion = 0
  let headerVersion = 0
  const rowVersions = new WeakMap()
  function warehouseChanged(row) {
    warehouseVersion++
    if (row) rowVersions.set(row, warehouseVersion)
    else headerVersion = warehouseVersion
    // 还有在途码时保留原组，切仓前后连续扫的码都要等待物料确认。
    if (!row || row === group.row) {
      group.selected = 0
      if (!pending.value) activateRow(activeRow.value, false)
    }
  }
  watch(warehouseId, () => warehouseChanged(), { flush: 'sync' })

  let issueSeq = 0
  const rowVersion = (row) => Math.max(headerVersion, rowVersions.get(row) || 0)
  const binding = (row) => ({
    name: row?.materialName,
    serialItem: row?.serialEnabled === 1 ? row.materialId : null,
    rowKey: row?.key,
    version: rowVersion(row),
    selection
  })
  function resolveIssue(issue, row) {
    if (!issue) return
    const index = issues.value.indexOf(issue)
    if (index < 0) return
    issues.value.splice(index, 1)
    // 只有实际录入物料或序列号才能传递行。跳过、命中库位都不能证明后码属于原行。
    for (const next of issues.value) {
      if (next.after !== issue.id) continue
      Object.assign(next, binding(row), { after: undefined, reselect: !row })
      if (!row) next.text = t('wms.common.scanChooseRow', { code: next.code })
    }
  }
  async function skipScan() {
    const issue = issues.value[0]
    if (!issue || pending.value) return
    if (!(await confirmDiscard(t('wms.common.scanSkipConfirm', { code: issue.code })))) return
    if (!pending.value && issues.value[0] === issue) resolveIssue(issue)
  }

  // 多候选：关闭弹层、改搜别的商品都不会自动消除本次扫码。
  let choosing
  // 成功开单后即使活动行已经为空，也要重建扫码组，避免上单跳过的码阻止新单查找物料。
  function resetScans() {
    choosing = null
    activateRow(null, false)
  }
  function chooseScan(issue) {
    if (!issue?.choices || sheet.type) return
    choosing = issue
    sheet.open('material', issue.code)
  }
  function acceptChoice(material) {
    if (!choosing || sheet.loading || sheet.initial !== choosing.code) return
    // 原候选只包含第一页。翻页后必须核对已返回的同一搜索结果，不能只看输入中的关键词。
    const inResults = sheet.keyword === choosing.code && sheet.items.some((item) => item.id === material.id)
    if (!choosing.choices?.includes(material.id) && !inResults) return
    resolveIssue(choosing, activeRow.value)
    choosing = null
  }

  const enqueue = useScanQueue(async ({ code, target, version, retries }) => {
    const retry = retries.find((i) => issues.value.includes(i))
    const row = target.row
    const scan = {
      current: () => target === group,
      select(next) {
        target.unconfirmed = false
        target.selected = 0
        target.row = next
        if (target === group) activeRow.value = next
      }
    }
    function fail(text, choices) {
      const issue = retry || {
        id: ++issueSeq, code, ...binding(row),
        after: target.unconfirmed || undefined
      }
      Object.assign(issue, { text, choices })
      if (!issues.value.includes(issue)) issues.value.push(issue)
      vibrate(false)
      if (choices && scan.current()) chooseScan(issue)
      return issue.id
    }
    // 查询失败或切仓作废的码都可能是切换物料的条码。保留原行用于报错，后续码等待补扫。
    function unconfirmed(text, choices) {
      target.unconfirmed = fail(text, choices)
      if (scan.current()) activeRow.value = null
    }
    function staleWarehouse(destination = row) {
      if (version >= rowVersion(row) && version >= rowVersion(destination)) return false
      unconfirmed(t('wms.common.scanWarehouse', { code }))
      return true
    }
    function add(m, ratio, unit) {
      // 查条码期间，实际命中的已有销售行也可能单独切过仓。
      if (staleWarehouse(rows().find((r) => !r.gift && r.materialId === m.id))) return
      addMaterial(m, ratio, unit, scan)
      resolveIssue(retry, target.row)
    }
    if (staleWarehouse()) return
    if (retry?.after && issues.value.some((i) => i.id === retry.after)) {
      return unconfirmed(t('wms.common.scanUnconfirmed', { code }))
    }
    if (retry?.choices) return unconfirmed(retry.text, retry.choices)
    // 切仓后的库位尚未返回时，不能把库位条码当作序列号。
    const locations = getLocations ? await getLocations() : []
    if (staleWarehouse()) return
    if (!locations) return unconfirmed(t('wms.common.scanNetwork', { code }))
    const hit = await resolveScan(code, locations)
    if (staleWarehouse()) return
    if (hit.type === 'location') {
      currentLocation.value = hit.location
      if (!retry && !target.unconfirmed && row && rows().includes(row) && !row.locationId) row.locationId = hit.location.id
      // 补扫命中库位，依赖它的序列号仍未确定接收行。新码也要等待确认，不能沿用前一物料。
      const dependent = retry && issues.value.find((i) => i.after === retry.id)
      if (dependent) {
        target.unconfirmed = dependent.id
        target.row = null
        target.selected = 0
        if (scan.current()) activeRow.value = null
      }
      resolveIssue(retry)
      if (scan.current()) tip.show(t('wms.common.currentLocationN', { code: hit.location.code }))
      return
    }
    if (hit.type === 'material') return add(hit.material, hit.ratio, hit.unit)
    if (hit.failed) return unconfirmed(t('wms.common.scanNetwork', { code }))
    // 必须在前码处理完之后明确点选接收行。换仓、自动定位、先前或无关的物料扫码均不算确认。
    const selectedSerial = retry && row?.serialEnabled === 1 && target.selected > retry.selection
    if (retry?.reselect && !selectedSerial) {
      return unconfirmed(t('wms.common.scanChooseRow', { code }))
    }
    // 最初没选序列号行的码应重试商品搜索，不能因为中途扫了别的商品就变成它的序列号。
    const retryMaterial = retry && !retry.serialItem && !selectedSerial
    // 前码未确认时，后续未知码既不能沿用上一行，也不能用模糊搜索自动添加其他商品。
    if (target.unconfirmed && !retryMaterial) {
      return unconfirmed(t('wms.common.scanUnconfirmed', { code }))
    }
    // 不能把原物料的待重扫序列号记到另一行，或退回到模糊搜索。
    if (retry?.serialItem) {
      const sameRow = retry.rowKey === row?.key
      const changed = !sameRow || retry.version !== rowVersion(row)
      if (retry.serialItem !== row?.materialId || row.serialEnabled !== 1 ||
          (changed && (!selectedSerial || (!sameRow && rows().some((r) => r.key === retry.rowKey))))) {
        return unconfirmed(t('wms.common.scanReselect', { name: retry.name, code }))
      }
    }
    if (row?.serialEnabled === 1 && !retryMaterial) {
      if (!rows().includes(row)) return fail(t('wms.common.scanRowRemoved', { code }))
      if (rows().some((r) => r.serials.includes(code))) return fail(t('wms.common.serialScanned', { code }))
      if (row.gift && row.serials.length >= Number(row.qty)) return fail(t('wms.sale.giftSerialFull', { name: row.materialName, code }))
      row.serials.push(code)
      if (!row.gift) {
        row.qty = row.serials.length
        fillPrices([row])
      }
      resolveIssue(retry, row)
      if (scan.current()) tip.show(t('wms.common.serialAdded', { name: row.materialName, code, n: row.serials.length }))
      return
    }
    const list = await materialOptions(code).catch(() => null)
    if (staleWarehouse()) return
    if (!list) return unconfirmed(t('wms.common.scanNetwork', { code }))
    const exact = list.find((m) => m.code === code)
    if (exact || list.length === 1) return add(exact || list[0], 1)
    if (!list.length) return unconfirmed(t('wms.common.unknownCode', { code }))
    unconfirmed(t('wms.common.scanMultiple', { code }), list.map((m) => m.id))
  })
  function onScan(code) {
    if (saving.value) return
    // 仅重试入队时已提示的同码。执行时取仍未解决的第一笔，连续补扫同码逐笔消除。
    const retries = issues.value.filter((i) => i.code === code)
    pending.value++
    return enqueue({ code, target: group, version: warehouseVersion, retries }).finally(() => pending.value--)
  }
  return { onScan, pending, activateRow, issues, skipScan, chooseScan, acceptChoice, warehouseChanged, resetScans }
}

/**
 * 把扫到的行滚动到扫码区（.m-head，吸顶）下方；已经完整显示在扫码区和底部操作栏之间时不滚动
 *
 * @param id 行元素的 id
 */
export async function locateRow(id) {
  await nextTick()
  const info = uni.getSystemInfoSync()
  const windowTop = info.windowTop || 0
  const footer = uni.upx2px(150)
  uni.createSelectorQuery()
    .select(`#${id}`)
    .boundingClientRect()
    .select('.m-head')
    .boundingClientRect()
    .selectViewport()
    .scrollOffset(() => {})
    .exec(([row, head, view]) => {
      if (!row || !view) return
      if (row.top >= (head?.bottom || windowTop) && row.bottom <= windowTop + info.windowHeight - footer) return
      uni.pageScrollTo({ scrollTop: Math.max(0, view.scrollTop + row.top - windowTop - (head?.height || 0) - 8), duration: 200 })
    })
}

/** 确认提示，返回是否确认（放弃未保存的录入等） */
export function confirmDiscard(content) {
  return new Promise((resolve) =>
    uni.showModal({ title: t('common.tip'), content, confirmText: t('common.ok'), cancelText: t('common.cancel'), success: (r) => resolve(r.confirm), fail: () => resolve(false) })
  )
}

/** 完成比例（进度条宽度） */
export const percentOf = (n, total) => `${Number(total) > 0 ? Math.min(100, Math.round((Number(n) / Number(total)) * 100)) : 0}%`

/** 四位小数舍入（数量累加时避免浮点误差） */
export const qty4 = (n) => Math.round((Number(n) || 0) * 10000) / 10000

/** 可用数量 = 库存 − 冻结 */
export const availableQty = (s) => Number(s.qty || 0) - Number(s.frozenQty || 0)

/** 订单明细的未入库数量（与后端一致：数量 − 已完成 + 退货补发） */
export const openQty = (i) => Math.max(qty4(Number(i.qty) - Number(i.doneQty || 0) + Number(i.replenishQty || 0)), 0)

/** 库位显示：空为未指定 */
export const locationText = (code) => code || t('wms.common.unspecified')

/** 拆分序列号文本（与后端 WmsConstants.splitSerials 一致） */
export function splitSerials(text) {
  if (!text) return []
  return String(text)
    .split(/[,，;；\s]+/)
    .filter(Boolean)
}

let seq = 0
/** 前端新增行的唯一键 */
export const rowKey = () => `new-${Date.now()}-${++seq}`

/**
 * 上架推荐：为没有选库位的行按上架策略（默认库位 → 同批次 → 同物料 → 空库位）填入库位，返回填入的行数
 *
 * @param key 库位字段，调拨的调入库位为 toLocationId
 */
export async function fillPutaway(warehouseId, rows, key = 'locationId') {
  const targets = rows.filter((r) => r.materialId && !r[key])
  if (!warehouseId || !targets.length) return 0
  const res = await suggestPutaway({ warehouseId, lines: targets.map((r) => ({ materialId: r.materialId, batchNo: r.batchNo || null })) })
  let filled = 0
  targets.forEach((r, i) => {
    if (res?.[i]?.locationId) {
      r[key] = res[i].locationId
      filled++
    }
  })
  return filled
}

/** 数字输入框的值转为数字，空为 null；按 [min, max] 截断 */
export function toNumber(v, min = 0, max) {
  if (v === '' || v === null || v === undefined) return null
  let n = Number(v)
  if (!Number.isFinite(n)) return null
  if (n < min) n = min
  if (max !== undefined && max !== null && n > max) n = max
  return qty4(n)
}

/** 选库位的 picker 选项：第一项为空（未指定 / 推荐） */
export function locationRange(locations, emptyLabel) {
  return [{ id: null, label: emptyLabel }, ...locations.map((l) => ({ id: l.id, label: l.name && l.name !== l.code ? `${l.code} ${l.name}` : l.code }))]
}

export function locationIndex(range, id) {
  return Math.max(0, range.findIndex((r) => r.id === (id || null)))
}
