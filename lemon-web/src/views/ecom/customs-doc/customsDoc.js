import { CustomsStatus } from '@/constants/enums'

/** 报关单据按状态可做的操作（与后端 EcomCustomsDocService 的校验一致） */
export const isDraft = (d) => d.status === CustomsStatus.DRAFT
export const isDeclared = (d) => d.status === CustomsStatus.DECLARED
export const canCancel = (d) => isDraft(d) || isDeclared(d)
export const canDelete = (d) => isDraft(d) || d.status === CustomsStatus.CANCELLED

/** 表头字段（草稿可修改） */
export const HEADER_FIELDS = ['shipperName', 'shipperCode', 'consigneeName', 'consigneeAddress', 'exportPort', 'broker', 'tradeMode', 'dealTerm', 'transportMode', 'transportNo',
  'packageType', 'contractNo', 'remark']
export const pickHeader = (f) => Object.fromEntries(HEADER_FIELDS.map((k) => [k, f[k] || null]))
export const emptyHeader = () => Object.fromEntries(HEADER_FIELDS.map((k) => [k, undefined]))
