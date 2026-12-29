<template>
  <a-modal v-model:open="visible" :title="$t('ecomVat.credit.titleOf', { no: invoice?.invoiceNo || '' })" :confirm-loading="saving" @ok="submit">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-form-item v-if="returns.length" :label="$t('ecomVat.credit.return')" name="returnId">
        <a-select v-model:value="form.returnId" allow-clear :options="returns" @change="onReturn" />
      </a-form-item>
      <a-form-item :label="$t('ecomVat.credit.amount', { currency: invoice?.currency || '' })" name="amount" :extra="$t('ecomVat.credit.rest', { n: money(rest) })">
        <a-input-number v-model:value="form.amount" :min="0.01" :max="rest" :precision="2" class="full" />
      </a-form-item>
      <a-form-item :label="$t('ecomVat.credit.reason')" name="reason" :extra="$t('ecomVat.credit.reasonExtra')">
        <a-input v-model:value="form.reason" :maxlength="255" />
      </a-form-item>
      <a-form-item v-if="invoice?.platform === EcomPlatform.AMAZON" :label="$t('ecomVat.credit.transactionId')" name="transactionId" :extra="$t('ecomVat.credit.transactionExtra')">
        <a-input v-model:value="form.transactionId" :maxlength="64" />
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { message } from 'ant-design-vue'
import { creditVatInvoice } from '@/api/ecom/vatInvoice'
import { pageEcomReturn } from '@/api/ecom/return'
import { EcomPlatform } from '@/constants/enums'
import { useUserStore } from '@/store/user'
import { money, round2 } from '@/utils/number'
import { t } from '@/locales'
import { useLatest } from '@/composables/useLatest'

/** 开贷项发票：open(发票)，@success 后刷新列表 */
const emit = defineEmits(['success'])
const userStore = useUserStore()
const visible = ref(false)
const saving = ref(false)
const formRef = ref()
const invoice = ref(null)
const form = ref({})
const returns = ref([])
const rest = computed(() => (invoice.value ? round2(Number(invoice.value.grossAmount) - Number(invoice.value.creditedAmount || 0)) : 0))
const rules = { amount: [{ required: true, message: t('common.rule.required', { name: t('ecomVat.common.gross') }) }] }

const latestOpen = useLatest()
async function open(record) {
  const isCurrent = latestOpen.begin()
  invoice.value = record
  form.value = { returnId: undefined, amount: undefined, reason: undefined, transactionId: undefined }
  returns.value = []
  visible.value = true
  if (userStore.hasPerm('ecom:return:list')) {
    const res = await pageEcomReturn({ current: 1, size: 20, storeId: record.storeId, keyword: record.platformOrderNo })
    if (!isCurrent()) return
    returns.value = (res?.records || []).filter((r) => r.orderId === record.orderId).map((r) => ({ value: r.id, label: `${r.docNo} · ${r.currency} ${money(r.refundAmount)}`, amount: r.refundAmount }))
  }
}
function onReturn(_, option) {
  if (option?.amount) form.value.amount = Math.min(Number(option.amount), rest.value)
}
async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    await creditVatInvoice({ invoiceId: invoice.value.id, ...form.value, reason: form.value.reason || undefined, transactionId: form.value.transactionId || undefined })
    message.success(t('ecomVat.credit.done'))
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.full {
  width: 100%;
}
</style>
