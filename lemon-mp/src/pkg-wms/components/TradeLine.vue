<template>
  <view class="tl" :class="{ 'tl--active': active }" @click="emit('activate')">
    <view class="tl__row">
      <l-thumb :src="row.imageUrl" :size="104" />
      <view class="tl__main">
        <view class="tl__head">
          <view class="tl__name"><text v-if="row.gift" class="tl__gift">{{ t('wms.sale.gift') }}</text>{{ row.materialName }}</view>
          <view v-if="removable" class="tl__remove" @click.stop="emit('remove')"><l-icon name="x" :size="34" color="#8893a5" /></view>
        </view>
        <view class="tl__code">{{ codeText }}</view>

        <!-- 单价 × 数量 -->
        <view class="tl__edit">
          <view v-if="!row.gift" class="tl__price">
            <text class="tl__sign">¥</text>
            <input class="tl__price-input" :value="row.price" type="digit" :placeholder="t('trade.form.pricePh')" placeholder-style="color:#b56200;font-size:26rpx" @blur="onPrice" />
            <text class="tl__unit">/{{ unitText }}</text>
          </view>
          <view v-else />
          <view v-if="locked" class="tl__fixed">{{ qty(row.qty) }} {{ unitText }}</view>
          <view v-else class="tl__stepper">
            <view class="tl__step" @click.stop="step(-1)"><l-icon name="minus" :size="32" :color="canMinus ? '#17202e' : '#b6bfcc'" /></view>
            <input class="tl__qty" :value="row.qty" type="digit" @blur="onQty" />
            <view class="tl__step" @click.stop="step(1)"><l-icon name="plus" :size="32" color="#17202e" /></view>
          </view>
        </view>
        <view v-if="row.unitName" class="tl__code">{{ baseText }}</view>

        <!-- 批次、序列号、赠品等需要直接处理的内容 -->
        <slot />

        <!-- 摘要（库位、可用库存），点开修改其余字段；右侧为小计 -->
        <view class="tl__meta" @click.stop="toggle">
          <view class="tl__meta-text"><slot name="meta" /></view>
          <view class="tl__arrow" :class="{ 'tl__arrow--open': expanded }"><l-icon name="chevron-down" :size="28" color="#8893a5" /></view>
          <text v-if="!row.gift" class="tl__amount">{{ money(lineAmount(row)) }}</text>
        </view>
      </view>
    </view>

    <view v-if="expanded" class="tl__detail" @click.stop>
      <picker v-if="unitChoices.length > 1" :range="unitChoices" range-key="label" :value="unitIndex" @change="onUnit">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('trade.form.unit') }}</text>
          <text class="td-cell__value">{{ unitChoices[unitIndex].label }}</text>
          <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
      </picker>
      <slot name="detail" />
      <!-- 税率可逐行修改；为空时后端按发票类型 / 默认税率 -->
      <view v-if="!row.gift" class="td-cell td-cell--last">
        <text class="td-cell__label">{{ t('wms.sale.taxRateLabel') }}</text>
        <input class="td-cell__input" :value="taxText" type="digit" :placeholder="t('wms.sale.taxRateDefault')" placeholder-style="color:#b6bfcc" @blur="onTaxRate" />
        <text class="td-cell__suffix">%</text>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { money, price, qty } from '@/utils/format'
import { qty4, toNumber } from '../mobile'
import { baseQty, basePrice, changeUnit, lineAmount, ratioOf, setBaseQty, unitRange } from '../sale/lines'

/**
 * 开单的一行商品（快速开单、快速入库共用）：图、名称、单价、数量步进、小计；直接修改 row。
 * 插槽：默认为必须直接处理的内容（批次、序列号、赠品提示），meta 为收起时的摘要，detail 为展开后的其他字段（.td-cell）。
 *
 * 事件：activate 选中（扫序列号用）、remove、changed 数量 / 单位变化（重新带出默认价）、gift-qty 赠品拆分行修改数量
 */
const props = defineProps({
  row: { type: Object, required: true },
  active: Boolean,
  /** 数量不能直接修改（序列号物料为序列号个数，赠品由促销决定） */
  locked: Boolean,
  removable: { type: Boolean, default: true }
})
const emit = defineEmits(['activate', 'remove', 'changed', 'gift-qty'])
const { t } = useI18n()
const expanded = ref(false)

const codeText = computed(() => [props.row.materialCode, props.row.spec].filter(Boolean).join(' · '))
const unitText = computed(() => props.row.unitName || props.row.unit || '-')
const taxText = computed(() => props.row.taxRate ?? '')
const canMinus = computed(() => Number(props.row.qty) > 1)
const baseText = computed(() =>
  t('wms.sale.baseEquals', { qty: qty(baseQty(props.row)), unit: props.row.unit || '', price: props.row.price == null ? '-' : price(basePrice(props.row)) })
)

