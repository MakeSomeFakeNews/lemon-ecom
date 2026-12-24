<template>
  <l-popup v-model:show="visible" :title="material ? material.name : ''" height="80vh">
    <view v-if="material" class="ld">
      <view class="ld__sub">{{ subText }}</view>
      <view class="ld__tabs"><l-segmented v-model="tab" :options="tabs" /></view>
      <!-- 切换分段、换商品时重新创建，各自读取数据 -->
      <LookupStock v-if="tab === 'stock'" :key="'stock-' + material.materialId" :material="material" @leave="visible = false" />
      <LookupPrice v-else-if="tab === OrderKind.SALES" :key="'sales-' + material.materialId" :material="material" :kind="OrderKind.SALES" @leave="visible = false" />
      <LookupPrice v-else-if="tab === OrderKind.PURCHASE" :key="'purchase-' + material.materialId" :material="material" :kind="OrderKind.PURCHASE" @leave="visible = false" />
      <LookupImages v-else :key="'image-' + material.materialId" :material="material" />
    </view>
  </l-popup>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { OrderKind } from '@web/constants/enums'
import { canViewKind } from './lookup'
import LookupStock from './LookupStock.vue'
import LookupPrice from './LookupPrice.vue'
import LookupImages from './LookupImages.vue'

/**
 * 商品详情：库存分布、售价历史、进价历史、图片用分段切换；没有权限的价格分段不显示。
 * 用法：ref.open(row, tab)，tab 为 stock / SALES / PURCHASE / image，没有该分段时打开库存
 */
const { t } = useI18n()
const visible = ref(false)
const material = ref(null)
const tab = ref('stock')

const tabs = computed(() =>
  [
    { value: 'stock', label: t('lookup.tab.stock') },
    canViewKind(OrderKind.SALES) ? { value: OrderKind.SALES, label: t('lookup.tab.sales') } : null,
    canViewKind(OrderKind.PURCHASE) ? { value: OrderKind.PURCHASE, label: t('lookup.tab.purchase') } : null,
    { value: 'image', label: t('lookup.tab.image') }
  ].filter(Boolean)
)
const subText = computed(() => [material.value?.code, material.value?.spec].filter(Boolean).join(' · '))

defineExpose({
  open(m, target) {
    material.value = m
    tab.value = tabs.value.some((o) => o.value === target) ? target : 'stock'
    visible.value = true
  }
})
</script>

<style lang="scss">
.ld {
  &__sub {
    font-size: 26rpx;
    color: $l-text-3;
  }
  /* l-segmented 自带页面边距，弹层内抵消 */
  &__tabs {
    margin: 0 -24rpx 8rpx;
  }
}
</style>
