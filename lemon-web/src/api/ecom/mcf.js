import request from '@/utils/request'

// ---------------------------------------------------------------- 亚马逊多渠道配送 /ecom/mcf

/** 配送单分页：amzStoreId、storeId、status、keyword（配送单号 / 包裹号 / 订单号 / 运单号） */
export const pageMcf = (params) => request.get('/ecom/mcf', { params })
/** 各状态数量：{ 状态: 数量 } */
export const mcfStatusCounts = (params) => request.get('/ecom/mcf/status-counts', { params })
export const getMcf = (id) => request.get(`/ecom/mcf/${id}`)
/** 可用于配送的亚马逊店铺 */
export const mcfStores = () => request.get('/ecom/mcf/stores')
/** 若干包裹的配送状态 */
export const mcfByPackages = (ids) => request.get('/ecom/mcf/by-packages', { params: { ids: ids.join(',') } })
/** 配送计划（SKU 对应）：source = { packageId | orderId, amzStoreId, skus, blankBox, blockAmzl } */
export const planMcf = (source) => request.post('/ecom/mcf/plan', source)
/** 各时效的预估费用与送达时间（不产生费用） */
export const previewMcf = (source) => request.post('/ecom/mcf/preview', source)
/** 提交配送（产生真实费用）：{ source, speed, confirmedFee, comment, remark } → 配送单 ID */
export const createMcf = (data) => request.post('/ecom/mcf', data)
/** 同步状态 → { 配送单号: 失败原因 } */
export const syncMcf = (ids) => request.post('/ecom/mcf/sync', ids)
export const cancelMcf = (id) => request.post(`/ecom/mcf/${id}/cancel`)
/** 处理部分配送：ship=true 按整单发货，false 结束配送单 */
export const resolveMcf = (id, ship) => request.post(`/ecom/mcf/${id}/resolve`, null, { params: { ship } })
