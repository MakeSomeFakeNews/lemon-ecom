<template>
  <view>
    <view class="lr-top">
      <l-search v-model="keyword" :placeholder="t('lookup.ref.keywordPh')" @search="load" />
      <l-chips v-if="tabs.length" v-model="tab" :options="tabs" />
      <view class="lr-name">{{ name }}</view>
    </view>

    <l-skeleton v-if="loading" />
    <l-empty v-else-if="data && !tabs.length" icon="lock" :text="t('lookup.ref.noPermission')" />
    <block v-else-if="current">
      <!-- 报价 / 销售 / 进货：日期、单号、单位、数量、单价 -->
      <block v-if="!isCompare">
        <view v-for="(r, i) in current" :key="i" class="m-card lr-item">
          <view class="m-row lr-row">
            <view class="m-grow">
              <view class="lr-partner">{{ r.partnerName }}</view>
              <view class="m-sub">{{ r.bizDate }} · {{ r.docNo }}</view>
            </view>
            <view class="lr-right">
              <view class="lr-price">{{ price(r.price) }}</view>
              <view class="m-sub">{{ t('lookup.trades.qty', { n: qty(r.qty) }) }}</view>
            </view>
          </view>
        </view>
      </block>
      <!-- 客户 / 供货商对比：每个往来单位的最新、最低、最高价 -->
      <block v-else>
        <view v-for="(r, i) in current" :key="i" class="m-card lr-item">
          <view class="lr-partner">{{ r.partnerName }}</view>
          <view class="m-sub">{{ r.partnerCode }}</view>
          <view class="lr-stats">
            <view v-for="s in statsOf(r)" :key="s.key" class="lr-stat">
              <view class="lr-stat__label">{{ t('lookup.ref.' + s.key) }}</view>
              <view class="lr-stat__value" :class="{ 'lr-stat__value--main': s.key === 'last' }">{{ price(s.price) }}</view>
              <view class="lr-stat__label">{{ s.date }}</view>
            </view>
          </view>
        </view>
      </block>
      <l-empty v-if="!current.length" icon="tag" :text="t('lookup.ref.empty')" />
    </block>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OrderKind } from '@web/constants/enums'
import { lookupReference } from '@/api/lookup'
import { useLatest } from '@web/composables/useLatest'
import { useTitle } from '@/composables/useTitle'
import { price, qty } from '@/utils/format'

/**
 * 更多内容：与 Web 端销售单明细上的「价格参考」相同的接口和标签页（报价、销售、进货、客户、供货商），
 * 后端按权限裁剪分区，没有权限的标签页不显示（只能看售价的人看不到进货、供货商）。参数：materialId、kind（默认打开的方向）、name
 */
const { t } = useI18n()
useTitle('lookup.ref.title')
const TABS = ['quotations', 'sales', 'purchases', 'customerCompare', 'supplierCompare']
const COMPARE = ['customerCompare', 'supplierCompare']

const materialId = ref(null)
const name = ref('')
const keyword = ref('')
const data = ref(null)
const loading = ref(false)
const tab = ref('')

const tabs = computed(() => TABS.filter((k) => Array.isArray(data.value?.[k])).map((k) => ({ value: k, label: t(`lookup.ref.${k}`) })))
const current = computed(() => data.value?.[tab.value] || null)
/** 对比卡片的三个价格 */
const statsOf = (r) => [
  { key: 'last', price: r.lastPrice, date: r.lastDate },
  { key: 'min', price: r.minPrice, date: r.minDate },
  { key: 'max', price: r.maxPrice, date: r.maxDate }
]
const isCompare = computed(() => COMPARE.includes(tab.value))

let initialTab = 'sales'
onLoad((q) => {
  materialId.value = Number(q.materialId)
  name.value = decodeURIComponent(q.name || '')
  initialTab = q.kind === OrderKind.PURCHASE ? 'purchases' : 'sales'
  load()
})

const latestLoad = useLatest()
async function load() {
  const isCurrent = latestLoad.begin()
  loading.value = true
  try {
    const res = (await lookupReference({ materialId: materialId.value, keyword: keyword.value.trim() || undefined }).catch(() => null)) || {}
    if (!isCurrent()) return
    data.value = res
    const keys = tabs.value.map((o) => o.value)
    if (!keys.includes(tab.value)) tab.value = keys.includes(initialTab) ? initialTab : keys[0] || ''
  } finally {
    if (isCurrent()) loading.value = false
  }
}
</script>

<style lang="scss">
@import '../mobile.scss';

.lr-top {
  position: sticky;
  top: var(--window-top, 0);
  z-index: 5;
  background: $l-bg;
}
.lr-name {
  padding: 20rpx 32rpx 12rpx;
  font-size: 28rpx;
  font-weight: 600;
}
.lr-item {
  margin-top: 0;
}
.lr-row {
  align-items: flex-start;
}
.lr-partner {
  font-size: 30rpx;
  font-weight: 600;
  line-height: 1.4;
}
.lr-right {
  flex-shrink: 0;
  text-align: right;
}
.lr-price {
  font-size: 40rpx;
  font-weight: 700;
  line-height: 1.1;
  font-family: $l-num;
  color: $l-primary;
}
.lr-stats {
  display: flex;
  margin-top: 16rpx;
  padding-top: 16rpx;
  border-top: 1rpx solid $l-border;
}
.lr-stat {
  flex: 1;
  min-width: 0;
  &__label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__value {
    font-size: 34rpx;
    font-weight: 600;
    font-family: $l-num;
    &--main {
      color: $l-primary;
    }
  }
}
</style>
