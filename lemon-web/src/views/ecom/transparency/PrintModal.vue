<template>
  <a-modal v-model:open="visible" :title="$t('ecomTransparency.print.titleOf', { sku: sku?.sellerSku || '' })" :ok-text="$t('ecomTransparency.print.ok')" :confirm-loading="saving" @ok="submit">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-form-item :label="$t('ecomTransparency.print.qty')" name="qty" :extra="$t('ecomTransparency.print.rest', { n: sku?.availableQty || 0 })">
        <a-input-number v-model:value="form.qty" :min="1" :max="max" :precision="0" class="full" />
      </a-form-item>
      <a-form-item :label="$t('ecomTransparency.print.remark')" name="remark">
        <a-input v-model:value="form.remark" :maxlength="255" :placeholder="$t('ecomTransparency.print.remarkPh')" />
      </a-form-item>
      <a-alert type="warning" show-icon :message="$t('ecomTransparency.print.tip')" />
    </a-form>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { allocateTransparency } from '@/api/ecom/transparency'
import { t } from '@/locales'
import { printTransparency } from './codes'

/** 按数量分配透明码并打印标签：open(SKU)，@success 后刷新列表 */
const emit = defineEmits(['success'])
const visible = ref(false)
const saving = ref(false)
const sku = ref(null)
const formRef = ref()
const form = ref({})
const max = computed(() => Math.min(2000, sku.value?.availableQty || 1))
const rules = { qty: [{ required: true, message: t('common.rule.required', { name: t('ecomTransparency.print.qty') }) }] }

function open(record) {
  sku.value = record
  form.value = { qty: undefined, remark: '' }
  visible.value = true
}
async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    const labels = await allocateTransparency({ skuId: sku.value.id, qty: form.value.qty, remark: form.value.remark || undefined })
    visible.value = false
    emit('success')
    await printTransparency(labels)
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
