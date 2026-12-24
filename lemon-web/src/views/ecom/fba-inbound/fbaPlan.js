import { t } from '@/locales'
import { FbaPlanStatus } from '@/constants/enums'
import { money } from '@/utils/number'

/** FBA 入库计划按状态所在的步骤（0 建计划、1 装箱、2 分仓、3 运输、4 完成）与可做的操作（与后端 FbaPlanOpType 一致） */
const STEP = {
  [FbaPlanStatus.DRAFT]: 0,
  [FbaPlanStatus.CREATED]: 1,
  [FbaPlanStatus.PACKING]: 1,
  [FbaPlanStatus.PACKED]: 2,
  [FbaPlanStatus.PLACED]: 3,
  [FbaPlanStatus.TRANSPORTED]: 4,
  [FbaPlanStatus.DONE]: 4
}

export const isDraft = (p) => p.status === FbaPlanStatus.DRAFT
export const isPacked = (p) => p.packed === 1
/** 已接受分仓方案：装箱按亚马逊货件归组 */
export const isPlaced = (p) => [FbaPlanStatus.PLACED, FbaPlanStatus.TRANSPORTED, FbaPlanStatus.DONE].includes(p.status)
export const canDelete = (p) => (isDraft(p) && !p.runningBatch) || p.status === FbaPlanStatus.CANCELLED
export const canCancel = (p) => p.status !== FbaPlanStatus.CANCELLED && !p.runningBatch

/**
 * 当前步骤。已取消的按取消前走到的位置显示；「已建计划」选择了跳过装箱（已生成分仓方案）时停在分仓
 */
export function stepOf(p) {
  if (p.status === FbaPlanStatus.CANCELLED) {
    if (!p.inboundPlanId) return 0
    if (p.shipments?.length) return p.shipments[0].transportOptionId ? 4 : 3
    return 1
  }
  if (p.status === FbaPlanStatus.CREATED && p.placementOptions?.length) return 2
  return STEP[p.status] ?? 0
}

/** 原币金额，如 USD 12.50；没有金额时显示免费 */
export const feeText = (amount, currency) => (Number(amount) > 0 ? `${currency || ''} ${money(amount)}`.trim() : t('ecomFbaInbound.common.free'))

/** 方案是否已过期（时间为服务器时区） */
export const isExpired = (time) => !!time && new Date(String(time).replace(' ', 'T')).getTime() < Date.now()

/** 箱标纸张（v0 getLabels 的 PageType，各站点支持的不同） */
export const LABEL_PAGE_TYPES = [
  { value: 'PackageLabel_Thermal_NonPCP', label: () => t('ecomFbaInbound.label.thermalNonPcp') },
  { value: 'PackageLabel_Thermal', label: () => t('ecomFbaInbound.label.thermal') },
  { value: 'PackageLabel_Thermal_Unified', label: () => t('ecomFbaInbound.label.thermalUnified') },
  { value: 'PackageLabel_Plain_Paper', label: () => t('ecomFbaInbound.label.plain') },
  { value: 'PackageLabel_A4_2', label: () => 'A4 × 2' },
  { value: 'PackageLabel_A4_4', label: () => 'A4 × 4' },
  { value: 'PackageLabel_Letter_2', label: () => 'Letter × 2' },
  { value: 'PackageLabel_Letter_4', label: () => 'Letter × 4' },
  { value: 'PackageLabel_Letter_6', label: () => 'Letter × 6' }
]

/** 小包裹：逐箱回传运单号 */
export const isSmallParcel = (mode) => /SMALL_PARCEL/.test(mode || '')

/** 有效期提示 */
export const expireText = (time) => (!time ? t('ecomFbaInbound.common.noExpiry') : isExpired(time) ? t('ecomFbaInbound.common.expired') : t('ecomFbaInbound.common.validUntil', { time: String(time).slice(0, 16) }))
