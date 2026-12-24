import request from '@/utils/request'

// ---------------------------------------------------------------- 亚马逊透明计划 /ecom/transparency

/** SKU 分页：storeId、keyword、lowOnly（只看余量不足）；返回 availableQty、usedQty、voidQty */
export const pageTransparency = (params) => request.get('/ecom/transparency', { params })
/** 登记 / 修改：{ listingId, gtin, warnQty, status, remark } */
export const addTransparency = (data) => request.post('/ecom/transparency', data)
export const updateTransparency = (id, data) => request.put(`/ecom/transparency/${id}`, data)
export const deleteTransparency = (id) => request.delete(`/ecom/transparency/${id}`)
/** 导入：{ skuId, fileName, codes } → { imported, duplicated, invalid, samples } */
export const importTransparencyCodes = (data) => request.post('/ecom/transparency/import', data, { timeout: 180000 })
/** 分配：{ skuId, qty, remark } → { batchId, sellerSku, asin, title, printCount, codes } */
export const allocateTransparency = (data) => request.post('/ecom/transparency/allocate', data)
export const transparencyBatches = (id) => request.get(`/ecom/transparency/${id}/batches`)
/** 补打原批次的码，返回同 allocate */
export const reprintTransparency = (batchId) => request.post(`/ecom/transparency/batches/${batchId}/reprint`)
/** 作废 → 作废的数量 */
export const voidTransparencyCodes = (codes) => request.post('/ecom/transparency/void', { codes })
