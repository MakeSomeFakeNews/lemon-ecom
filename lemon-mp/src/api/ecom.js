import { get, post, query } from '@/utils/request'

const SILENT = { silent: true }

// ---------------------------------------------------------------- 店铺、看板（金额为本位币，增长率为百分数）

/** 当前用户可见的启用店铺（登录即可访问）：[{ id, code, name, platform, marketplace, currency }] */
export const getStoreOptions = () => get('/ecom/store/options', null, SILENT)

/** 今日 / 昨日 / 本月的销售指标与环比 */
export const getKpi = (storeId) => get('/ecom/dashboard/kpi', { storeId }, SILENT)
/** 实时销量：{ today: [{ hour, orders, sales }], yesterday, currentHour }，今日只到当前小时 */
export const getHourly = (storeId) => get('/ecom/dashboard/hourly', { storeId }, SILENT)
/** 按天趋势：params { beginDate, endDate, storeId } → [{ day, orders, sales, profit }] */
export const getTrend = (params) => get('/ecom/report/trend', params, SILENT)
/** SKU 排行：params { beginDate, endDate, storeId, by: QTY | SALES | PROFIT, limit } */
export const getTopSku = (params) => get('/ecom/dashboard/top-sku', params, SILENT)
/** 店铺排行 / 平台占比：params { beginDate, endDate } */
export const getStoreRank = (params) => get('/ecom/dashboard/store-rank', params, SILENT)
export const getPlatformShare = (params) => get('/ecom/dashboard/platform-share', params, SILENT)

// ---------------------------------------------------------------- 平台订单

/** 分页：storeId、keyword、localStatuses（逗号分隔）、overdue、sort=urgency */
export const pageOrders = (params) => get('/ecom/order', params)
/** 各处理状态的订单数 { 处理状态: 数量 }，条件同列表、不含处理状态 */
export const orderStatusCounts = (params) => get('/ecom/order/status-counts', params, SILENT)
export const getOrder = (id) => get(`/ecom/order/${id}`)
/** 操作日志（新的在前，内部备注的 action 为 NOTE） */
export const getOrderLogs = (id) => get(`/ecom/order/${id}/logs`, null, SILENT)
/** 各包裹的物流轨迹 [{ pkg, events }] */
export const getOrderTracks = (id) => get(`/ecom/order/${id}/tracks`, null, SILENT)
/** 地址校验与黑名单：{ issues: [{ error, message }], invalid, blacklistId, blacklistDesc } */
export const getOrderCheck = (id) => get(`/ecom/order/${id}/check`, null, SILENT)
/** 审核：返回未通过的订单及原因 { 平台订单号: 原因 }，通过时为空对象 */
export const auditOrder = (id) => post('/ecom/order/audit', { ids: [id] })
export const holdOrder = (id, reason) => post('/ecom/order/hold', { ids: [id], reason })
export const unholdOrder = (id) => post('/ecom/order/unhold', { ids: [id] })
export const addOrderNote = (id, content) => post(`/ecom/order/${id}/notes`, { content })
/** 重新回传发货（失败时提示原因） */
export const confirmOrderShipment = (id) => post(`/ecom/order/${id}/ship-confirm`, undefined, { timeout: 60000 })

// ---------------------------------------------------------------- 包裹

export const packageStatusCounts = () => get('/ecom/package/status-counts', null, SILENT)
/** 扫描发货：运单号或包裹号，返回包裹详情；失败原因由页面显示，不弹提示；要等平台接口返回，超时放宽 */
export const scanShip = (code) => post('/ecom/package/scan', { code }, { silent: true, timeout: 45000 })

// ---------------------------------------------------------------- 头程货件

/** 分页：storeId、status、keyword（单据号 / 货件号 / 运单号） */
export const pageInbounds = (params) => get('/ecom/inbound', params)
export const inboundStatusCounts = (params) => get('/ecom/inbound/status-counts', params, SILENT)
export const getInbound = (id) => get(`/ecom/inbound/${id}`)
/** 签收：receiveDate（yyyy-MM-dd） */
export const receiveInbound = (id, receiveDate) => post(`/ecom/inbound/${id}/receive${query({ receiveDate })}`)

// ---------------------------------------------------------------- 退货退款

/** 分页：storeId、status、keyword（单据号 / 平台订单号 / 买家） */
export const pageReturns = (params) => get('/ecom/return', params)
export const returnStatusCounts = (params) => get('/ecom/return/status-counts', params, SILENT)
export const getReturn = (id) => get(`/ecom/return/${id}`)
/** 退货入库：date（yyyy-MM-dd） */
export const receiveReturn = (id, date) => post(`/ecom/return/${id}/receive${query({ date })}`)
export const refundReturn = (id) => post(`/ecom/return/${id}/refund`)
