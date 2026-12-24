<template>
  <view class="dt">
    <view class="dt__top">
      <view class="dt__periods">
        <l-segmented v-model="period" :options="periodOptions" />
      </view>
      <StoreFilter v-model="storeId" @change="loadAll" />
    </view>

    <l-skeleton v-if="!loaded" />
    <l-empty v-else-if="!kpi" icon="chart-no-axes-combined" :text="t('ecom.data.loadFailed')">
      <button class="l-btn l-btn--ghost dt__retry" @click="loadAll">{{ t('ecom.data.retry') }}</button>
    </l-empty>
    <template v-else>
      <!-- 关键指标：销售额最大，其余四项带环比 -->
      <l-card>
        <view class="dt__label">{{ t('ecom.kpi.sales') }}</view>
        <view class="dt__sales">{{ baseMoney(kpi.current.sales, true) }}</view>
        <view class="dt__compare">
          <view v-for="c in compares" :key="c.key" class="dt__cmp">
            <text>{{ c.label }}</text>
            <text class="dt__rate" :class="'dt__rate--' + c.tone">{{ c.text }}</text>
          </view>
        </view>
        <view class="dt__metrics">
          <view v-for="m in metrics" :key="m.key" class="dt__metric">
            <view class="dt__metric-label">{{ m.label }}</view>
            <view class="dt__metric-value" :class="{ 'dt__metric-value--neg': m.negative }">{{ m.value }}</view>
            <view class="dt__rate dt__rate--small" :class="'dt__rate--' + m.tone">{{ m.rate }}</view>
          </view>
        </view>
      </l-card>

      <!-- 实时销量：今日每小时与昨日对比 -->
      <l-card :title="t('ecom.data.hourly')">
        <template #extra>
          <view class="dt__switch">
            <text v-for="m in HOUR_METRICS" :key="m" class="dt__switch-item" :class="{ 'dt__switch-item--active': m === hourMetric }" @click="hourMetric = m">{{ t('ecom.kpi.' + m) }}</text>
          </view>
        </template>
        <view class="dt__legend">
          <view class="dt__legend-item"><view class="dt__dot" /><text>{{ t('ecom.kpi.TODAY') }}</text><text class="dt__legend-value">{{ hourSummary.today }}</text></view>
          <view class="dt__legend-item"><view class="dt__dot dt__dot--dim" /><text>{{ t('ecom.data.sameTimeYesterday') }}</text><text class="dt__legend-value">{{ hourSummary.yesterday }}</text></view>
        </view>
        <l-bars :data="hourBars" :height="220" :hint="t('ecom.data.tapHint')" />
      </l-card>

      <!-- 趋势与排行：共用一个区间 -->
      <view class="dt__section">
        <view class="dt__section-title">{{ t('ecom.data.trendAndRank') }}</view>
        <view class="dt__section-range">{{ range.beginDate.slice(5) }} ~ {{ range.endDate.slice(5) }}</view>
      </view>
      <l-segmented v-model="rangeKey" :options="rangeOptions" @change="loadRange" />

      <l-card :title="t('ecom.data.trend')">
        <template #extra>
          <view class="dt__switch">
            <text v-for="m in TREND_METRICS" :key="m" class="dt__switch-item" :class="{ 'dt__switch-item--active': m === trendMetric }" @click="trendMetric = m">{{ t('ecom.kpi.' + m) }}</text>
          </view>
        </template>
        <view class="dt__total">{{ trendTotal }}</view>
        <l-bars :data="trendBars" :height="220" :hint="t('ecom.data.tapHint')" />
      </l-card>

      <l-card v-if="canRank" :title="t('ecom.data.rank')">
        <template #extra><text v-if="storeId && rankTab !== 'sku'">{{ t('ecom.data.allStoresNote') }}</text></template>
        <view class="dt__tabs">
          <view v-for="r in rankTabs" :key="r.value" class="dt__tab" :class="{ 'dt__tab--active': r.value === rankTab }" @click="rankTab = r.value">{{ r.label }}</view>
        </view>
        <view v-if="rankTab === 'sku'" class="dt__by">
          <text>{{ t('ecom.data.sortBy') }}</text>
          <text v-for="b in SKU_BY" :key="b" class="dt__switch-item" :class="{ 'dt__switch-item--active': b === skuBy }" @click="changeSkuBy(b)">{{ t('ecom.data.by.' + b) }}</text>
        </view>
        <view v-if="!ranks.length" class="dt__none">{{ rankLoading ? t('common.loading') : t('ecom.data.noSales') }}</view>
        <view v-for="(r, i) in ranks" :key="r.key" class="dt__rank">
          <text class="dt__no" :class="{ 'dt__no--top': i < 3 }">{{ i + 1 }}</text>
          <view class="dt__rank-main">
            <view class="dt__rank-line">
              <text class="dt__rank-name">{{ r.name }}</text>
              <text class="dt__rank-value">{{ r.value }}</text>
            </view>
            <view class="dt__track"><view class="dt__fill" :style="{ width: r.width }" /></view>
            <view class="dt__rank-line dt__rank-sub">
              <text class="dt__rank-desc">{{ r.desc }}</text>
              <text :class="{ 'dt__neg': r.negative }">{{ r.sub }}</text>
            </view>
          </view>
        </view>
      </l-card>
      <view class="dt__note">{{ t('ecom.data.currencyNote') }}</view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { getHourly, getKpi, getPlatformShare, getStoreRank, getTopSku, getTrend } from '@/api/ecom'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { hasPerm } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { qty, today } from '@/utils/format'
