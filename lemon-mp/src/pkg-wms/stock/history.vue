<template>
  <view>
    <view class="m-card">
      <view class="m-title">{{ title }}</view>
      <view v-if="data" class="m-sub">{{ [data.materialCode, data.spec].filter(Boolean).join(' · ') }}</view>
      <picker :range="warehouseRange" range-key="name" :value="warehouseIndex" @change="changeWarehouse">
        <view class="m-pick">
          <text class="m-pick__label">{{ t('wms.common.warehouse') }}</text>
          <text class="m-pick__value">{{ warehouseRange[warehouseIndex].name }}</text>
          <l-icon name="chevron-down" :size="30" color="#b6bfcc" />
        </view>
      </picker>
      <!-- 日期：常用范围一点即换，也可以分别选开始、结束日期 -->
      <view class="hist__presets">
        <view v-for="p in presets" :key="p.key" class="hist__preset" :class="{ 'hist__preset--active': p.begin === beginDate && endDate === todayStr }" @click="usePreset(p)">{{ p.label }}</view>
      </view>
      <view class="hist__dates">
        <picker mode="date" :value="beginDate" :end="endDate" class="hist__date" @change="changeDate('begin', $event.detail.value)">
          <view class="hist__date-value">{{ beginDate }}</view>
        </picker>
        <text class="hist__to">{{ t('wms.history.to') }}</text>
        <picker mode="date" :value="endDate" :start="beginDate" class="hist__date" @change="changeDate('end', $event.detail.value)">
          <view class="hist__date-value">{{ endDate }}</view>
        </picker>
      </view>
    </view>

    <l-skeleton v-if="!data && loading" />
    <block v-if="data">
      <!-- 汇总：期初 + 入库 − 出库 = 结余 -->
      <view class="m-card">
        <view class="hist__closing">
          <view class="m-grow">
            <view class="hist__label">{{ t('wms.history.closing') }} · {{ data.endDate }}</view>
            <view class="hist__closing-value">{{ qty(closing.qty) }}<text class="hist__unit">{{ data.unit }}</text></view>
          </view>
          <view v-if="data.costVisible" class="hist__closing-amount">
            <view class="hist__label">{{ t('wms.history.balanceAmount') }}</view>
            <view class="hist__amount-value">{{ money(closing.amount) }}</view>
          </view>
        </view>
        <view class="hist__sums">
          <view class="hist__sum">
            <view class="hist__sum-value">{{ qty(data.openingQty) }}</view>
            <view class="hist__label">{{ t('wms.history.opening') }}</view>
          </view>
          <view class="hist__sum">
            <view class="hist__sum-value hist__in">{{ sums.in ? '+' : '' }}{{ qty(sums.in) }}</view>
            <view class="hist__label">{{ t('wms.history.totalIn') }}</view>
          </view>
          <view class="hist__sum">
            <view class="hist__sum-value hist__out">{{ sums.out ? '-' : '' }}{{ qty(sums.out) }}</view>
            <view class="hist__label">{{ t('wms.history.totalOut') }}</view>
          </view>
        </view>
        <view v-if="data.costVisible" class="hist__opening">{{ t('wms.history.opening') }} {{ t('wms.history.balanceAmount') }} {{ money(data.openingAmount) }}</view>
        <view v-if="data.costVisible && data.openingEstimated" class="hist__estimated">{{ t('wms.history.openingEstimated') }}</view>
        <view class="hist__note"><l-icon name="info" :size="28" color="#8893a5" /><text class="hist__note-text">{{ warehouseId ? t('wms.history.warehouseTip') : t('wms.history.allTip') }}</text></view>
        <view v-if="data.costVisible && hasEstimated" class="hist__estimated">{{ t('wms.history.estimatedTip') }}</view>
      </view>

      <!-- 流水：最近的在前 -->
      <view v-if="data.rows.length" class="hist__count">{{ t('wms.history.flows', { n: data.rows.length }) }}</view>
      <view v-for="r in shownRows" :key="r.id" class="m-card hist__row">
        <view class="m-row hist__row-head">
          <view class="m-grow">
            <view class="hist__row-title">
              <l-tag :text="bizTypeText(r)" :color="r.qty > 0 ? 'success' : r.qty < 0 ? 'warning' : 'default'" />
              <text class="hist__row-date">{{ r.bizDate }}</text>
            </view>
            <view v-if="r.partnerName" class="hist__partner">{{ r.partnerName }}</view>
          </view>
          <view class="hist__change">
            <view class="hist__change-value" :class="r.qty > 0 ? 'hist__in' : r.qty < 0 ? 'hist__out' : ''">{{ r.qty > 0 ? '+' : '' }}{{ qty(r.qty) }}</view>
            <view class="hist__label">{{ t('wms.history.balance', { n: qty(r.balanceQty) }) }}</view>
          </view>
        </view>
        <view class="m-sub">{{ [r.docNo, r.sourceNo && t('wms.history.sourceNo', { no: r.sourceNo })].filter(Boolean).join(' · ') || '-' }}</view>
        <view v-if="placeOf(r)" class="m-sub">{{ placeOf(r) }}</view>
        <view v-if="data.costVisible" class="hist__costs">
          <view class="hist__cost"><view class="hist__label">{{ t('wms.history.bizPrice') }}</view><view class="hist__cost-value">{{ price(r.bizPrice) }}</view></view>
          <view class="hist__cost"><view class="hist__label">{{ t('wms.history.costPrice') }}</view><view class="hist__cost-value">{{ price(r.costPrice) }}</view></view>
          <view class="hist__cost"><view class="hist__label">{{ t('wms.history.costAmount') }}</view><view class="hist__cost-value">{{ money(r.costAmount) }}</view></view>
          <view class="hist__cost"><view class="hist__label">{{ t('wms.history.balanceAmount') }}</view><view class="hist__cost-value">{{ money(r.balanceAmount) }}</view></view>
        </view>
        <view v-if="data.costVisible && r.costEstimated === 1" class="hist__estimated">{{ t('wms.history.estimated') }}</view>
      </view>
      <l-empty v-if="!data.rows.length" icon="history" :text="t('wms.history.noFlows')" />
      <l-load-more v-else :status="shownRows.length < data.rows.length ? 'more' : 'noMore'" />
    </block>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { StockBizType } from '@web/constants/enums'
