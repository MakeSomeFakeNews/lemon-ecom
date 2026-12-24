import { EcomLocalStatus, EcomOrderType, EcomReturnStatus, FulfillmentType, InboundStatus, ReturnType } from '@web/constants/enums'
import { t } from '@/locales'
import { dictColor } from '@/store/dict'
import { money, qty, shortMoney } from '@/utils/format'
import { fileUrl } from '@/utils/request'

/** 跨境电商区共用的格式化与状态规则（规则与 Web 端 views/ecom 及后端校验一致） */

const S = EcomLocalStatus
const is = (o, ...statuses) => statuses.includes(o.localStatus)
export const isBlank = (v) => v === null || v === undefined || v === ''

// ---------------------------------------------------------------- 格式化

/** 本位币金额：-¥12.50；空值返回空字符串（没有权限时后端不返回，页面据此不显示） */
export function baseMoney(v, short = false) {
  if (isBlank(v)) return ''
  const n = Number(v)
  const text = (short ? shortMoney : money)(Math.abs(n))
  return `${n < 0 && /[1-9]/.test(text) ? '-' : ''}¥${text}`
}
/** 原币金额：USD 12.50 */
export const fcMoney = (currency, v) => (isBlank(v) ? '-' : `${currency || ''} ${money(v)}`.trim())
export const percent = (v) => (isBlank(v) ? '' : `${Math.round(Number(v) * 10) / 10}%`)
/** 数量合计 */
export const sumQty = (list, key = 'qty') => qty((list || []).reduce((sum, x) => sum + (Number(x[key]) || 0), 0))

/** 后端时间转 Date：iOS 不能解析「yyyy-MM-dd HH:mm:ss」，换成斜杠 */
export const parseTime = (s) => (s ? new Date(String(s).slice(0, 19).replace('T', ' ').replace(/-/g, '/')) : null)
/** 两个日期（含时间的只取日期）相差的天数：to − from */
export function dayDiff(from, to = new Date()) {
  const day = (v) => {
    const d = v instanceof Date ? v : parseTime(v)
    return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  }
  return Math.round((day(to) - day(from)) / 86400000)
}

/** 字典颜色：l-tag 没有 magenta，按红色显示 */
export function tagTone(list, value) {
  const color = dictColor(list, value)
  return color === 'magenta' ? 'red' : color
}

// ---------------------------------------------------------------- 交互

/** 带标题的确认框（写操作说明后果），返回是否确认 */
export function confirmBox(title, content, confirmText) {
  return new Promise((resolve) =>
    uni.showModal({ title, content, confirmText: confirmText || t('common.ok'), cancelText: t('common.cancel'), success: (r) => resolve(!!r.confirm), fail: () => resolve(false) })
  )
}
export const alertBox = (title, content) => uni.showModal({ title, content, showCancel: false, confirmText: t('common.ok') })
export function copyText(text) {
  if (text) uni.setClipboardData({ data: String(text) })
}
export function previewImage(src) {
  if (src) uni.previewImage({ urls: [fileUrl(src)] })
}

/** 详情中处理后通知列表刷新：notifyChanged('order')，列表用 uni.$on(CHANGED.order) 监听 */
export const CHANGED = { order: 'ecom:order-changed', inbound: 'ecom:inbound-changed', return: 'ecom:return-changed' }
export const notifyChanged = (kind) => uni.$emit(CHANGED[kind])

// ---------------------------------------------------------------- 平台订单

/** 状态标签页，与 Web 端订单页相同：每个标签对应若干处理状态 */
export const ORDER_TABS = [
  { value: 'pending', statuses: [S.PENDING] },
  { value: 'outOfStock', statuses: [S.OUT_OF_STOCK] },
  { value: 'toLabel', statuses: [S.AUDITED] },
  { value: 'toShip', statuses: [S.LABELED, S.OUTBOUND, S.PARTIAL] },
  { value: 'shipped', statuses: [S.SHIPPED] },
  { value: 'abnormal', statuses: [S.EXCEPTION, S.ON_HOLD] },
  { value: 'all', statuses: [] }
]
/** 处理状态所在的标签页（首页待办的 ?localStatus=） */
export const tabOfStatus = (status) => ORDER_TABS.find((x) => x.statuses.includes(status))?.value || 'all'

