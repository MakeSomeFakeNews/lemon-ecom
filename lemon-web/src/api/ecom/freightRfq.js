import request from '@/utils/request'

const ids = (v) => [].concat(v).join(',')

/** 头程询价单：status（FreightRfqStatus）、destCountry、keyword（询价单号 / 目的仓 / 物流商） */
export const pageFreightRfq = (params) => request.get('/ecom/freight-rfq', { params })
export const freightRfqStatusCounts = (params) => request.get('/ecom/freight-rfq/status-counts', { params })
/** 详情含 suppliers、quotes（已折算本位币，按总价从低到高） */
export const getFreightRfq = (id) => request.get(`/ecom/freight-rfq/${id}`)
/** 由头程货件 / 发货计划带出：{ inboundId } 或 { planId } */
export const freightRfqPrefill = (params) => request.get('/ecom/freight-rfq/prefill', { params })
export const addFreightRfq = (data) => request.post('/ecom/freight-rfq', data)
export const updateFreightRfq = (id, data) => request.put(`/ecom/freight-rfq/${id}`, data)
export const deleteFreightRfq = (id) => request.delete(`/ecom/freight-rfq/${ids(id)}`)
export const cancelFreightRfq = (id) => request.post(`/ecom/freight-rfq/${id}/cancel`)
/** 发出询价：返回各物流商的报价链接 [{ supplierName, quoteToken, expireTime }]，令牌只返回这一次 */
export const inviteFreightRfq = (id) => request.post(`/ecom/freight-rfq/${id}/invite`)
export const addFreightRfqSuppliers = (id, supplierIds) => request.post(`/ecom/freight-rfq/${id}/suppliers`, { supplierIds })
/** 重新生成报价链接（原链接失效） */
export const renewFreightLink = (id, rfqSupplierId) => request.post(`/ecom/freight-rfq/${id}/suppliers/${rfqSupplierId}/link`)
export const revokeFreightLink = (id, rfqSupplierId) => request.delete(`/ecom/freight-rfq/${id}/suppliers/${rfqSupplierId}/link`)
export const changeFreightDeadline = (id, deadline) => request.put(`/ecom/freight-rfq/${id}/deadline`, { deadline })
/** 内部代录：整体替换该物流商的报价 */
export const saveFreightQuotes = (id, rfqSupplierId, quotes) => request.put(`/ecom/freight-rfq/${id}/suppliers/${rfqSupplierId}/quotes`, { quotes })
export const awardFreightQuote = (id, quoteId) => request.post(`/ecom/freight-rfq/${id}/award`, { quoteId })
export const unawardFreightQuote = (id) => request.post(`/ecom/freight-rfq/${id}/unaward`)
/** 写回头程货件：{ inboundId?, channelId? } */
export const applyFreightQuote = (id, data) => request.post(`/ecom/freight-rfq/${id}/apply`, data)
/** 历史报价：destCountry、supplierId、transportMode、excludeRfqId */
export const freightQuoteHistory = (params) => request.get('/ecom/freight-rfq/history', { params })
/** 可以报价的币种（启用且有汇率） */
export const freightQuoteCurrencies = () => request.get('/ecom/freight-rfq/currencies')
