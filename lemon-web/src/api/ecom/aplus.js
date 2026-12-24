import request from '@/utils/request'

// ---------------------------------------------------------------- 亚马逊 A+ 页面 /ecom/aplus

/** 分页：storeId、status、keyword（名称 / ASIN） */
export const pageAplus = (params) => request.get('/ecom/aplus', { params })
/** 详情：document（contentDocument）、asinList、images [{ uploadId, url, name, width, height }] */
export const getAplus = (id) => request.get(`/ecom/aplus/${id}`, { timeout: 120000 })
/** 保存到本地：{ storeId, name, locale, document, asins, remark } */
export const addAplus = (data) => request.post('/ecom/aplus', data)
export const updateAplus = (id, data) => request.put(`/ecom/aplus/${id}`, data)
export const deleteAplus = (id) => request.delete(`/ecom/aplus/${id}`)
/** 上传图片到亚马逊 → { uploadId, url, name, width, height } */
export const uploadAplusImage = (storeId, file) => {
  const form = new FormData()
  form.append('file', file)
  return request.post('/ecom/aplus/images', form, { params: { storeId }, timeout: 180000 })
}
/** 亚马逊校验 → [{ error, code, message }] */
export const validateAplus = (id) => request.post(`/ecom/aplus/${id}/validate`, null, { timeout: 120000 })
/** 保存到亚马逊（草稿） */
export const pushAplus = (id) => request.post(`/ecom/aplus/${id}/push`, null, { timeout: 120000 })
export const submitAplus = (id) => request.post(`/ecom/aplus/${id}/submit`, null, { timeout: 180000 })
export const suspendAplus = (id) => request.post(`/ecom/aplus/${id}/suspend`)
/** 从亚马逊同步一个店铺 → { total, created, updated, removed } */
export const syncAplus = (storeId) => request.post('/ecom/aplus/sync', null, { params: { storeId }, timeout: 600000 })
