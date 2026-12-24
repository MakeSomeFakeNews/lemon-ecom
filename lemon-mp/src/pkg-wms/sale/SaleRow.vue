<template>
  <TradeLine
    :row="row"
    :active="active"
    :locked="qtyLocked"
    :removable="!row.gift || (giftSplit && !giftFirst)"
    @activate="emit('activate')"
    @remove="emit('remove')"
    @changed="emit('changed')"
    @gift-qty="onGiftQty"
  >
    <!-- 赠品：来源促销、库存不足的处理 -->
    <view v-if="row.gift" class="sale-row__gift">
      <text class="sale-row__gift-text">{{ giftText }}</text>
      <text v-if="lineWarehouse" class="sale-row__split" @click.stop="emit('split')">{{ t('wms.sale.giftSplit') }}</text>
    </view>
    <view v-if="giftTip" class="sale-row__tip" :class="{ 'sale-row__tip--warn': giftShort }">{{ giftTip }}</view>
    <view v-if="promoLine" class="sale-row__tip sale-row__tip--good">{{ promoText }}</view>
    <SerialList v-if="row.serialEnabled === 1" :serials="row.serials" @remove="onRemoveSerial" />

    <template #meta>
      <text :class="{ 'sale-row__meta--warn': stockState === 'short', 'sale-row__meta--bad': stockState === 'none' }">{{ metaText }}</text>
    </template>

    <template #detail>
      <!-- 明细仓库（业务参数 scm.salesOut.lineWarehouse） -->
      <picker v-if="lineWarehouse" :range="warehouseChoices" range-key="name" :value="warehouseIndex" @change="pickWarehouse">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.common.warehouse') }}</text>
          <text class="td-cell__value" :class="{ 'td-cell__value--muted': !row.warehouseId }">{{ warehouseChoices[warehouseIndex].name }}</text>
          <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
      </picker>
      <picker v-if="row.slots.length" :range="row.slots" range-key="label" :value="row.slotIndex" @change="pickSlot">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.slot') }}</text>
          <text class="td-cell__value" :class="{ 'td-cell__value--warn': stockState === 'short' }">{{ slotLabel }}</text>
          <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
      </picker>
      <view v-if="!row.gift" class="td-cell" @click="emit('reference')">
        <text class="td-cell__label">{{ t('wms.sale.priceRef') }}</text>
        <text class="td-cell__value td-cell__value--muted">{{ sourceText }}</text>
        <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
      </view>
    </template>
  </TradeLine>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from '@/locales'
import { price, qty } from '@/utils/format'
import TradeLine from '../components/TradeLine.vue'
import SerialList from '../components/SerialList.vue'
import { overStock } from './lines'

/**
 * 快速开单的一行明细：在公共的商品行（TradeLine）上增加明细仓库、库位批次、序列号、价格参考、促销与赠品。直接修改 row；
 * 赠品行（row.gift）的数量由促销决定，只能选仓库、库位批次和序列号
 *
 * 事件：activate 选中（扫序列号用）、remove、remove-serial、reference 价格参考、
 * changed 数量 / 单位变化（重新带出默认价）、warehouse 明细仓库变化（重新加载库位批次）
 */
const props = defineProps({
  row: { type: Object, required: true },
  active: Boolean,
  /** 明细可选仓库 */
  lineWarehouse: Boolean,
  /** 仓库选项 [{ id, name }] */
  warehouses: { type: Array, default: () => [] },
  /** 本行实际出库的仓库（明细仓库，为空取表头仓库） */
  warehouseId: { type: [Number, String], default: null },
  /** 促销预览中本行的促销价 */
  promoLine: { type: Object, default: null },
  /** 赠品已拆成多行（数量可在行之间调整） */
  giftSplit: Boolean,
  /** 赠品组的第一行（不能删除） */
  giftFirst: Boolean
})
const emit = defineEmits(['activate', 'remove', 'remove-serial', 'reference', 'changed', 'warehouse', 'split', 'gift-qty'])
const { t } = useI18n()

