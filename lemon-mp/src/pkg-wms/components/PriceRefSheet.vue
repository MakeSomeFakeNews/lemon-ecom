<template>
  <l-popup v-model:show="visible" :title="t('wms.sale.priceRef')" height="75vh">
    <view v-if="material" class="pr-goods">
      <l-thumb :src="material.imageUrl" :size="80" />
      <view class="pr-goods__text">
        <view class="pr-goods__name">{{ material.materialName }}</view>
        <view class="pr-goods__tip">{{ t('wms.sale.refTip') }}</view>
      </view>
    </view>
    <view v-if="loading" class="pr-hint">{{ t('common.loading') }}</view>
    <l-empty v-else-if="!allowed" icon="lock" :text="t('wms.sale.refNoPermission')" />
    <block v-else>
      <view v-for="sec in sections" :key="sec.key" class="pr-section">
        <view class="pr-section__title">{{ sec.title }}</view>
        <view v-for="(r, i) in sec.rows" :key="i" class="pr-row" @click="pick(r.price)">
          <view class="pr-row__text">
            <view v-if="sec.showPartner" class="pr-row__name">{{ r.partnerName }}</view>
            <view class="pr-row__date" :class="{ 'pr-row__name': !sec.showPartner }">{{ r.bizDate }} · {{ t('wms.sale.refQty', { n: qty(r.qty) }) }}</view>
            <view v-if="r.docNo" class="pr-row__date">{{ r.docNo }}</view>
          </view>
          <text class="pr-row__price">{{ price(r.price) }}</text>
        </view>
        <view v-if="!sec.rows.length" class="pr-hint">{{ t('trade.form.noHistory') }}</view>
      </view>
    </block>
  </l-popup>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { priceReference } from '@/api/wms'
import { price, qty } from '@/utils/format'

/**
 * 简化的价格参考（与 Web 端 PriceReference 相同的接口，只取销售历史）：该客户的历史售价、最近售价（全部客户），点击价格选用。
 * 价格为含税、基本单位、本位币。用法：ref.open({ materialId, materialName, imageUrl, partnerId })，监听 pick(price)
 */
const emit = defineEmits(['pick'])
const { t } = useI18n()
const ROWS = 10

const visible = ref(false)
const loading = ref(false)
const material = ref(null)
const mine = ref(null)
const all = ref(null)

/** 后端按权限裁剪分区：没有 sales 分区即没有权限 */
const allowed = computed(() => Array.isArray(all.value?.sales))
const sections = computed(() =>
  [
    material.value?.partnerId ? { key: 'mine', title: t('wms.sale.refCustomer'), rows: (mine.value?.sales || []).slice(0, ROWS), showPartner: false } : null,
    { key: 'all', title: t('wms.sale.refRecent'), rows: (all.value?.sales || []).slice(0, ROWS), showPartner: true }
  ].filter(Boolean)
)

let seq = 0
async function load() {
  const current = ++seq
  const m = material.value
  loading.value = true
  try {
    const [a, b] = await Promise.all([
      priceReference({ materialId: m.materialId, kind: 'SALES' }).catch(() => null),
      m.partnerId ? priceReference({ materialId: m.materialId, partnerId: m.partnerId, kind: 'SALES' }).catch(() => null) : null
    ])
    if (current !== seq) return
    all.value = a
    mine.value = b
  } finally {
    if (current === seq) loading.value = false
  }
}

function pick(value) {
  if (value == null) return
  emit('pick', Number(value))
  close()
}

function close() {
  visible.value = false
}

defineExpose({
  open(m) {
    material.value = m
    all.value = null
    mine.value = null
    visible.value = true
    load()
  }
})
</script>

<style lang="scss">
.pr-goods {
  display: flex;
  align-items: center;
  padding: 20rpx;
  border-radius: $l-radius-m;
  background: $l-fill;
  &__text {
    flex: 1;
    min-width: 0;
    margin-left: 20rpx;
  }
  &__name {
    font-size: 28rpx;
    font-weight: 600;
    line-height: 40rpx;
  }
  &__tip {
    margin-top: 4rpx;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
  }
}
.pr-section {
  margin-top: 28rpx;
  &__title {
    font-size: 26rpx;
    font-weight: 600;
    color: $l-text-2;
  }
}
.pr-row {
  display: flex;
  align-items: center;
  min-height: 104rpx;
  padding: 18rpx 0;
  box-sizing: border-box;
  border-bottom: 1rpx solid $l-border;
  &:active {
    opacity: 0.6;
  }
  &__text {
    flex: 1;
    min-width: 0;
    margin-right: 20rpx;
  }
  &__date {
    font-size: 24rpx;
    line-height: 36rpx;
    color: $l-text-3;
  }
  &__name {
    font-size: 28rpx;
    line-height: 40rpx;
    color: $l-text;
    word-break: break-word;
  }
  &__price {
    flex-shrink: 0;
    font-size: 34rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-primary;
  }
}
.pr-hint {
  padding: 28rpx 0;
  font-size: 24rpx;
  color: $l-text-3;
}
</style>
