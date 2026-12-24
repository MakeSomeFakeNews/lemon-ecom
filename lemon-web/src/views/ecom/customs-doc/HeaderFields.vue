<template>
  <a-row :gutter="16">
    <a-col v-for="f in fields" :key="f.key" v-bind="f.wide ? { xs: 24, lg: 12 } : { xs: 24, sm: 12, lg: 6 }">
      <a-form-item :label="$t(`ecomCustoms.doc.${f.key}`)" :name="f.key">
        <a-select v-if="f.dict" v-model:value="model[f.key]" allow-clear :options="dict[f.dict].map((d) => ({ value: d.value, label: d.label }))" />
        <a-input v-else v-model:value="model[f.key]" :maxlength="f.max" />
      </a-form-item>
    </a-col>
  </a-row>
</template>

<script setup>
import { useDict } from '@/composables/useDict'

/** 报关单据表头字段：生成、修改共用。model 为表单对象（直接修改其属性） */
defineProps({ model: { type: Object, required: true } })
const dict = useDict('ecom_trade_mode', 'ecom_deal_term', 'ecom_transport_mode')
const fields = [
  { key: 'shipperName', max: 128 },
  { key: 'shipperCode', max: 32 },
  { key: 'consigneeName', max: 128 },
  { key: 'contractNo', max: 64 },
  { key: 'consigneeAddress', max: 255, wide: true },
  { key: 'exportPort', max: 64 },
  { key: 'broker', max: 128 },
  { key: 'tradeMode', dict: 'ecom_trade_mode' },
  { key: 'dealTerm', dict: 'ecom_deal_term' },
  { key: 'transportMode', dict: 'ecom_transport_mode' },
  { key: 'transportNo', max: 64 },
  { key: 'packageType', max: 32 },
  { key: 'remark', max: 255, wide: true }
]
</script>
