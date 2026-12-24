<template>
  <l-popup :show="show" :title="t('trade.form.more')" @update:show="close">
    <slot />
    <picker mode="date" :value="bizDate" @change="onDate">
      <view class="td-cell">
        <text class="td-cell__label">{{ dateLabel }}</text>
        <text class="td-cell__value">{{ bizDate }}</text>
        <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
      </view>
    </picker>
    <!-- 发票类型：选择后明细税率统一调整为该税率，可逐行再改 -->
    <picker :range="kinds" range-key="label" :value="kindIndex" @change="onKind">
      <view class="td-cell">
        <text class="td-cell__label">{{ t('wms.sale.invoiceKind') }}</text>
        <text class="td-cell__value" :class="{ 'td-cell__value--muted': !kindIndex }">{{ kindLabel }}</text>
        <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
      </view>
    </picker>
    <view class="td-cell">
      <text class="td-cell__label">{{ t('common.remark') }}</text>
      <input class="td-cell__input" :value="remark" maxlength="255" :placeholder="t('wms.sale.optional')" placeholder-style="color:#b6bfcc" @input="onRemark" />
    </view>
    <slot name="after" />
    <template #footer>
      <view class="mp-done" @click="close">{{ t('trade.form.done') }}</view>
    </template>
  </l-popup>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from '@/locales'

/**
 * 开单的「更多信息」弹层：日期、发票类型、备注（销售、采购共用），其他字段放默认插槽（日期之前）或 after 插槽（备注之后）。
 * 弹层关闭时内容会销毁，字段的值都由页面保存
 */
const props = defineProps({
  show: Boolean,
  bizDate: String,
  dateLabel: String,
  remark: String,
  /** 发票类型选项 [{ value, label }]，第一项为不指定 */
  kinds: { type: Array, default: () => [] },
  kindIndex: { type: Number, default: 0 }
})
const emit = defineEmits(['update:show', 'update:remark', 'date', 'kind'])
const { t } = useI18n()
const kindLabel = computed(() => props.kinds[props.kindIndex]?.label || '')

const close = () => emit('update:show', false)
const onDate = (e) => emit('date', e.detail.value)
const onKind = (e) => emit('kind', Number(e.detail.value))
const onRemark = (e) => emit('update:remark', e.detail.value)
</script>

<style lang="scss">
@import './trade.scss';

.mp-done {
  flex: 1;
  height: 88rpx;
  border-radius: $l-radius-m;
  font-size: 30rpx;
  font-weight: 600;
  line-height: 88rpx;
  text-align: center;
  color: #fff;
  background: $l-primary;
  &:active {
    opacity: 0.85;
  }
}
</style>
