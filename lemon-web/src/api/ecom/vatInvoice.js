import request from '@/utils/request'

// ---------------------------------------------------------------- VAT 发票 /ecom/vat-invoice

/** 发票分页：storeId、invoiceType、uploadStatus、keyword（发票号 / 订单号 / 买家）、beginDate、endDate（开票日期） */
export const pageVatInvoice = (params) => request.get('/ecom/vat-invoice', { params })
/** 待开票订单分页：storeId、keyword、beginDate、endDate（下单日期） */
export const pageVatPending = (params) => request.get('/ecom/vat-invoice/pending', { params })
export const getVatInvoice = (id) => request.get(`/ecom/vat-invoice/${id}`)
/** 发票 PDF（Blob） */
export const vatInvoicePdf = (id) => request.get(`/ecom/vat-invoice/${id}/pdf`, { responseType: 'blob', timeout: 120000 })
/** 批量开票：{ orderIds, upload } → { 订单号: 失败原因 } */
export const generateVatInvoice = (data) => request.post('/ecom/vat-invoice/generate', data, { timeout: 180000 })
/** 开贷项发票：{ invoiceId, returnId, amount, reason, transactionId } → ID */
export const creditVatInvoice = (data) => request.post('/ecom/vat-invoice/credit', data)
export const saveVatTransaction = (id, transactionId) => request.put(`/ecom/vat-invoice/${id}/transaction`, { transactionId })
/** 排队上传到亚马逊 → { 发票号: 不能上传的原因 } */
export const uploadVatInvoice = (ids) => request.post('/ecom/vat-invoice/upload', ids)

export const listVatProfiles = () => request.get('/ecom/vat-invoice/profiles')
export const addVatProfile = (data) => request.post('/ecom/vat-invoice/profiles', data)
export const updateVatProfile = (id, data) => request.put(`/ecom/vat-invoice/profiles/${id}`, data)
export const deleteVatProfile = (id) => request.delete(`/ecom/vat-invoice/profiles/${id}`)