import StoreFilter from '../components/StoreFilter.vue'
import { baseMoney, isBlank, percent } from '../ecom'

/**
 * 经营数据：关键指标、实时销量按所选店铺；趋势与排行共用区间（近 7 / 30 天、本月）。
 * 店铺排行、平台占比统计全部店铺（与 Web 端看板一致）；排行需要利润分析权限 ecom:report:list
 */
const { t } = useI18n()
useTitle('ecom.entry.data')
const dict = useDict('ecom_platform')

const HOUR_METRICS = ['sales', 'orders']
const TREND_METRICS = ['sales', 'orders', 'profit']
const SKU_BY = ['SALES', 'QTY', 'PROFIT']
const RANK_LIMIT = 10

const storeId = ref(0)
const loaded = ref(false)
const kpis = ref([])
const hourly = ref({ today: [], yesterday: [] })
const trend = ref([])
const skuRows = ref([])
const storeRows = ref([])
const platformRows = ref([])
const rankLoading = ref(false)

const period = ref('TODAY')
const hourMetric = ref('sales')
const trendMetric = ref('sales')
const rangeKey = ref('7')
const rankTab = ref('store')
const skuBy = ref('SALES')
const canRank = computed(() => hasPerm('ecom:report:list'))

const periodOptions = computed(() => ['TODAY', 'YESTERDAY', 'MONTH'].map((k) => ({ value: k, label: t('ecom.kpi.' + k) })))
const rangeOptions = computed(() => ['7', '30', 'month'].map((k) => ({ value: k, label: t('ecom.data.range.' + k) })))
const rankTabs = computed(() => ['store', 'sku', 'platform'].map((k) => ({ value: k, label: t('ecom.data.rankTab.' + k) })))
const range = computed(() => {
  const endDate = today()
  return { beginDate: rangeKey.value === 'month' ? endDate.slice(0, 8) + '01' : today(1 - Number(rangeKey.value)), endDate }
})

// ---------------------------------------------------------------- 关键指标
const kpi = computed(() => kpis.value.find((k) => k.key === period.value))
const toneOf = (v) => (isBlank(v) || Number(v) === 0 ? 'none' : Number(v) > 0 ? 'up' : 'down')
const rateText = (v) => (isBlank(v) ? '-' : (Number(v) > 0 ? '+' : '') + percent(v))
const compares = computed(() => [
  { key: 'mom', label: t('ecom.kpi.vs.' + period.value), text: rateText(kpi.value.mom?.sales), tone: toneOf(kpi.value.mom?.sales) },
  { key: 'yoy', label: t('ecom.data.yoy'), text: rateText(kpi.value.yoy?.sales), tone: toneOf(kpi.value.yoy?.sales) }
])
const metrics = computed(() =>
  ['orders', 'units', 'avgOrder', 'profit']
    .filter((key) => !isBlank(kpi.value.current[key]))
    .map((key) => {
      const v = kpi.value.current[key]
      const rate = kpi.value.mom?.[key]
      return { key, label: t('ecom.kpi.' + key), value: key === 'orders' || key === 'units' ? qty(v) : baseMoney(v, true), negative: Number(v) < 0, rate: rateText(rate), tone: toneOf(rate) }
    })
)

