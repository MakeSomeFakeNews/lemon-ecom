import { message } from 'ant-design-vue'
import { t } from '@/locales'
import { FreightChargeMode, FreightRfqStatus } from '@/constants/enums'
import { qty } from '@/utils/number'

/** 询价单按状态可做的操作（与后端 EcomFreightRfqService 的校验一致） */
export const isDraft = (r) => r.status === FreightRfqStatus.DRAFT
export const isInquiring = (r) => r.status === FreightRfqStatus.INQUIRING
export const isAwarded = (r) => r.status === FreightRfqStatus.AWARDED
export const canCancel = (r) => isDraft(r) || isInquiring(r)
export const canDelete = (r) => isDraft(r) || r.status === FreightRfqStatus.CANCELLED
/** 撤销选定：还没有写回货件 */
export const canUnaward = (r) => isAwarded(r) && r.appliedInboundId == null

/** 物流商打开的报价地址：令牌放在 # 之后，浏览器不会把它发送到服务器日志或 Referer */
export const quoteUrl = (token) => `${location.origin}/freight-quote#${token}`

export async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text)
    message.success(t('common.msg.copied'))
  } catch {
    message.info(t('ecomRfq.link.copyManually'))
  }
}

/** 时效：10 ~ 15 天 */
export const daysText = (q) => (q.daysMin == null && q.daysMax == null ? '-' : t('ecomRfq.quote.days', { d: [...new Set([q.daysMin, q.daysMax].filter((v) => v != null))].join(' ~ ') }))
/** 单价：带计费单位 */
export const unitPriceText = (q) => `${qty(q.unitPrice)} ${q.currency}${q.chargeMode === FreightChargeMode.PER_SHIPMENT ? '' : ' / kg'}`

export const newQuote = (currency = 'CNY') => ({
  channelName: '', transportMode: undefined, chargeMode: FreightChargeMode.PER_KG, unitPrice: undefined, surcharge: undefined, currency, volumeDivisor: undefined,
  daysMin: undefined, daysMax: undefined, validUntil: undefined, remark: ''
})
export const quotePayload = (q) => ({
  channelName: q.channelName?.trim(), transportMode: q.transportMode || null, chargeMode: q.chargeMode, unitPrice: q.unitPrice, surcharge: q.surcharge ?? null, currency: q.currency,
  volumeDivisor: q.chargeMode === FreightChargeMode.PER_VOLUME_KG ? (q.volumeDivisor ?? null) : null, daysMin: q.daysMin ?? null, daysMax: q.daysMax ?? null,
  validUntil: q.validUntil || null, remark: q.remark || null
})
/** 报价的必填检查，返回提示文字，没有问题时为空 */
export function quoteError(quotes) {
  if (!quotes.length) return t('ecomRfq.quote.required')
  if (quotes.some((q) => !q.channelName?.trim())) return t('ecomRfq.quote.inputChannel')
  if (quotes.some((q) => !(Number(q.unitPrice) > 0))) return t('ecomRfq.quote.inputPrice')
  if (quotes.some((q) => !q.currency)) return t('ecomRfq.quote.selectCurrency')
  if (quotes.some((q) => q.daysMin != null && q.daysMax != null && q.daysMax < q.daysMin)) return t('ecomRfq.quote.daysInvalid')
  return ''
}
