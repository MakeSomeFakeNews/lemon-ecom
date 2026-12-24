<template>
  <RemoteSelect :value="value" multiple :fetch="async (p) => (await carrierOptions(p.keyword, p)).options" :fetch-by-ids="(ids) => partnersByIds('supplier', ids)"
                :to-label="(s) => `${s.code} ${s.name}`" :placeholder="$t('ecomRfq.rfq.suppliersPh')" @update:value="(v) => emit('update:value', v)" />
</template>

<script setup>
import RemoteSelect from '@/components/common/RemoteSelect.vue'
import { carrierOptions, partnersByIds } from '@/api/scm/partner'

/** 物流商多选：供应商中标记为物流公司的（还没有标记时列出全部） */
defineProps({ value: Array })
const emit = defineEmits(['update:value'])
</script>
