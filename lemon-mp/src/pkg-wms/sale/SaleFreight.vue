<template>
  <!-- 运费（与 Web 端销售出库一致）：本公司承担 / 代垫运费（客户承担），付给承运商现付（选付款账户，生成费用支出单）或月结（选承运商，生成应付） -->
  <view>
    <view class="td-cell" :class="{ 'td-cell--last': !hasFreight }">
      <text class="td-cell__label">{{ t('wms.sale.freight') }}</text>
      <input class="td-cell__input" :value="amountText" type="digit" :placeholder="t('wms.sale.optional')" placeholder-style="color:#b6bfcc" @input="onAmount" @blur="onAmountBlur" />
    </view>
    <view v-if="hasFreight" class="freight">
      <picker :range="bearerLabels" :value="bearerIndex" @change="onBearer">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.freightBearer') }}</text>
          <text class="td-cell__value">{{ bearerLabels[bearerIndex] }}</text>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </picker>
      <picker :range="settleLabels" :value="settleIndex" @change="onSettle">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.freightSettle') }}</text>
          <text class="td-cell__value">{{ settleLabels[settleIndex] }}</text>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </picker>
      <picker v-if="isCash" :range="freight.accounts" range-key="label" :value="accountIndex" @change="onAccount">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.freightAccount') }}</text>
          <text class="td-cell__value" :class="{ 'td-cell__value--warn': !accountLabel }">{{ accountLabel || t('common.pleaseSelect') }}</text>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </picker>
      <view class="td-cell td-cell--last" @click="emit('carrier')">
        <text class="td-cell__label">{{ t('wms.sale.freightCarrier') }}</text>
        <text class="td-cell__value" :class="{ 'td-cell__value--muted': !freight.carrier && isCash, 'td-cell__value--warn': !freight.carrier && !isCash }">{{ carrierText }}</text>
        <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
      </view>
    </view>
    <view v-if="hasFreight" class="freight__hint">{{ hint }}</view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { FreightBearer, FreightSettle } from '@web/constants/enums'

/** 运费录入（「更多信息」弹层中）：直接修改 freight（见 freight.js 的 useFreight），carrier 事件由页面打开承运商选择 */
const props = defineProps({ freight: { type: Object, required: true } })
const emit = defineEmits(['carrier'])
const { t } = useI18n()
const BEARERS = [FreightBearer.COMPANY, FreightBearer.CUSTOMER]
const SETTLES = [FreightSettle.CASH, FreightSettle.MONTHLY]

const hasFreight = computed(() => props.freight.amount > 0)
const isCash = computed(() => props.freight.settle === FreightSettle.CASH)
const bearerLabels = computed(() => BEARERS.map((b) => t(`wms.sale.freightBearers.${b}`)))
const bearerIndex = computed(() => Math.max(0, BEARERS.indexOf(props.freight.bearer)))
const settleLabels = computed(() => SETTLES.map((s) => t(`wms.sale.freightSettles.${s}`)))
const settleIndex = computed(() => Math.max(0, SETTLES.indexOf(props.freight.settle)))
const accountIndex = computed(() => Math.max(0, props.freight.accounts.findIndex((a) => a.id === props.freight.accountId)))
const accountLabel = computed(() => props.freight.accounts.find((a) => a.id === props.freight.accountId)?.label)
const carrierText = computed(() => props.freight.carrier?.title || (isCash.value ? t('wms.sale.optional') : t('common.pleaseSelect')))
const hint = computed(() => {
  if (props.freight.bearer === FreightBearer.CUSTOMER) return isCash.value ? t('wms.sale.freightHintCustomerCash') : t('wms.sale.freightHintCustomerMonthly')
  return isCash.value ? t('wms.sale.freightHintCompanyCash') : t('wms.sale.freightHintCompanyMonthly')
})

/** 输入框的文字：输入过程中（如 12.）保持原样，离开时按金额整理 */
const amountText = ref(props.freight.amount > 0 ? String(props.freight.amount) : '')
function onAmount(e) {
  amountText.value = e.detail.value
  const n = Number(e.detail.value)
  props.freight.amount = Number.isFinite(n) && n > 0 ? Math.round(n * 100) / 100 : 0
}
function onAmountBlur() {
  amountText.value = props.freight.amount > 0 ? String(props.freight.amount) : ''
}

const onBearer = (e) => (props.freight.bearer = BEARERS[e.detail.value])
const onSettle = (e) => (props.freight.settle = SETTLES[e.detail.value])
const onAccount = (e) => (props.freight.accountId = props.freight.accounts[e.detail.value]?.id || null)
</script>

<style lang="scss">
@import '../components/trade.scss';

.freight {
  padding: 0 24rpx;
  border-radius: $l-radius-m;
  background: $l-fill;
  &__hint {
    margin-top: 12rpx;
    font-size: 24rpx;
    line-height: 36rpx;
    color: $l-text-3;
  }
}
</style>
