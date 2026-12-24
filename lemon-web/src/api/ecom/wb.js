import request from '@/utils/request'

/**
 * 野莓 Wildberries /ecom/wb：FBS 供货单（数据直接取自平台）、销售报告拉取
 */
/** 未交付和最近 14 天交付的供货单：[{ id, name, done, cargoType, crossBorder, createdTime, closedTime, scanTime, rejectReason }] */
export const listWbSupplies = (storeId) => request.get('/ecom/wb/supply', { params: { storeId }, timeout: 120000 })
/** 供货单中的装配任务：[{ taskId, orderId, orderNo, sellerSku, title, problem }] */
export const wbSupplyOrders = (storeId, supplyId) => request.get(`/ecom/wb/supply/${supplyId}/orders`, { params: { storeId }, timeout: 120000 })
/** 订单贴纸 PDF（Blob） */
export const wbSupplyStickers = (storeId, supplyId) =>
  request.get(`/ecom/wb/supply/${supplyId}/stickers`, { params: { storeId }, responseType: 'blob', timeout: 120000 })
/** 供货单二维码 PDF（Blob），交付后才有 */
export const wbSupplyBarcode = (storeId, supplyId) =>
  request.get(`/ecom/wb/supply/${supplyId}/barcode`, { params: { storeId }, responseType: 'blob', timeout: 120000 })
/** 交付供货单 */
export const deliverWbSupply = (storeId, supplyId) => request.post('/ecom/wb/supply/deliver', { storeId, supplyId }, { timeout: 120000 })
/** 拉取还没有导入的每周销售报告（平台每分钟只能取一份，一次最多 2 份）：{ processed, failed, remaining, firstError, notes } */
export const pullWbSettlements = (storeId) => request.post(`/ecom/wb/settlement/sync/${storeId}`, null, { timeout: 400000 })