import { stockHistory, warehouseOptions } from '@/api/wms'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { money, price, qty, today } from '@/utils/format'

/**
 * 经营历史（与 Web 端 components/wms/StockHistory.vue 相同的接口 /wms/stock/history）：物料的期末结余（期初 + 入库 − 出库）和每条库存流水，最近的在前。
 * 不选仓库为全公司（不含调拨和供应商寄售仓）；有「查看成本金额」权限时显示业务单价、成本价、金额和结余金额。
 * 升级前的历史流水成本是回填的近似值，按后端的 costEstimated / openingEstimated 标示。参数：materialId、name（显示用）
 */
const { t } = useI18n()
useTitle('wms.history.title')
const dict = useDict('wms_biz_type', 'wms_in_type', 'wms_out_type')

const materialId = ref(null)
const name = ref('')
const warehouses = ref([])
const warehouseId = ref(null)
const beginDate = ref(today().slice(0, 8) + '01')
const endDate = ref(today())
const data = ref(null)
const loading = ref(false)
const todayStr = today()
/** 流水一次性返回，分批显示（畅销商品一个月有几百条） */
const PAGE = 30
const limit = ref(PAGE)

const title = computed(() => (data.value ? data.value.materialName : name.value))
const warehouseRange = computed(() => [{ id: null, name: t('wms.history.allWarehouses') }, ...warehouses.value])
const warehouseIndex = computed(() => Math.max(0, warehouseRange.value.findIndex((w) => w.id === warehouseId.value)))
/** 期末结余：最后一条流水的结余，没有流水时为期初 */
const closing = computed(() => {
  const rows = data.value?.rows || []
  const last = rows[rows.length - 1]
  return last ? { qty: last.balanceQty, amount: last.balanceAmount } : { qty: data.value?.openingQty, amount: data.value?.openingAmount }
})

/** 期间入库、出库合计 */
const sums = computed(() => {
  const s = { in: 0, out: 0 }
  ;(data.value?.rows || []).forEach((r) => (r.qty > 0 ? (s.in += r.qty) : (s.out -= r.qty)))
  return s
})
const shownRows = computed(() => (data.value?.rows || []).slice().reverse().slice(0, limit.value))
const presets = computed(() => [
  { key: 'month', label: t('wms.history.month'), begin: todayStr.slice(0, 8) + '01' },
  { key: 'days30', label: t('wms.history.days30'), begin: today(-29) },
  { key: 'days90', label: t('wms.history.days90'), begin: today(-89) }
])
/** 仓库（全部仓库时才显示）、批次 */
const placeOf = (r) => [warehouseId.value ? null : r.warehouseName, r.batchNo && t('wms.common.batchN', { no: r.batchNo }).trim()].filter(Boolean).join(' · ')

/** 升级前的历史流水：成本是回填的近似值（costEstimated 为 1） */
const hasEstimated = computed(() => (data.value?.rows || []).some((r) => r.costEstimated === 1))

const bizTypeText = (r) =>
  r.docBizType
    ? dictText(r.bizType === StockBizType.IN ? dict.wms_in_type : dict.wms_out_type, r.docBizType)
    : dictText(dict.wms_biz_type, r.bizType)

