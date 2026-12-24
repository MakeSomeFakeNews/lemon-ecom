import request from '@/utils/request'

const ids = (v) => [].concat(v).join(',')

// ---------------------------------------------------------------- 亚马逊消息通知 /ecom/amz-notify

export const listNotifyChannels = () => request.get('/ecom/amz-notify/channels')
/** 新增 / 修改店铺的队列：{ storeId, queueArn, region, endpointUrl, accessKeyId, secretAccessKey, status, remark }，密钥留空不修改 */
export const saveNotifyChannel = (data) => request.post('/ecom/amz-notify/channels', data)
export const deleteNotifyChannel = (id) => request.delete(`/ecom/amz-notify/channels/${id}`)
/** 测试队列连接 → 大约的消息数 */
export const testNotifyChannel = (id) => request.post(`/ecom/amz-notify/channels/${id}/test`)
/** 立即收取并处理 → { received, done, failed, waiting } */
export const pollNotifyChannel = (id) => request.post(`/ecom/amz-notify/channels/${id}/poll`, null, { timeout: 180000 })
/** 各类型的订阅情况：[{ type, subscribed, eventBridge, subscriptionId, destinationId }] */
export const listSubscriptions = (id) => request.get(`/ecom/amz-notify/channels/${id}/subscriptions`)
export const subscribeNotification = (id, type) => request.post(`/ecom/amz-notify/channels/${id}/subscriptions/${type}`)
export const unsubscribeNotification = (id, type) => request.delete(`/ecom/amz-notify/channels/${id}/subscriptions/${type}`)
export const refreshSubscriptions = (id) => request.post(`/ecom/amz-notify/channels/${id}/subscriptions/refresh`)

/** 通知日志分页：storeId、notificationType、status、keyword（订单号 / ASIN / SKU / 报告 ID / 通知 ID）、beginDate、endDate */
export const pageNotifyLog = (params) => request.get('/ecom/amz-notify/logs', { params })
export const getNotifyLog = (id) => request.get(`/ecom/amz-notify/logs/${id}`)
export const retryNotifyLog = (id) => request.post(`/ecom/amz-notify/logs/${ids(id)}/retry`, null, { timeout: 180000 })