/** 审核：待审核、异常的自发货订单 */
export const canAudit = (o) => is(o, S.PENDING, S.EXCEPTION) && o.fulfillment === FulfillmentType.SELLER
/** 挂起：发货前 */
export const canHold = (o) => is(o, S.PENDING, S.EXCEPTION, S.OUT_OF_STOCK, S.AUDITED, S.LABELED)
export const canUnhold = (o) => is(o, S.ON_HOLD)
/** 重新回传发货：已发货且有运单号；手工单、补发单不回传平台 */
export const canShipConfirm = (o) => is(o, S.SHIPPED, S.PARTIAL) && !!o.trackingNo && ![EcomOrderType.MANUAL, EcomOrderType.RESEND].includes(o.orderType)

/** 利润：已发货、已关闭的为实际利润，之前为审单时的预估；后端没有返回时 value 为空 */
export function profitOf(o) {
  const est = !is(o, S.SHIPPED, S.CLOSED)
  if (est) return { est, value: o.estProfit, rate: o.estProfitRate }
  const total = Number(o.totalBase)
  return { est, value: o.profit, rate: total && !isBlank(o.profit) ? (Number(o.profit) / total) * 100 : null }
}

/** 承诺发货的提示：{ tone, text }，逾期 / 24 小时内到期 / 其他；已发货、已关闭或没有承诺时间时为 null */
export function dueOf(o) {
  if (!o.shipBy || is(o, S.SHIPPED, S.CLOSED)) return null
  const hours = (parseTime(o.shipBy).getTime() - Date.now()) / 3600000
  if (hours < 0) {
    const h = Math.max(1, Math.floor(-hours))
    return { tone: 'danger', text: h >= 24 ? t('ecom.order.overdueDays', { n: Math.floor(h / 24) }) : t('ecom.order.overdueHours', { n: h }) }
  }
  if (hours < 24) return { tone: 'warning', text: t('ecom.order.dueHours', { n: Math.max(1, Math.ceil(hours)) }) }
  return { tone: 'normal', text: t('ecom.order.shipBefore', { time: String(o.shipBy).slice(5, 16) }) }
}

/** 需要先处理的问题：挂起原因、异常 / 缺货说明、地址校验不通过 */
export function alertsOf(o) {
  const list = []
  if (o.localStatus === S.ON_HOLD) list.push({ key: 'hold', tone: 'warning', icon: 'circle-pause', title: t('ecom.order.onHold'), text: o.holdReason || '-' })
  if (o.exception && !is(o, S.SHIPPED, S.CLOSED)) {
    const danger = o.localStatus === S.EXCEPTION
    list.push({ key: 'exception', tone: danger ? 'danger' : 'warning', icon: 'triangle-alert', title: t('ecom.order.exception'), text: o.exception })
  }
  // 审核时地址校验不通过的，异常原因中已写明地址问题，不重复显示
  if (o.addressInvalid === 1 && !is(o, S.SHIPPED, S.CLOSED) && !(o.addressIssue && String(o.exception || '').includes(o.addressIssue))) {
    list.push({ key: 'address', tone: 'danger', icon: 'map-pin', title: t('ecom.order.addressInvalid'), text: o.addressIssue || '-' })
  }
  return list
}

// ---------------------------------------------------------------- 头程货件

export const canReceiveInbound = (i) => i.status === InboundStatus.SHIPPED
/** 头程费用合计 = 运费 + 关税 + 其他；都没有返回时为空 */
export function inboundCost(i) {
  const parts = [i.freight, i.duty, i.otherCost]
  return parts.every(isBlank) ? null : parts.reduce((sum, v) => sum + (Number(v) || 0), 0)
}
/** 预计到达：在途的显示剩余 / 超期天数，{ overdue, text } */
export function etaOf(i) {
  if (i.status !== InboundStatus.SHIPPED || !i.etaDate) return null
  const left = -dayDiff(i.etaDate)
  if (left < 0) return { overdue: true, text: t('ecom.inbound.overdue', { n: -left }) }
  return { overdue: false, text: left === 0 ? t('ecom.inbound.dueToday') : t('ecom.inbound.daysLeft', { n: left }) }
}

// ---------------------------------------------------------------- 退货退款

/** 退货入库：退货退款、待处理 */
export const canReceiveReturn = (r) => r.returnType === ReturnType.RETURN_REFUND && r.status === EcomReturnStatus.PENDING
/** 登记退款：仅退款的待处理单、退货退款的已入库单 */
export const canRefund = (r) =>
  (r.returnType === ReturnType.REFUND_ONLY && r.status === EcomReturnStatus.PENDING) || (r.returnType === ReturnType.RETURN_REFUND && r.status === EcomReturnStatus.RECEIVED)
