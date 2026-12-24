<template>
  <a-modal v-model:open="visible" :title="$t('ecomVat.credit.transactionId')" :confirm-loading="saving" @ok="submit">
    <a-input v-model:value="value" :maxlength="64" />
    <div class="tip">{{ $t('ecomVat.credit.transactionExtra') }}</div>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { saveVatTransaction } from '@/api/ecom/vatInvoice'
import { useAction } from '@/composables/useAction'

/** 补充贷项发票的亚马逊交易号：open(发票) */
const emit = defineEmits(['success'])
const visible = ref(false)
const saving = ref(false)
const value = ref('')
let id = null
const save = useAction(saveVatTransaction, {
  successKey: 'common.msg.saveSuccess',
  loading: saving,
  reload: () => {
    visible.value = false
    emit('success')
  }
})
const submit = () => save(id, value.value.trim())
function open(record) {
  id = record.id
  value.value = record.transactionId || ''
  visible.value = true
}
defineExpose({ open })
</script>

<style scoped>
.tip {
  margin-top: 6px;
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
