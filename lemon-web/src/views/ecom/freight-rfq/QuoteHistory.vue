<template>
  <a-card :bordered="false" class="page-card">
    <div class="filters">
      <CountryInput v-model:value="query.destCountry" :placeholder="$t('ecomRfq.rfq.destCountry')" class="filter" />
      <PartnerSelect v-model:value="query.supplierId" type="supplier" carrier allow-clear :placeholder="$t('ecomRfq.rfq.supplier')" class="filter" />
      <a-select v-model:value="query.transportMode" allow-clear :placeholder="$t('ecomRfq.quote.transportMode')" :options="dict.ecom_transport_mode.map((d) => ({ value: d.value, label: d.label }))" class="filter" />
      <a-button type="primary" @click="search">{{ $t('common.action.query') }}</a-button>
    </div>
    <QuoteTable :quotes="list" show-rfq :loading="loading" :pagination="pagination" @change="onTableChange" />
  </a-card>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import CountryInput from '@/components/ecom/CountryInput.vue'
import PartnerSelect from '@/components/scm/PartnerSelect.vue'
import QuoteTable from './QuoteTable.vue'
import { freightQuoteHistory } from '@/api/ecom/freightRfq'
import { useDict } from '@/composables/useDict'
import { useTable } from '@/composables/useTable'

/** 历史报价：按目的国、物流商、运输方式查询，供询价时参考 */
const dict = useDict('ecom_transport_mode')
const query = reactive({ destCountry: undefined, supplierId: undefined, transportMode: undefined })
const { list, loading, pagination, load, search, onTableChange } = useTable(freightQuoteHistory, query)
onMounted(load)
</script>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
}
.filter {
  width: 200px;
}
</style>