/** 序列号物料、赠品只按基本单位 */
const unitChoices = computed(() => (props.row.gift || props.row.serialEnabled === 1 ? [] : unitRange(props.row)))
const unitIndex = computed(() => Math.max(0, unitChoices.value.findIndex((u) => u.unit === (props.row.unitName || ''))))

function toggle() {
  expanded.value = !expanded.value
  emit('activate')
}

function onUnit(e) {
  changeUnit(props.row, unitChoices.value[Number(e.detail.value)])
  emit('changed')
}

function setQty(v) {
  if (props.row.gift) return emit('gift-qty', v)
  props.row.qty = toNumber(v, 0) || 0
  props.row.exact = null
  emit('changed')
}

function onQty(e) {
  // 没有修改时不重新取价
  if (e.detail.value !== '' && Number(e.detail.value) === Number(props.row.qty)) return
  setQty(e.detail.value)
}

/** 步进：减到 1 为止，不要的商品点右上角移除 */
function step(n) {
  emit('activate')
  if (n < 0 && !canMinus.value) return
  if (props.row.gift) return setQty(n < 0 ? Math.max(qty4(Number(props.row.qty) + n), 1) : qty4((Number(props.row.qty) || 0) + n))
  // 按基本数量加减一个录入单位，不受显示数量舍入的影响
  const ratio = ratioOf(props.row)
  setBaseQty(props.row, Math.max(baseQty(props.row) + n * ratio, n < 0 ? ratio : 0))
  emit('changed')
}

function onPrice(e) {
  const v = e.detail.value
  // 只是点进输入框又离开：仍按默认价带出，不算手工改价
  if (String(v) === String(props.row.price ?? '')) return
  const n = v === '' ? null : Number(v)
  props.row.price = Number.isFinite(n) && n >= 0 ? Math.round(n * 10000) / 10000 : null
  props.row.priceAuto = false
}

/** 税率 0 ~ 100，最多 2 位小数；清空为按默认 */
function onTaxRate(e) {
  const v = e.detail.value
  const n = v === '' ? null : Number(v)
  props.row.taxRate = Number.isFinite(n) && n >= 0 && n <= 100 ? Math.round(n * 100) / 100 : null
}
</script>

<style lang="scss">
@import './trade.scss';

.tl {
  padding: 24rpx 28rpx 12rpx;
  border-top: 1rpx solid $l-border;
  border-left: 6rpx solid transparent;
  /* 当前商品：扫描的序列号、库位记到这一行 */
  &--active {
    border-left-color: $l-primary;
    background: #f8fbff;
  }
  &__row {
    display: flex;
    align-items: flex-start;
  }
  &__main {
    flex: 1;
    min-width: 0;
    margin-left: 20rpx;
  }
  &__head {
    display: flex;
    align-items: flex-start;
  }
  &__name {
    flex: 1;
    min-width: 0;
    font-size: 28rpx;
    font-weight: 600;
    line-height: 40rpx;
    word-break: break-word;
  }
  &__gift {
    margin-right: 8rpx;
    padding: 2rpx 12rpx;
    border-radius: $l-radius-s;
    font-size: 22rpx;
    font-weight: 500;
    color: #0b7d4f;
    background: $l-success-soft;
  }
  /* 触控区向外扩大，不占行高 */
  &__remove {
    flex-shrink: 0;
    margin: -19rpx -19rpx -19rpx 0;
    padding: 19rpx;
  }
  &__code {
    margin-top: 4rpx;
    overflow: hidden;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__edit {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
    margin-top: 16rpx;
  }
  &__price {
    flex: 1;
    display: flex;
    align-items: center;
    min-width: 0;
    height: 72rpx;
    padding: 0 16rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__sign,
  &__unit {
    flex-shrink: 0;
    max-width: 90rpx;
    overflow: hidden;
    font-size: 24rpx;
    color: $l-text-3;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__price-input {
    flex: 1;
    min-width: 0;
    height: 72rpx;
    margin: 0 6rpx;
    font-size: 30rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__stepper {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__step {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 72rpx;
    height: 72rpx;
    &:active {
      opacity: 0.5;
    }
  }
  &__qty {
    width: 92rpx;
    height: 72rpx;
    font-size: 30rpx;
    font-weight: 600;
    font-family: $l-num;
    text-align: center;
  }
  &__fixed {
    flex-shrink: 0;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 72rpx;
  }
  &__meta {
    display: flex;
    align-items: center;
    min-height: 72rpx;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
  }
  &__meta-text {
    min-width: 0;
    word-break: break-word;
  }
  &__arrow {
    flex-shrink: 0;
    margin-left: 4rpx;
    transition: transform 0.2s;
    &--open {
      transform: rotate(180deg);
    }
  }
  &__amount {
    flex: 1;
    flex-shrink: 0;
    padding-left: 16rpx;
    font-size: 32rpx;
    font-weight: 600;
    font-family: $l-num;
    text-align: right;
    color: $l-text;
  }
  &__detail {
    margin: 4rpx 0 12rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
}
</style>
