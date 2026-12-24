import request from '@/utils/request'

const ids = (v) => [].concat(v).join(',')
const URL = '/ecom/fba/inbound-plan'

/**
 * FBA 入库计划 /ecom/fba/inbound-plan。提交到亚马逊的操作都是异步的：接口立即返回最新详情（FbaPlanDetail），
 * running 为 true 时定时调用 refreshFbaPlan 直到处理完成
 */
export const pageFbaPlan = (params) => request.get(URL, { params })
export const fbaPlanStatusCounts = (params) => request.get(`${URL}/status-counts`, { params })
export const getFbaPlan = (id) => request.get(`${URL}/${id}`)
/** 新增草稿：{ planName, storeId, shipFromId, fromWarehouseId, toWarehouseId, remark, items: [{ listingId, qty, prepOwner, labelOwner, expiration, lotCode }] } → ID */
export const addFbaPlan = (data) => request.post(URL, data)
export const updateFbaPlan = (id, data) => request.put(`${URL}/${id}`, data)
export const deleteFbaPlan = (id) => request.delete(`${URL}/${ids(id)}`)
/** 由已确认的发货计划 / 头程货件草稿生成草稿，返回 ID */
export const fbaPlanFromShipmentPlan = (id) => request.post(`${URL}/from-shipment-plan/${id}`)
export const fbaPlanFromInbound = (id) => request.post(`${URL}/from-inbound/${id}`)

/** 查询进行中的操作的结果，返回最新详情 */
export const refreshFbaPlan = (id) => request.post(`${URL}/${id}/refresh`)
/** 查询备货要求并更新负责方 */
export const queryFbaPrep = (id) => request.post(`${URL}/${id}/prep/query`)
/** 设置备货分类：[{ sellerSku, category, types }] */
export const setFbaPrep = (id, items) => request.post(`${URL}/${id}/prep`, { items })
export const submitFbaPlan = (id) => request.post(`${URL}/${id}/submit`)
export const generateFbaPacking = (id) => request.post(`${URL}/${id}/packing/generate`)
/** 确认方案：amount 为用户确认的费用，与方案不一致时后端拒绝 */
export const confirmFbaPacking = (id, optionId, amount) => request.post(`${URL}/${id}/packing/confirm`, { optionId, amount })
/** 保存一个装箱组 / 货件的箱子 */
export const saveFbaBoxes = (id, groupId, boxes) => request.put(`${URL}/${id}/boxes`, { groupId, boxes })
export const submitFbaPacking = (id) => request.post(`${URL}/${id}/packing/submit`)
export const generateFbaPlacement = (id) => request.post(`${URL}/${id}/placement/generate`)
export const confirmFbaPlacement = (id, optionId, amount) => request.post(`${URL}/${id}/placement/confirm`, { optionId, amount })
export const generateFbaTransport = (id, readyDate) => request.post(`${URL}/${id}/transport/generate`, { readyDate })
/** 查询送仓时间窗：shipmentIds 为空时全部货件 */
export const generateFbaWindows = (id, shipmentIds) => request.post(`${URL}/${id}/window/generate`, { shipmentIds })
/** 确认送仓时间窗：[{ shipmentId, optionId }] */
export const confirmFbaWindows = (id, selections) => request.post(`${URL}/${id}/window/confirm`, { selections })
/** 确认运输：[{ shipmentId, optionId }]，全部货件一次确认 */
export const confirmFbaTransport = (id, selections, amount) => request.post(`${URL}/${id}/transport/confirm`, { selections, amount })
/** 回传运单号：{ shipmentId, trackingNo, billOfLading, boxes: [{ boxNo, trackingNo }] } */
export const updateFbaTracking = (id, data) => request.post(`${URL}/${id}/tracking`, data)
/** 同步货件状态与接收数量 */
export const syncFbaReceipts = (id) => request.post(`${URL}/${id}/receipts`)
/** 与亚马逊核对，按实际状态推进 */
export const reconcileFbaPlan = (id) => request.post(`${URL}/${id}/reconcile`)
/** 生成 / 关联头程货件：links 为 [{ shipmentId, inboundId }]，其余货件自动生成 */
export const generateFbaInbounds = (id, links) => request.post(`${URL}/${id}/inbounds`, { links })
export const cancelFbaPlan = (id) => request.post(`${URL}/${id}/cancel`)
/** 箱标 PDF 的下载地址 */
export const fbaBoxLabels = (id, params) => request.get(`${URL}/${id}/labels`, { params })

/** 发货地址 */
export const listFbaShipFrom = () => request.get('/ecom/fba/ship-from')
export const addFbaShipFrom = (data) => request.post('/ecom/fba/ship-from', data)
export const updateFbaShipFrom = (id, data) => request.put(`/ecom/fba/ship-from/${id}`, data)
export const deleteFbaShipFrom = (id) => request.delete(`/ecom/fba/ship-from/${id}`)