// ---------------------------------------------------------------- 图表
const valueText = (metric, v) => (metric === 'orders' ? t('ecom.data.orderCount', { n: qty(v || 0) }) : baseMoney(v || 0))
const sumOf = (list, metric) => list.reduce((sum, x) => sum + (Number(x[metric]) || 0), 0)
const hourBars = computed(() => {
  const { today: now = [], yesterday = [] } = hourly.value
  const m = hourMetric.value
  return yesterday.map((y, i) => ({
    label: String(i).padStart(2, '0') + ':00',
    value: now[i]?.[m] || 0,
    compare: y[m] || 0,
    tip: t('ecom.data.hourTip', { hour: String(i).padStart(2, '0') + ':00', today: now[i] ? valueText(m, now[i][m]) : '-', yesterday: valueText(m, y[m]) })
  }))
})
const hourSummary = computed(() => {
  const now = hourly.value.today || []
  const m = hourMetric.value
  // 当前小时还没结束，昨日只算到同一小时
  return { today: valueText(m, sumOf(now, m)), yesterday: valueText(m, sumOf((hourly.value.yesterday || []).slice(0, now.length), m)) }
})
const trendBars = computed(() =>
  trend.value.map((d) => ({
    label: d.day.slice(5),
    value: Number(d[trendMetric.value]) || 0,
    tip: [d.day.slice(5), valueText('sales', d.sales), valueText('orders', d.orders), isBlank(d.profit) ? '' : `${t('ecom.kpi.profit')} ${baseMoney(d.profit)}`].filter(Boolean).join(' · ')
  }))
)
const trendTotal = computed(() => valueText(trendMetric.value, sumOf(trend.value, trendMetric.value)))

// ---------------------------------------------------------------- 排行
const withWidth = (rows, key) => {
  const max = Math.max(1, ...rows.map((r) => Number(r[key]) || 0))
  return (r) => Math.max(0, ((Number(r[key]) || 0) / max) * 100) + '%'
}
const profitText = (r) => (isBlank(r.profit) ? '' : `${t('ecom.data.profit')} ${baseMoney(r.profit, true)}${isBlank(r.margin) ? '' : ' · ' + percent(r.margin)}`)
const ranks = computed(() => {
  if (rankTab.value === 'sku') {
    const key = { SALES: 'sales', QTY: 'qty', PROFIT: 'profit' }[skuBy.value]
    const width = withWidth(skuRows.value, key)
    return skuRows.value.map((r) => ({
      key: `${r.storeId}|${r.sellerSku}`,
      name: r.title || r.sellerSku,
      // 主数字跟随排序指标，与条形长度一致
      value: key === 'qty' ? t('ecom.data.pieces', { n: qty(r.qty) }) : baseMoney(r[key], true),
      width: width(r),
      desc: `${r.sellerSku} · ${key === 'qty' ? baseMoney(r.sales, true) : t('ecom.data.pieces', { n: qty(r.qty) })}`,
      sub: key === 'profit' ? `${t('ecom.kpi.sales')} ${baseMoney(r.sales, true)}${isBlank(r.margin) ? '' : ' · ' + percent(r.margin)}` : profitText(r),
      negative: Number(r.profit) < 0
    }))
  }
  const isStore = rankTab.value === 'store'
  const rows = isStore ? storeRows.value.slice(0, RANK_LIMIT) : platformRows.value
  const width = withWidth(rows, isStore ? 'sales' : 'percent')
  return rows.map((r) => ({
    key: isStore ? r.storeId : r.platform,
    name: isStore ? r.storeName : dictText(dict.ecom_platform, r.platform),
    value: isStore ? baseMoney(r.sales, true) : percent(r.percent),
    width: isStore ? width(r) : Math.max(0, Number(r.percent) || 0) + '%',
    desc: (isStore ? '' : baseMoney(r.sales, true) + ' · ') + t('ecom.data.orderCount', { n: r.orders }),
    sub: profitText(r),
    negative: Number(r.profit) < 0
  }))
})

// ---------------------------------------------------------------- 加载
/** 切换店铺、区间、排序时只采用最后一次请求的结果 */
const seq = { realtime: 0, range: 0, sku: 0 }

async function loadRealtime() {
  const n = ++seq.realtime
  const id = storeId.value || undefined
  const [k, h] = await Promise.all([getKpi(id).catch(() => []), getHourly(id).catch(() => null)])
  if (n !== seq.realtime) return
  kpis.value = k || []
  hourly.value = h || { today: [], yesterday: [] }
}

async function loadSku() {
  if (!canRank.value) return
  const n = ++seq.sku
  const rows = await getTopSku({ ...range.value, storeId: storeId.value || undefined, by: skuBy.value, limit: RANK_LIMIT }).catch(() => [])
  if (n === seq.sku) skuRows.value = rows || []
}

async function loadRange() {
  const n = ++seq.range
  const params = { ...range.value }
  rankLoading.value = true
  const [tr, st, pf] = await Promise.all([
    getTrend({ ...params, storeId: storeId.value || undefined }).catch(() => []),
    canRank.value ? getStoreRank(params).catch(() => []) : [],
    canRank.value ? getPlatformShare(params).catch(() => []) : [],
    loadSku()
  ])
  if (n !== seq.range) return
  trend.value = tr || []
  storeRows.value = (st || []).filter((r) => Number(r.orders) > 0)
  platformRows.value = (pf || []).filter((r) => Number(r.sales) > 0)
  rankLoading.value = false
}