onLoad((q) => {
  materialId.value = Number(q.materialId)
  name.value = decodeURIComponent(q.name || '')
  if (q.warehouseId) warehouseId.value = Number(q.warehouseId)
  warehouseOptions().then((list) => (warehouses.value = list || [])).catch(() => {})
  load()
})

onPullDownRefresh(async () => {
  await load()
  uni.stopPullDownRefresh()
})

onReachBottom(() => {
  if (limit.value < (data.value?.rows.length || 0)) limit.value += PAGE
})

async function load() {
  loading.value = true
  if (data.value) uni.showLoading({ mask: true })
  try {
    const res = await stockHistory({ materialId: materialId.value, warehouseId: warehouseId.value, beginDate: beginDate.value, endDate: endDate.value })
    data.value = { ...res, rows: (res.rows || []).map((r) => ({ ...r, qty: Number(r.qty) })) }
    limit.value = PAGE
  } catch {
    // 错误已提示
  } finally {
    loading.value = false
    uni.hideLoading()
  }
}

function changeWarehouse(e) {
  warehouseId.value = warehouseRange.value[e.detail.value]?.id ?? null
  load()
}

function usePreset(p) {
  beginDate.value = p.begin
  endDate.value = todayStr
  load()
}

function changeDate(which, value) {
  if (which === 'begin') beginDate.value = value
  else endDate.value = value
  load()
}
</script>

<style lang="scss">
@import '../mobile.scss';

.hist {
  &__presets {
    display: flex;
    gap: 16rpx;
    margin-top: 16rpx;
  }
  &__preset {
    flex: 1;
    height: 72rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    line-height: 72rpx;
    text-align: center;
    color: $l-text-2;
    background: $l-fill;
    &--active {
      font-weight: 600;
      color: #0b5cd6;
      background: $l-primary-soft;
    }
  }
  &__dates {
    display: flex;
    align-items: center;
    margin-top: 16rpx;
  }
  &__date {
    flex: 1;
    min-width: 0;
  }
  &__date-value {
    height: 72rpx;
    border-radius: $l-radius-m;
    font-size: 28rpx;
    font-family: $l-num;
    line-height: 72rpx;
    text-align: center;
    background: $l-fill;
  }
  &__to {
    padding: 0 20rpx;
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__closing {
    display: flex;
    align-items: flex-end;
    justify-content: space-between;
    gap: 24rpx;
  }
  &__closing-value {
    font-size: 60rpx;
    font-weight: 700;
    line-height: 1.2;
    font-family: $l-num;
  }
  &__unit {
    margin-left: 8rpx;
    font-size: 26rpx;
    font-weight: 400;
    color: $l-text-3;
  }
  &__closing-amount {
    flex-shrink: 0;
    text-align: right;
  }
  &__amount-value {
    font-size: 36rpx;
    font-weight: 600;
    line-height: 1.7;
    font-family: $l-num;
  }
  &__sums {
    display: flex;
    margin-top: 20rpx;
    padding: 20rpx 24rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__sum {
    flex: 1;
    min-width: 0;
  }
  &__sum-value {
    font-size: 34rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__opening {
    margin-top: 16rpx;
    font-size: 24rpx;
    color: $l-text-2;
  }
  &__in {
    color: $l-success;
  }
  &__out {
    color: #b56200;
  }
  &__note {
    display: flex;
    gap: 10rpx;
    margin-top: 16rpx;
    font-size: 24rpx;
    line-height: 1.5;
    color: $l-text-3;
  }
  &__note-text {
    flex: 1;
    min-width: 0;
  }
  &__estimated {
    margin-top: 12rpx;
    font-size: 24rpx;
    color: #b56200;
  }
  &__count {
    padding: 12rpx 32rpx 0;
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__row-head {
    align-items: flex-start;
  }
  &__row-title {
    display: flex;
    align-items: center;
    gap: 16rpx;
  }
  &__row-date {
    font-size: 26rpx;
    font-family: $l-num;
    color: $l-text-2;
  }
  &__partner {
    margin-top: 10rpx;
    font-size: 28rpx;
    font-weight: 500;
  }
  &__change {
    flex-shrink: 0;
    text-align: right;
  }
  &__change-value {
    font-size: 40rpx;
    font-weight: 700;
    line-height: 1.2;
    font-family: $l-num;
  }
  &__costs {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx 0;
    margin-top: 20rpx;
    padding-top: 20rpx;
    border-top: 1rpx solid $l-border;
  }
  &__cost {
    flex: 1;
    min-width: 25%;
  }
  &__cost-value {
    font-size: 26rpx;
    font-weight: 600;
    font-family: $l-num;
  }
}
</style>
