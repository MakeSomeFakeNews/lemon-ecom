import dayjs from 'dayjs'
import { t } from '@/locales'

/** 亚马逊的流量数据约延迟 2 天：默认查询、同步到前天 */
const DELAY_DAYS = 2
const day = (n) => dayjs().subtract(n, 'day')

/** 到前天为止的最近 n 天 */
export const recentDays = (n) => [day(DELAY_DAYS + n - 1).format('YYYY-MM-DD'), day(DELAY_DAYS).format('YYYY-MM-DD')]

export const trafficPresets = () =>
  [7, 14, 30, 60, 90].map((n) => ({ label: t('ecomAnalytics.common.lastNDays', { n }), value: [day(DELAY_DAYS + n - 1), day(DELAY_DAYS)] }))
