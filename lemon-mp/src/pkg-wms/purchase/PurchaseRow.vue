<template>
  <TradeLine
    :row="row"
    :active="active"
    :locked="row.serialEnabled === 1"
    @activate="emit('activate')"
    @remove="emit('remove')"
    @changed="emit('changed')"
  >
    <!-- 批次物料必须填批次号，不收进展开区 -->
    <view v-if="row.batchEnabled === 1" class="pur-row__batch">
      <view class="pur-row__field">
        <text class="pur-row__label">{{ t('wms.common.batch') }}</text>
        <input class="pur-row__input" :value="row.batchNo" maxlength="64" :placeholder="t('trade.purchase.batchRequired')" placeholder-style="color:#b56200" @input="onBatch" />
      </view>
      <picker class="pur-row__picker" mode="date" :value="row.expiryDate || ''" @change="pickExpiry">
        <view class="pur-row__field">
          <text class="pur-row__label">{{ t('trade.purchase.expiry') }}</text>
          <text class="pur-row__value" :class="{ 'pur-row__value--empty': !row.expiryDate }">{{ row.expiryDate || t('wms.sale.optional') }}</text>
        </view>
      </picker>
    </view>
    <SerialList v-if="row.serialEnabled === 1" :serials="row.serials" @remove="onRemoveSerial" />

    <template #meta>
      <text>{{ metaText }}</text>
    </template>

    <template #detail>
      <!-- 库位：空则保存时按上架策略推荐 -->
      <picker :range="locations" range-key="label" :value="locIndex" @change="pickLocation">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.common.location') }}</text>
          <text class="td-cell__value" :class="{ 'td-cell__value--muted': !row.locationId }">{{ locationLabel }}</text>
          <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
      </picker>
      <view v-if="sourceText" class="td-cell">
        <text class="td-cell__label">{{ t('trade.form.priceFrom') }}</text>
        <text class="td-cell__value td-cell__value--muted">{{ sourceText }}</text>
      </view>
    </template>
  </TradeLine>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from '@/locales'
import TradeLine from '../components/TradeLine.vue'
import SerialList from '../components/SerialList.vue'
import { locationIndex } from '../mobile'

/**
 * 快速入库的一行明细：在公共的商品行（TradeLine）上增加库位（空则推荐）、批次与有效期、序列号。直接修改 row
 * 事件：activate 选中（扫序列号用）、remove、remove-serial、changed 数量 / 单位变化（重新带出默认价）
 */
const props = defineProps({
  row: { type: Object, required: true },
  active: Boolean,
  /** 库位选项（locationRange 的结果，第一项为空） */
  locations: { type: Array, default: () => [] }
})
const emit = defineEmits(['activate', 'remove', 'remove-serial', 'changed'])
const { t } = useI18n()

const locIndex = computed(() => locationIndex(props.locations, props.row.locationId))
const locationLabel = computed(() => props.locations[locIndex.value]?.label || '')
const metaText = computed(() => (props.row.locationId ? t('wms.common.locationN', { code: locationLabel.value }) : t('trade.form.autoLocation')))
const sourceText = computed(() => (props.row.priceSource && props.row.priceAuto ? t('wms.sale.source.' + props.row.priceSource) : ''))

const pickLocation = (e) => (props.row.locationId = props.locations[e.detail.value]?.id || null)
const pickExpiry = (e) => (props.row.expiryDate = e.detail.value)
const onBatch = (e) => (props.row.batchNo = e.detail.value)
const onRemoveSerial = (s) => emit('remove-serial', s)
</script>

<style lang="scss">
@import '../components/trade.scss';

.pur-row {
  &__batch {
    display: flex;
    gap: 12rpx;
    margin-top: 12rpx;
  }
  &__picker {
    flex: 1;
    min-width: 0;
  }
  &__field {
    flex: 1;
    min-width: 0;
    padding: 8rpx 16rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__label {
    display: block;
    font-size: 22rpx;
    line-height: 32rpx;
    color: $l-text-3;
  }
  &__input,
  &__value {
    display: block;
    width: 100%;
    height: 44rpx;
    font-size: 28rpx;
    line-height: 44rpx;
  }
  &__value--empty {
    color: $l-text-4;
  }
}
</style>
