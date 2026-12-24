import { get } from '@/utils/request'

/** 今日 / 昨日 / 本月的销售指标与环比 */
export const getKpi = (storeId) => get('/ecom/dashboard/kpi', { storeId }, { silent: true })
