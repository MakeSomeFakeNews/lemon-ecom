import request from '@/utils/request'

const ids = (v) => [].concat(v).join(',')

/** 平台结算单：params { current, size, storeId, status, keyword } */
export const pageSettlement = (params) => request.get('/ecom/settlement', { params })
/** 详情（含明细 items） */
export const getSettlement = (id) => request.get(`/ecom/settlement/${id}`)
/** 导入结算报告：{ rows: [{ rowNum, data }] } → { total, imported, errors }，同一店铺 + 结算编号的行合并为一张结算单 */
export const importSettlements = (data) => request.post('/ecom/settlement/import', data)
/** 从亚马逊拉取最近 90 天的结算报告 → { listed, processed, failed, firstError } */
export const pullAmzSettlements = (storeId) => request.post(`/ecom/settlement/amazon/sync/${storeId}`, null, { timeout: 300000 })
/** 上传亚马逊结算报告文件：{ storeId, content } → 报告任务（message 为需要注意的问题） */
export const uploadAmzSettlement = ({ storeId, content }) => request.post('/ecom/settlement/amazon/upload', { storeId, content }, { timeout: 300000 })
/** 确认：佣金 / 配送费 / 退款回写订单；accountId 不为空时按净额生成收款单核销店铺客户的应收 */
export const confirmSettlement = (id, accountId) => request.post(`/ecom/settlement/${id}/confirm`, null, { params: { accountId } })
/** 已确认、没有收款单（收款单已在财务中删除，或确认时没有生成）的结算单补生成收款单 */
export const createSettlementReceipt = (id, accountId) => request.post(`/ecom/settlement/${id}/receipt`, null, { params: { accountId } })
export const deleteSettlement = (id) => request.delete(`/ecom/settlement/${ids(id)}`)
/** 不挂订单费用的分摊结果 */
export const settlementAllocations = (id) => request.get(`/ecom/settlement/${id}/allocations`)
/** 重新分摊：method 为 QTY / SALES，为空按类型默认 */
export const allocateSettlement = (id, method) => request.post(`/ecom/settlement/${id}/allocate`, null, { params: { method } })
