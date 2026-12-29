<template>
  <view>
    <!-- 条件：单位编号 / 名称 / 电话、日期范围 -->
    <view class="lt-top">
      <l-search v-model="keyword" :placeholder="t('lookup.trades.keywordPh')" @search="paged.refresh()" />
      <view class="lt-dates">
        <picker mode="date" :value="start" :end="end" class="lt-date" @change="change('start', $event.detail.value)">
          <view class="lt-date__value" :class="{ 'lt-date__value--empty': !start }">{{ start || t('lookup.trades.start') }}</view>
        </picker>
        <text class="lt-to">{{ t('wms.history.to') }}</text>
        <picker mode="date" :value="end" :start="start" class="lt-date" @change="change('end', $event.detail.value)">
          <view class="lt-date__value" :class="{ 'lt-date__value--empty': !end }">{{ end || t('lookup.trades.end') }}</view>
        </picker>
        <view v-if="start || end" class="lt-clear" @click="clearDates"><l-icon name="circle-x" :size="36" color="#8893a5" /></view>
      </view>
      <view class="lt-name">{{ name }}</view>
    </view>

    <l-skeleton v-if="!paged.loaded" />
    <!-- 明细：日期、数量、单价、单位名称、单位编号、制单、复核 -->
    <view v-for="(r, i) in paged.list" :key="`${r.docId}-${i}`" class="m-card lt-item">
      <view class="m-row lt-row">
        <view class="m-grow">
          <view class="lt-partner">{{ r.partnerName }}</view>
          <view class="m-sub">{{ r.bizDate }} · {{ r.partnerCode }}</view>
        </view>
        <view class="lt-right">
          <view class="lt-price">{{ price(r.price) }}</view>
          <view class="m-sub">{{ t('lookup.trades.qty', { n: qty(r.qty) }) }}</view>
        </view>
      </view>
      <view class="lt-foot">
        <text class="m-nowrap">{{ r.docNo }}</text>
        <text class="lt-people">{{ peopleOf(r) }}</text>
      </view>
    </view>
    <l-empty :failed="paged.failed" v-if="paged.loaded && !paged.list.length && paged.status !== 'loading'" icon="receipt-text" :text="t('lookup.trades.empty')" />
    <l-load-more v-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OrderKind } from '@web/constants/enums'
import { lookupTrades } from '@/api/lookup'
import { usePaged } from '@/composables/usePaged'
import { price, qty } from '@/utils/format'

/**
 * 更多交易历史（往来明细）：某商品的销售出库 / 采购入库明细，按日期范围、往来单位编号 / 名称 / 电话筛选，最近的在前。
 * 参数：materialId、kind（SALES / PURCHASE）、name（显示用）
 */
const { t } = useI18n()
const peopleOf = (r) =>
  [r.createByName ? t('lookup.trades.prepared', { name: r.createByName }) : '', r.postByName ? t('lookup.trades.reviewed', { name: r.postByName }) : ''].filter(Boolean).join(' · ')
const materialId = ref(null)
const kind = ref(OrderKind.SALES)
const name = ref('')
const start = ref('')
const end = ref('')
const keyword = ref('')

const paged = usePaged((p) =>
  lookupTrades(materialId.value, { ...p, kind: kind.value, keyword: keyword.value.trim() || undefined, start: start.value || undefined, end: end.value || undefined })
)

onLoad((q) => {
  materialId.value = Number(q.materialId)
  kind.value = q.kind === OrderKind.PURCHASE ? OrderKind.PURCHASE : OrderKind.SALES
  name.value = decodeURIComponent(q.name || '')
  paged.refresh()
})
// 标题按方向和界面语言设置（pages.json 中只能写一种）
onShow(() => uni.setNavigationBarTitle({ title: t(kind.value === OrderKind.PURCHASE ? 'lookup.trades.purchaseTitle' : 'lookup.trades.salesTitle') }))
onPullDownRefresh(() => paged.refresh())
onReachBottom(() => paged.more())

function change(field, value) {
  if (field === 'start') start.value = value
  else end.value = value
  paged.refresh()
}

function clearDates() {
  start.value = ''
  end.value = ''
  paged.refresh()
}
</script>

<style lang="scss">
@import '../mobile.scss';

.lt-top {
  position: sticky;
  top: var(--window-top, 0);
  z-index: 5;
  background: $l-bg;
}
.lt-dates {
  display: flex;
  align-items: center;
  padding: 16rpx 24rpx 0;
}
.lt-date {
  flex: 1;
  min-width: 0;
  &__value {
    height: 72rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    line-height: 72rpx;
    text-align: center;
    background: #fff;
    &--empty {
      color: $l-text-3;
    }
  }
}
.lt-to {
  padding: 0 16rpx;
  font-size: 26rpx;
  color: $l-text-3;
}
.lt-clear {
  display: flex;
  align-items: center;
  height: 72rpx;
  padding-left: 20rpx;
}
.lt-name {
  padding: 20rpx 32rpx 12rpx;
  font-size: 28rpx;
  font-weight: 600;
}
.lt-item {
  margin-top: 0;
}
.lt-row {
  align-items: flex-start;
}
.lt-partner {
  font-size: 30rpx;
  font-weight: 600;
  line-height: 1.4;
}
.lt-right {
  flex-shrink: 0;
  text-align: right;
}
.lt-price {
  font-size: 40rpx;
  font-weight: 700;
  line-height: 1.1;
  font-family: $l-num;
  color: $l-primary;
}
.lt-foot {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 4rpx 20rpx;
  margin-top: 16rpx;
  padding-top: 16rpx;
  border-top: 1rpx solid $l-border;
  font-size: 24rpx;
  color: $l-text-3;
}
</style>
