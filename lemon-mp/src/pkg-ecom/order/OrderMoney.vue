<template>
  <l-card :title="t('ecom.order.moneyTitle')">
    <view class="om__stats">
      <view class="om__stat">
        <view class="om__label">{{ t('ecom.order.paid') }}</view>
        <view class="om__value">{{ fcMoney(order.currency, order.totalAmount) }}</view>
        <view class="om__sub">{{ baseMoney(order.totalBase) }}</view>
      </view>
      <view v-if="hasProfit" class="om__stat">
        <view class="om__label">{{ t(profit.est ? 'ecom.order.estProfit' : 'ecom.order.profit') }}</view>
        <view class="om__value" :class="{ 'om__value--neg': profit.value < 0, 'om__value--pos': profit.value > 0 }">{{ baseMoney(profit.value) }}</view>
        <view v-if="profit.rate !== null" class="om__sub">{{ t('ecom.order.margin', { rate: percent(profit.rate) }) }}</view>
      </view>
    </view>
    <template v-if="hasProfit">
      <view class="om__toggle" @click="expanded = !expanded">
        <text>{{ t(profit.est ? 'ecom.order.estBreakdown' : 'ecom.order.breakdown') }}</text>
        <view class="om__arrow" :class="{ 'om__arrow--up': expanded }"><l-icon name="chevron-down" :size="30" color="#8893a5" /></view>
      </view>
      <view v-if="expanded" class="om__rows">
        <view class="om__row"><text>{{ t('ecom.order.paidBase') }}</text><text class="om__num">{{ baseMoney(order.totalBase) }}</text></view>
        <view v-for="r in rows" :key="r.key" class="om__row">
          <view class="om__name">
            <text>{{ r.label }}</text>
            <text v-if="r.note" class="om__note">{{ r.note }}</text>
          </view>
          <text class="om__num">{{ r.text }}</text>
        </view>
        <view class="om__row om__row--total">
          <text>{{ t(profit.est ? 'ecom.order.estProfit' : 'ecom.order.profit') }}</text>
          <text class="om__num" :class="{ 'om__value--neg': profit.value < 0 }">{{ baseMoney(profit.value) }}</text>
        </view>
      </view>
    </template>
  </l-card>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { baseMoney, fcMoney, isBlank, percent, profitOf } from '../ecom'

/**
 * 订单金额与利润构成。已发货 / 已关闭：实付 − 原币费用 × 汇率 − 商品成本 − 物流成本（与 Web 端利润卡片、后端 profitOf 一致）；
 * 之前为审单时的预估（预估运费、平台费用、商品成本）。后端没有返回利润时只显示实付金额
 */
const props = defineProps({ order: { type: Object, required: true } })
const { t } = useI18n()
const expanded = ref(false)

const profit = computed(() => {
  const p = profitOf(props.order)
  return { est: p.est, value: isBlank(p.value) ? null : Number(p.value), rate: isBlank(p.rate) ? null : p.rate }
})
const hasProfit = computed(() => profit.value.value !== null)

const FC = ['withheldTax', 'vatAmount', 'platformFee', 'fulfillmentFee', 'returnFee', 'otherFee', 'refundAmount']
const ALWAYS = ['platformFee', 'costAmount', 'estShipping', 'estFee', 'estCost']

const rows = computed(() => {
  const o = props.order
  const rate = Number(o.exchangeRate) || 0
  const line = (key, base, note = '') => ({ key, label: t('ecom.order.fee.' + key), base, note, text: isBlank(o[key]) ? '-' : baseMoney(-base) })
  const list = profit.value.est
    ? ['estFee', 'estCost', 'estShipping'].map((k) => line(k, Number(o[k]) || 0, k === 'estShipping' ? o.estChannelName || '' : ''))
    : [
        ...FC.map((k) => line(k, (Number(o[k]) || 0) * rate, [k === 'platformFee' && o.feeActual !== 1 ? t('ecom.order.feeEstimated') : '', Number(o[k]) ? fcMoney(o.currency, o[k]) : ''].filter(Boolean).join(' · '))),
        ...['costAmount', 'shippingCost'].map((k) => line(k, Number(o[k]) || 0))
      ]
  return list.filter((r) => r.base || ALWAYS.includes(r.key))
})
</script>

<style lang="scss">
.om {
  &__stats {
    display: flex;
    gap: 24rpx;
  }
  &__stat {
    flex: 1;
    min-width: 0;
  }
  &__label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__value {
    margin-top: 4rpx;
    font-size: 38rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text;
    &--neg {
      color: $l-danger;
    }
    &--pos {
      color: $l-success;
    }
  }
  &__sub {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__toggle {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 72rpx;
    margin: 20rpx 0 -16rpx;
    border-top: 1rpx solid $l-border;
    font-size: 26rpx;
    color: $l-text-2;
  }
  &__arrow--up {
    transform: rotate(180deg);
  }
  &__rows {
    margin-top: 16rpx;
  }
  &__row {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 20rpx;
    padding: 10rpx 0;
    font-size: 26rpx;
    color: $l-text-2;
    &--total {
      margin-top: 10rpx;
      padding-top: 20rpx;
      border-top: 1rpx solid $l-border;
      font-weight: 600;
      color: $l-text;
    }
  }
  &__name {
    flex: 1;
    min-width: 0;
  }
  &__note {
    margin-left: 12rpx;
    font-size: 22rpx;
    color: $l-text-3;
  }
  &__num {
    flex-shrink: 0;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text;
  }
}
</style>
