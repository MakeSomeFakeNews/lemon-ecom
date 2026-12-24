<template>
  <RemoteSelect :value="value" :label="label" :fetch="fetch" :to-label="toLabel" :disabled="disabled" :dropdown-width="420" :placeholder="$t('ecomRfq.rfq.inboundPh')"
                @update:value="(v) => emit('update:value', v)" @select="(i) => emit('select', i)" />
</template>

<script setup>
import RemoteSelect from '@/components/common/RemoteSelect.vue'
import { pageEcomInbound } from '@/api/ecom/inbound'
import { getShipmentPlan } from '@/api/ecom/shipmentPlan'
import { InboundStatus } from '@/constants/enums'

/** 头程货件下拉：planId 只列该发货计划生成的货件；usable 只列可以写回费用的（草稿、已发运），否则排除已取消的 */
const props = defineProps({ value: Number, label: String, planId: Number, disabled: Boolean, usable: Boolean })
const emit = defineEmits(['update:value', 'select'])
const toLabel = (i) => [i.docNo, i.storeName, i.toWarehouseName].filter(Boolean).join(' · ')
const allowed = (i) => (props.usable ? [InboundStatus.DRAFT, InboundStatus.SHIPPED].includes(i.status) : i.status !== InboundStatus.CANCELLED)
async function fetch(p) {
  if (props.planId) return p.current > 1 ? [] : ((await getShipmentPlan(props.planId)).inbounds || []).filter(allowed)
  const res = await pageEcomInbound(p)
  return { ...res, records: res.records.filter(allowed) }
}
</script>
