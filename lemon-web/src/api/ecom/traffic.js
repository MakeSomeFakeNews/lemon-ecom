import request from '@/utils/request'

/**
 * 流量转化（亚马逊销售与流量报告）。条件：storeId、asin（精确）、keyword（ASIN / SKU / 标题）、beginDate、endDate（默认最近 30 天，到前天）
 */

/** 总览：{ beginDate, endDate, prevBegin, prevEnd, total, prev, change, days, missingDays, missingRates }，销售额为本位币 */
export const trafficOverview = (params) => request.get('/ecom/traffic/overview', { params })
/** ASIN 明细分页：另有 sort（TrafficSort），销售额为店铺币种 */
export const pageTraffic = (params) => request.get('/ecom/traffic', { params })
/** 按天创建报告任务：{ storeId, beginDate, endDate } → 任务数 */
export const syncTraffic = (data) => request.post('/ecom/traffic/sync', data)