function changeSkuBy(by) {
  skuBy.value = by
  loadSku()
}

async function loadAll() {
  await Promise.all([loadRealtime(), loadRange()])
  loaded.value = true
}

onLoad(async () => {
  if (await ensureLogin()) loadAll()
})
onPullDownRefresh(() => loadAll().finally(() => uni.stopPullDownRefresh()))
</script>

<style lang="scss">
.dt {
  padding-bottom: 40rpx;
  &__top {
    display: flex;
    align-items: center;
    padding: 20rpx 24rpx 0 0;
  }
  &__periods {
    flex: 1;
    min-width: 0;
    margin-top: -20rpx;
  }
  &__retry {
    padding: 0 60rpx;
  }
  &__label {
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__sales {
    margin-top: 4rpx;
    font-size: 72rpx;
    font-weight: 700;
    line-height: 1.2;
    font-family: $l-num;
  }
  &__compare {
    display: flex;
    flex-wrap: wrap;
    gap: 4rpx 32rpx;
    margin-top: 8rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__rate {
    margin-left: 10rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text-3;
    &--up {
      color: $l-success;
    }
    &--down {
      color: $l-danger;
    }
    &--small {
      margin: 2rpx 0 0;
      font-size: 24rpx;
    }
  }
  &__metrics {
    display: flex;
    flex-wrap: wrap;
    gap: 28rpx 0;
    margin-top: 28rpx;
    padding-top: 28rpx;
    border-top: 1rpx solid $l-border;
  }
  &__metric {
    width: 50%;
  }
  &__metric-label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__metric-value {
    margin-top: 2rpx;
    font-size: 38rpx;
    font-weight: 600;
    font-family: $l-num;
    &--neg {
      color: $l-danger;
    }
  }
  &__switch,
  &__by {
    display: flex;
    align-items: center;
    gap: 8rpx;
  }
  &__by {
    margin-bottom: 12rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__switch-item {
    padding: 0 18rpx;
    border-radius: $l-radius-s;
    font-size: 24rpx;
    line-height: 52rpx;
    color: $l-text-2;
    &--active {
      font-weight: 600;
      color: $l-primary;
      background: $l-primary-soft;
    }
  }
  &__legend {
    display: flex;
    flex-wrap: wrap;
    gap: 8rpx 32rpx;
    margin-bottom: 24rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__legend-item {
    display: flex;
    align-items: center;
  }
  &__legend-value {
    margin-left: 10rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text;
  }
  &__dot {
    width: 16rpx;
    height: 16rpx;
    margin-right: 10rpx;
    border-radius: 4rpx;
    background: $l-primary;
    &--dim {
      background: #cfdcf0;
    }
  }
  &__section {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    padding: 24rpx 32rpx 0;
  }
  &__section-title {
    font-size: 32rpx;
    font-weight: 600;
  }
  &__section-range {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__total {
    margin: -4rpx 0 20rpx;
    font-size: 40rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__tabs {
    display: flex;
    gap: 40rpx;
    margin-bottom: 20rpx;
    border-bottom: 1rpx solid $l-border;
  }
  &__tab {
    padding: 12rpx 0 18rpx;
    font-size: 28rpx;
    color: $l-text-2;
    border-bottom: 4rpx solid transparent;
    &--active {
      font-weight: 600;
      color: $l-primary;
      border-bottom-color: $l-primary;
    }
  }
  &__none {
    padding: 48rpx 0;
    text-align: center;
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__rank {
    display: flex;
    padding: 16rpx 0;
  }
  &__no {
    flex-shrink: 0;
    width: 40rpx;
    height: 40rpx;
    margin-right: 20rpx;
    border-radius: $l-radius-s;
    font-size: 24rpx;
    font-weight: 600;
    font-family: $l-num;
    line-height: 40rpx;
    text-align: center;
    color: $l-text-3;
    background: $l-fill;
    &--top {
      color: #b56200;
      background: $l-warning-soft;
    }
  }
  &__rank-main {
    flex: 1;
    min-width: 0;
  }
  &__rank-line {
    display: flex;
    justify-content: space-between;
    gap: 20rpx;
    line-height: 40rpx;
  }
  &__rank-name,
  &__rank-desc {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__rank-name {
    font-size: 28rpx;
    font-weight: 500;
  }
  &__rank-value {
    font-size: 28rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__rank-sub {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__track {
    height: 10rpx;
    margin: 8rpx 0;
    overflow: hidden;
    border-radius: 5rpx;
    background: $l-fill;
  }
  &__fill {
    height: 100%;
    border-radius: 5rpx;
    background: $l-primary;
  }
  &__neg {
    color: $l-danger;
  }
  &__note {
    padding: 8rpx 32rpx;
    font-size: 22rpx;
    text-align: center;
    color: $l-text-3;
  }
}
</style>
