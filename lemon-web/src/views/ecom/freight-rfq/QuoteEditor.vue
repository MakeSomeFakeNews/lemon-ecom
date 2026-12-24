<template>
  <div>
    <div v-for="(q, i) in quotes" :key="i" class="quote">
      <div class="quote-head">
        <b>{{ $t('ecomRfq.quote.channelNo', { n: i + 1 }) }}</b>
        <a-button v-if="!disabled && quotes.length > 1" type="link" danger size="small" @click="quotes.splice(i, 1)">
          <template #icon><DeleteOutlined /></template>{{ $t('common.action.delete') }}
        </a-button>
      </div>
      <a-form layout="vertical" :disabled="disabled">
        <a-row :gutter="12">
          <a-col :xs="24" :sm="12" :md="8"><a-form-item :label="$t('ecomRfq.quote.channelName')" required><a-input v-model:value="q.channelName" :maxlength="64" /></a-form-item></a-col>
          <a-col :xs="12" :sm="12" :md="8"><a-form-item :label="$t('ecomRfq.quote.transportMode')"><a-select v-model:value="q.transportMode" allow-clear :options="transportModes" /></a-form-item></a-col>
          <a-col :xs="12" :sm="12" :md="8"><a-form-item :label="$t('ecomRfq.quote.chargeMode')" required><a-select v-model:value="q.chargeMode" :options="chargeModes" /></a-form-item></a-col>
          <a-col :xs="12" :sm="8" :md="6">
            <a-form-item :label="q.chargeMode === FreightChargeMode.PER_SHIPMENT ? $t('ecomRfq.quote.shipmentPrice') : $t('ecomRfq.quote.unitPrice')" required>
              <a-input-number v-model:value="q.unitPrice" :min="0" :max="99999999" :precision="4" class="full" />
            </a-form-item>
          </a-col>
          <a-col :xs="12" :sm="8" :md="6"><a-form-item :label="$t('ecomRfq.quote.surcharge')"><a-input-number v-model:value="q.surcharge" :min="0" :max="99999999" :precision="2" class="full" /></a-form-item></a-col>
          <a-col :xs="12" :sm="8" :md="6"><a-form-item :label="$t('ecomRfq.quote.currency')" required><a-select v-model:value="q.currency" :options="currencies.map((c) => ({ value: c, label: c }))" /></a-form-item></a-col>
          <a-col v-if="q.chargeMode === FreightChargeMode.PER_VOLUME_KG" :xs="12" :sm="8" :md="6">
            <a-form-item :label="$t('ecomRfq.quote.volumeDivisor')"><a-input-number v-model:value="q.volumeDivisor" :min="1000" :max="10000" :precision="0" :placeholder="String(divisor || '')" class="full" /></a-form-item>
          </a-col>
          <a-col :xs="24" :sm="8" :md="6">
            <a-form-item :label="$t('ecomRfq.quote.daysRange')">
              <div class="days">
                <a-input-number v-model:value="q.daysMin" :min="0" :max="365" :precision="0" /><span>~</span><a-input-number v-model:value="q.daysMax" :min="0" :max="365" :precision="0" />
              </div>
            </a-form-item>
          </a-col>
          <a-col :xs="12" :sm="8" :md="6"><a-form-item :label="$t('ecomRfq.quote.validUntil')"><a-date-picker v-model:value="q.validUntil" value-format="YYYY-MM-DD" class="full" /></a-form-item></a-col>
          <a-col :xs="24" :md="12"><a-form-item :label="$t('common.field.remark')"><a-input v-model:value="q.remark" :maxlength="255" /></a-form-item></a-col>
        </a-row>
      </a-form>
    </div>
    <a-button v-if="!disabled" type="dashed" block :disabled="quotes.length >= max" @click="quotes.push(newQuote(quotes.at(-1)?.currency))">
      <template #icon><PlusOutlined /></template>{{ $t('ecomRfq.quote.addChannel') }}
    </a-button>
  </div>
</template>

<script setup>
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue'
import { FreightChargeMode } from '@/constants/enums'
import { t } from '@/locales'
import { newQuote } from './rfq'

/** 多个渠道的报价编辑：物流商免登录页面与内部代录共用（计费方式的名称取语言包，不依赖登录后才能读取的字典）。直接修改 quotes 数组 */
defineProps({
  quotes: { type: Array, required: true },
  transportModes: { type: Array, default: () => [] },
  currencies: { type: Array, default: () => [] },
  /** 询价单的体积重系数（占位提示） */
  divisor: Number,
  max: { type: Number, default: 10 },
  disabled: Boolean
})
const chargeModes = Object.values(FreightChargeMode).map((v) => ({ value: v, label: t(`ecomRfq.chargeMode.${v}`) }))
</script>

<style scoped>
.quote {
  padding: 12px 16px 0;
  margin-bottom: 12px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
}
.quote-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
}
.quote :deep(.ant-form-item) {
  margin-bottom: 12px;
}
.full {
  width: 100%;
}
.days {
  display: flex;
  align-items: center;
  gap: 6px;
}
</style>
