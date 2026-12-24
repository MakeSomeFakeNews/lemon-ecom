import request from '@/utils/request'

const ids = (v) => [].concat(v).join(',')

/** 物料报关信息：keyword（物料编码 / 名称 / 品名）、hsCode（前缀） */
export const pageCustomsInfo = (params) => request.get('/ecom/customs-info', { params })
export const getCustomsInfo = (id) => request.get(`/ecom/customs-info/${id}`)
export const addCustomsInfo = (data) => request.post('/ecom/customs-info', data)
export const updateCustomsInfo = (id, data) => request.put(`/ecom/customs-info/${id}`, data)
export const deleteCustomsInfo = (id) => request.delete(`/ecom/customs-info/${ids(id)}`)
/** Excel 导入：{ rows: [{ rowNum, data }] }，按物料编码新增或更新，空单元格保留原值 */
export const importCustomsInfo = (data) => request.post('/ecom/customs-info/import', data, { timeout: 60000 })

/** 报关单据：status（CustomsStatus）、destCountry、keyword（单据号 / 报关单号 / 货件号） */
export const pageCustomsDoc = (params) => request.get('/ecom/customs-doc', { params })
export const customsDocStatusCounts = (params) => request.get('/ecom/customs-doc/status-counts', { params })
/** 详情含 inbounds、items（合并后的商品行）、details（物料明细）、boxes（装箱明细） */
export const getCustomsDoc = (id) => request.get(`/ecom/customs-doc/${id}`)
/** 由头程货件汇总预览：{ inboundIds, destCountry?, currency? } → { items, missing: [{ materialCode, materialName, fields }], warnings, … } */
export const previewCustomsDoc = (data) => request.post('/ecom/customs-doc/preview', data)
/** 生成草稿：{ inboundIds, destCountry, currency, header }，返回 ID */
export const addCustomsDoc = (data) => request.post('/ecom/customs-doc', data)
/** 修改表头（草稿） */
export const updateCustomsDoc = (id, header) => request.put(`/ecom/customs-doc/${id}`, header)
/** 草稿按当前资料重新取数 */
export const rebuildCustomsDoc = (id) => request.post(`/ecom/customs-doc/${id}/rebuild`)
/** 登记申报：{ declareDate, declarationNo? } */
export const declareCustomsDoc = (id, data) => request.post(`/ecom/customs-doc/${id}/declare`, data)
/** 登记放行：{ releaseDate, declarationNo } */
export const releaseCustomsDoc = (id, data) => request.post(`/ecom/customs-doc/${id}/release`, data)
export const withdrawCustomsDoc = (id) => request.post(`/ecom/customs-doc/${id}/withdraw`)
export const cancelCustomsDoc = (id) => request.post(`/ecom/customs-doc/${id}/cancel`)
export const deleteCustomsDoc = (id) => request.delete(`/ecom/customs-doc/${ids(id)}`)
/** 出口退税测算：{ beginDate, endDate }（申报日期）→ 每张单据一行，lines 为物料 */
export const customsRefund = (params) => request.get('/ecom/customs-doc/refund', { params })
