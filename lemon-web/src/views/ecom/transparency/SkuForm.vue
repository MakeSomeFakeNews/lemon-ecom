<template>
  <FormDrawer :drawer="drawer" :create-title="$t('ecomTransparency.list.add')" :edit-title="$t('ecomTransparency.list.edit')">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-form-item :label="$t('ecomTransparency.common.store')" name="storeId">
        <StoreSelect v-model:value="form.storeId" :platform="EcomPlatform.AMAZON" :disabled="isEdit" @change="form.listingId = undefined" />
      </a-form-item>
      <a-form-item :label="$t('ecomTransparency.common.sku')" name="listingId">
        <ListingSelect v-model:value="form.listingId" :store-id="form.storeId" :label="form.sellerSku" :disabled="isEdit" />
      </a-form-item>
      <a-form-item label="GTIN" name="gtin" :extra="$t('ecomTransparency.list.gtinExtra')">
        <a-input v-model:value="form.gtin" :maxlength="14" />
      </a-form-item>
      <a-form-item :label="$t('ecomTransparency.list.warnQty')" name="warnQty" :extra="$t('ecomTransparency.list.warnExtra')">
        <a-input-number v-model:value="form.warnQty" :min="0" :precision="0" class="full" />
      </a-form-item>
      <a-form-item :label="$t('common.field.status')" name="status">
        <a-switch :checked="form.status === STATUS_ENABLED" @change="(v) => (form.status = v ? STATUS_ENABLED : STATUS_DISABLED)" />
      </a-form-item>
      <a-form-item :label="$t('common.field.remark')" name="remark"><a-input v-model:value="form.remark" :maxlength="255" /></a-form-item>
    </a-form>
  </FormDrawer>
</template>

<script setup>
import FormDrawer from '@/components/FormDrawer.vue'
import ListingSelect from '@/components/ecom/ListingSelect.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { addTransparency, updateTransparency } from '@/api/ecom/transparency'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { EcomPlatform } from '@/constants/enums'
import { STATUS_DISABLED, STATUS_ENABLED } from '@/utils/constants'
import { t } from '@/locales'

/** 登记 / 修改透明计划 SKU：openCreate(storeId?)、openEdit(record) */
const emit = defineEmits(['success'])
const drawer = useFormDrawer({
  emptyForm: () => ({ id: undefined, storeId: undefined, listingId: undefined, sellerSku: undefined, gtin: '', warnQty: 0, status: STATUS_ENABLED, remark: '' }),
  create: addTransparency,
  update: updateTransparency,
  toPayload: (f) => ({ listingId: f.listingId, gtin: f.gtin || '', warnQty: f.warnQty || 0, status: f.status, remark: f.remark || undefined }),
  onSuccess: () => emit('success')
})
const { form, formRef, isEdit } = drawer
const required = (key) => ({ required: true, message: t('common.rule.required', { name: t(key) }) })
const rules = {
  storeId: [required('ecomTransparency.common.store')],
  listingId: [required('ecomTransparency.common.sku')],
  gtin: [{ pattern: /^$|^\d{8,14}$/, message: t('ecomTransparency.list.gtinRule') }]
}
defineExpose({ openCreate: (storeId) => drawer.openCreate({ storeId }), openEdit: drawer.openEdit })
</script>

<style scoped>
.full {
  width: 100%;
}
</style>
