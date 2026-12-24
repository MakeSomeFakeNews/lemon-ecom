<template>
  <a-table row-key="id" size="small" :columns="columns" :data-source="quotes" :pagination="pagination" :loading="loading" :scroll="{ x: scrollX }"
           :row-class-name="(q) => (q.awarded ? 'awarded-row' : '')" :locale="{ emptyText: $t('ecomRfq.quote.empty') }" @change="(p) => emit('change', p)">
    <template #bodyCell="{ column, record, index }">
      <template v-if="column.key === 'supplier'">
        <a-tag v-if="record.awarded" color="green">{{ $t('ecomRfq.quote.awarded') }}</a-tag>
        <a-tag v-else-if="!showRfq && index === 0 && !record.rateMissing" color="blue">{{ $t('ecomRfq.quote.lowest') }}</a-tag>{{ record.supplierName }}
      </template>
      <template v-else-if="column.key === 'channel'">
        <div>{{ record.channelName }}</div>
        <DictTag v-if="record.transportMode" type="ecom_transport_mode" :value="record.transportMode" />
      </template>
      <template v-else-if="column.key === 'dest'">
        <div>{{ [record.destCountry, record.destWarehouse].filter(Boolean).join(' · ') }}</div>
        <div class="sub-text">{{ qty(record.weight, 3) }} kg{{ record.volume != null ? ` · ${qty(record.volume)} m³` : '' }}</div>
      </template>
      <DictTag v-else-if="column.key === 'chargeMode'" type="ecom_freight_charge_mode" :value="record.chargeMode" />
      <template v-else-if="column.key === 'unitPrice'">{{ unitPriceText(record) }}</template>
      <template v-else-if="column.key === 'totalBase'">
        <span v-if="record.rateMissing" class="warn">{{ $t('ecomRfq.quote.rateMissing', { currency: record.currency }) }}</span>
        <template v-else>
          <b>{{ money(record.totalBase) }}</b>
          <div v-if="record.currency !== BASE_CURRENCY" class="sub-text">{{ money(record.totalFc) }} {{ record.currency }} × {{ Number(record.exchangeRate) }}</div>
        </template>
      </template>
      <template v-else-if="column.key === 'days'">{{ daysText(record) }}</template>
      <template v-else-if="column.key === 'validUntil'"><span :class="{ warn: record.expired }">{{ record.validUntil || '-' }}</span></template>
      <DictTag v-else-if="column.key === 'source'" type="ecom_freight_quote_source" :value="record.source" />
      <slot v-else-if="column.key === 'action'" name="action" :record="record" />
    </template>
  </a-table>
</template>

<script setup>
import { computed, useSlots } from 'vue'
import { useI18n } from 'vue-i18n'
import DictTag from '@/components/DictTag.vue'
import { BASE_CURRENCY } from '@/components/fin/currency'
import { sumWidth } from '@/composables/useColumns'
import { money, qty } from '@/utils/number'
import { daysText, unitPriceText } from './rfq'

/** 报价比较表：折算本位币总价、单公斤价、时效；showRfq 显示询价单与货物信息（历史报价）。#action 插槽为行操作（传入时才有操作列） */
const props = defineProps({
  quotes: { type: Array, default: () => [] },
  showRfq: Boolean,
  pagination: { type: [Object, Boolean], default: false },
  loading: Boolean
})
const emit = defineEmits(['change'])
const slots = useSlots()
const { t } = useI18n()
const columns = computed(() => [
  ...(props.showRfq ? [{ title: t('ecomRfq.rfq.rfqNo'), dataIndex: 'rfqNo', width: 150 }, { title: t('ecomRfq.rfq.dest'), key: 'dest', width: 180 }] : []),
  { title: t('ecomRfq.rfq.supplier'), key: 'supplier', width: 220 },
  { title: t('ecomRfq.quote.channelName'), key: 'channel', width: 150 },
  { title: t('ecomRfq.quote.chargeMode'), key: 'chargeMode', width: 170 },
  { title: t('ecomRfq.quote.unitPrice'), key: 'unitPrice', width: 140, align: 'right' },
  { title: t('ecomRfq.quote.surcharge'), dataIndex: 'surcharge', width: 100, align: 'right', customRender: ({ text }) => money(text) },
  { title: t('ecomRfq.quote.chargeWeight'), dataIndex: 'chargeWeight', width: 100, align: 'right', customRender: ({ text }) => qty(text, 3) },
  { title: t('ecomRfq.quote.totalBase'), key: 'totalBase', width: 170, align: 'right' },
  { title: t('ecomRfq.quote.perKg'), dataIndex: 'perKgBase', width: 110, align: 'right', customRender: ({ text }) => qty(text) },
  { title: t('ecomRfq.quote.daysTitle'), key: 'days', width: 110 },
  { title: t('ecomRfq.quote.validUntil'), key: 'validUntil', width: 110 },
  { title: t('ecomRfq.quote.source'), key: 'source', width: 110 },
  { title: t('common.field.remark'), dataIndex: 'remark', width: 180, ellipsis: true },
  ...(slots.action ? [{ title: t('common.action.operation'), key: 'action', width: 90, fixed: 'right', align: 'center' }] : [])
])
const scrollX = computed(() => sumWidth(columns.value))
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.warn {
  color: var(--status-critical);
}
:deep(.awarded-row > td) {
  font-weight: 500;
}
</style>
