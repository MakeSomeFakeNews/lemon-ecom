<template>
  <view>
    <view v-if="loading" class="lk-tip">{{ t('common.loading') }}</view>
    <view v-else-if="denied" class="lk-tip">{{ t('lookup.price.noPermission') }}</view>
    <block v-else>
      <view v-if="!hasRecords" class="lk-tip">{{ t(kind === OrderKind.PURCHASE ? 'lookup.price.noPurchase' : 'lookup.price.noSales') }}</view>
      <block v-else>
        <!-- 最新、最高、最低 -->
        <view class="lp-stats">
          <view v-for="s in stats" :key="s.key" class="lp-stat" :class="{ 'lp-stat--main': s.key === 'latest' }">
            <view class="lp-stat__label">{{ s.title }}</view>
            <view class="lp-stat__value">{{ s.line ? price(s.line.price) : '-' }}</view>
            <view v-if="s.line" class="lp-stat__sub">{{ s.line.bizDate }}</view>
            <view v-if="s.line" class="lp-stat__sub lp-stat__partner">{{ s.line.partnerName }}</view>
            <view v-if="s.line" class="lp-stat__sub">{{ qty(s.line.qty) }} {{ material.unit }}</view>
          </view>
        </view>
        <view class="lp-title">{{ t('lookup.price.recent') }}</view>
        <view v-for="(l, i) in recent" :key="i" class="lk-line">
          <view class="lk-line__head">
            <text class="lk-line__title">{{ l.partnerName }}</text>
            <text class="lk-line__value">{{ price(l.price) }}</text>
          </view>
          <view class="lk-line__sub">{{ l.bizDate }} · {{ qty(l.qty) }} {{ material.unit }}</view>
        </view>
        <view class="lk-note">{{ t('lookup.price.scope') }}</view>
      </block>
      <l-cell icon="receipt-text" icon-color="#1677ff" :label="t('lookup.price.moreTrades')" arrow @click="go('trades')" />
      <l-cell icon="tag" icon-color="#1677ff" :label="t('lookup.price.moreContent')" arrow @click="go('reference')" />
    </block>
  </view>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from '@/locales'
import { OrderKind } from '@web/constants/enums'
import { lookupSummary } from '@/api/lookup'
import { price, qty } from '@/utils/format'

/**
 * 售价 / 进价历史参考：系统最新价、最高价、最低价和最近 3 次（按看得到的单据统计，优惠前含税单价）。
 * 「全部交易历史」联查往来明细（lookup/trades），「价格参考」联查与 Web 端相同的价格参考（lookup/reference，按权限显示标签页）。
 * kind 为 SALES / PURCHASE
 */
const props = defineProps({ material: { type: Object, required: true }, kind: { type: String, required: true } })
const emit = defineEmits(['leave'])
const { t } = useI18n()
const loading = ref(true)
const denied = ref(false)
const summary = ref(null)

const recent = computed(() => summary.value?.recent || [])
const hasRecords = computed(() => !!(recent.value.length || summary.value?.latest))
const stats = computed(() => ['latest', 'max', 'min'].map((key) => ({ key, title: t('lookup.price.' + key), line: summary.value?.[key] })))

onMounted(async () => {
  try {
    summary.value = await lookupSummary(props.material.materialId, props.kind)
  } catch {
    denied.value = true
  } finally {
    loading.value = false
  }
})

function go(page) {
  const m = props.material
  emit('leave')
  uni.navigateTo({ url: `/pkg-wms/lookup/${page}?materialId=${m.materialId}&kind=${props.kind}&name=${encodeURIComponent(m.name)}` })
}
</script>

<style lang="scss">
@import './lookup.scss';

.lp-stats {
  display: flex;
  gap: 16rpx;
  padding-top: 24rpx;
}
.lp-stat {
  flex: 1;
  min-width: 0;
  padding: 20rpx 16rpx;
  border-radius: $l-radius-m;
  background: $l-fill;
  &--main {
    background: $l-primary-soft;
  }
  &__label {
    font-size: 24rpx;
    color: $l-text-2;
  }
  &__value {
    margin: 4rpx 0 8rpx;
    font-size: 36rpx;
    font-weight: 700;
    font-family: $l-num;
    color: $l-text;
    word-break: break-all;
  }
  &--main &__value {
    color: $l-primary;
  }
  &__sub {
    font-size: 22rpx;
    line-height: 1.5;
    color: $l-text-3;
  }
  &__partner {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
}
.lp-title {
  padding-top: 28rpx;
  font-size: 28rpx;
  font-weight: 600;
  color: $l-text;
}
</style>
