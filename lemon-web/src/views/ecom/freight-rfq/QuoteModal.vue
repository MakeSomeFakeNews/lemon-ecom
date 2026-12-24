<template>
  <a-modal v-model:open="open" :title="$t('ecomRfq.quote.internalTitle', { name: supplier?.supplierName })" width="min(900px, 100vw)" :confirm-loading="saving" @ok="submit">
    <a-alert type="info" show-icon :message="$t('ecomRfq.quote.internalHint')" class="tip" />
    <QuoteEditor :quotes="quotes" :transport-modes="dict.ecom_transport_mode.map((d) => ({ value: d.value, label: d.label }))" :currencies="currencies" :divisor="divisor" />
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import QuoteEditor from './QuoteEditor.vue'
import { freightQuoteCurrencies, saveFreightQuotes } from '@/api/ecom/freightRfq'
import { useDict } from '@/composables/useDict'
import { newQuote, quoteError, quotePayload } from './rfq'

/** 内部代录报价：整体替换该物流商的报价。ref 调用 open(rfq, supplier) */
const emit = defineEmits(['done'])
const { t } = useI18n()
const dict = useDict('ecom_transport_mode')
const open = ref(false)
const saving = ref(false)
const supplier = ref()
const divisor = ref()
const quotes = ref([])
const currencies = ref([])
let rfqId

async function show(rfq, s) {
  rfqId = rfq.id
  supplier.value = s
  divisor.value = rfq.volumeDivisor
  const old = (rfq.quotes || []).filter((q) => q.rfqSupplierId === s.id).map((q) => Object.fromEntries(Object.keys(newQuote()).map((k) => [k, q[k] ?? undefined])))
  quotes.value = old.length ? old : [newQuote()]
  open.value = true
  currencies.value = await freightQuoteCurrencies()
}
async function submit() {
  const err = quoteError(quotes.value)
  if (err) return message.warning(err)
  saving.value = true
  try {
    await saveFreightQuotes(rfqId, supplier.value.id, quotes.value.map(quotePayload))
    message.success(t('common.msg.saveSuccess'))
    open.value = false
    emit('done')
  } finally {
    saving.value = false
  }
}
defineExpose({ open: show })
</script>

<style scoped>
.tip {
  margin-bottom: 12px;
}
</style>