/** 序列号物料的数量 = 序列号个数；赠品数量由促销决定，拆成多行后可在行之间调整 */
const qtyLocked = computed(() => (props.row.gift ? !props.giftSplit : props.row.serialEnabled === 1))

const slotLabel = computed(() => props.row.slots[props.row.slotIndex]?.label || '')
/** 库存状态：loading 查询中、unset 没有选仓库、none 没有可用库存、short 所选库位批次不足 */
const stockState = computed(() => {
  if (props.row.slotsLoading) return 'loading'
  if (!props.warehouseId) return 'unset'
  if (!props.row.slots.length) return 'none'
  return overStock(props.row) ? 'short' : 'ok'
})
const metaText = computed(() => {
  if (stockState.value === 'loading') return t('common.loading')
  if (stockState.value === 'unset') return t('wms.common.selectWarehouseFirst')
  const own = props.lineWarehouse && props.row.warehouseId ? props.warehouses.find((w) => w.id === props.row.warehouseId)?.name : ''
  const stock = stockState.value === 'none' ? t('wms.sale.noStock') : slotLabel.value
  return [own, stock, stockState.value === 'short' && t('trade.form.short')].filter(Boolean).join(' · ')
})
const sourceText = computed(() => (props.row.priceSource && props.row.priceAuto ? t('wms.sale.priceSource', { source: t('wms.sale.source.' + props.row.priceSource) }) : ''))

const giftText = computed(() => t('wms.sale.giftOf', { name: props.row.promotionName || '' }) + (props.giftSplit ? t('wms.sale.giftTotal', { n: qty(props.row.giftTotal) }) : ''))
/** 本行仓库的可用库存合计不够本行赠品数量 */
const giftShort = computed(
  () => !!props.row.gift && Number(props.row.qty) > 0 && !props.row.slotsLoading && props.row.slots.reduce((sum, s) => sum + s.available, 0) < Number(props.row.qty)
)
const giftTip = computed(() => {
  if (giftShort.value) return props.lineWarehouse ? t('wms.sale.giftSplitTip') : t('wms.sale.giftShortTip')
  return props.row.gift && props.row.serialEnabled !== 1 && props.row.slots.length && overStock(props.row) ? t('wms.sale.giftAutoSplit') : ''
})
const promoText = computed(
  () => t('wms.sale.promoPrice', { price: price(props.promoLine?.price) }) + (props.promoLine?.promotionName ? ` (${props.promoLine.promotionName})` : '')
)

const onGiftQty = (v) => emit('gift-qty', v)
const onRemoveSerial = (s) => emit('remove-serial', s)
const pickSlot = (e) => (props.row.slotIndex = Number(e.detail.value))

const warehouseChoices = computed(() => [{ id: null, name: t('wms.sale.sameAsHeader') }, ...props.warehouses])
const warehouseIndex = computed(() => Math.max(0, warehouseChoices.value.findIndex((w) => w.id === (props.row.warehouseId || null))))

function pickWarehouse(e) {
  const id = warehouseChoices.value[Number(e.detail.value)]?.id || null
  if (id === (props.row.warehouseId || null)) return
  props.row.warehouseId = id
  props.row.serials = []
  if (props.row.serialEnabled === 1 && !props.row.gift) props.row.qty = 0
  emit('warehouse')
}
</script>

<style lang="scss">
/* 小程序组件样式隔离：引入开单页面的公共样式 */
@import '../components/trade.scss';

.sale-row {
  &__gift {
    display: flex;
    align-items: center;
    margin-top: 8rpx;
    font-size: 24rpx;
    color: #0b7d4f;
  }
  &__gift-text {
    flex: 1;
    min-width: 0;
  }
  &__split {
    flex-shrink: 0;
    padding: 16rpx 0 16rpx 24rpx;
    font-size: 26rpx;
    color: $l-primary;
  }
  &__tip {
    margin-top: 8rpx;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
    &--warn {
      color: #b56200;
    }
    &--good {
      color: #0b7d4f;
    }
  }
  &__meta {
    &--warn {
      color: #b56200;
    }
    &--bad {
      color: $l-danger;
    }
  }
}
</style>
