<template>
  <div class="table-page">
    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar v-model:size="size" v-model:checked="checked" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:vatInvoice:profile'" type="primary" @click="drawer.openCreate()">
          <template #icon><PlusOutlined /></template>{{ $t('ecomVat.profile.add') }}
        </a-button>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="false" :scroll="{ x: scrollX, y: '100%' }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'marketplace'"><DictTag type="ecom_marketplace" :value="record.marketplace" /></template>
          <template v-else-if="column.key === 'storeName'">{{ record.storeName || $t('ecomVat.profile.allStores') }}</template>
          <template v-else-if="column.key === 'nextInvoice'">{{ nextNo(record.invoicePrefix, record.invoiceSeq) }}</template>
          <template v-else-if="column.key === 'nextCredit'">{{ nextNo(record.creditPrefix, record.creditSeq) }}</template>
          <template v-else-if="column.key === 'status'"><DictTag type="sys_common_status" :value="record.status" /></template>
          <template v-else-if="column.key === 'action'">
            <TableActions
              :actions="[
                { type: 'edit', perm: 'ecom:vatInvoice:profile', onClick: () => drawer.openEdit(record) },
                { type: 'delete', perm: 'ecom:vatInvoice:profile', confirm: $t('ecomVat.profile.deleteConfirm'), onClick: () => remove(record.id) }
              ]"
            />
          </template>
        </template>
      </a-table>
    </a-card>

    <FormDrawer :drawer="drawer" :create-title="$t('ecomVat.profile.add')" :edit-title="$t('ecomVat.profile.edit')">
      <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
        <a-form-item :label="$t('ecomVat.common.marketplace')" name="marketplace">
          <a-select v-model:value="form.marketplace" :options="optionsWithCurrent(dict.ecom_marketplace, form.marketplace)" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.common.store')" name="storeId" :extra="$t('ecomVat.profile.storeExtra')">
          <StoreSelect v-model:value="form.storeId" :placeholder="$t('ecomVat.profile.allStores')" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.profile.legalName')" name="legalName"><a-input v-model:value="form.legalName" :maxlength="128" /></a-form-item>
        <a-form-item :label="$t('ecomVat.common.vatNo')" name="vatNo"><a-input v-model:value="form.vatNo" :maxlength="20" placeholder="DE123456789" /></a-form-item>
        <a-form-item :label="$t('ecomVat.profile.address')" name="address"><a-textarea v-model:value="form.address" :maxlength="255" :rows="2" /></a-form-item>
        <a-row :gutter="16">
          <a-col :span="12">
            <a-form-item :label="$t('ecomVat.profile.invoicePrefix')" name="invoicePrefix"><a-input v-model:value="form.invoicePrefix" :maxlength="16" placeholder="DE-INV-" /></a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item :label="$t('ecomVat.profile.invoiceSeq')" name="invoiceSeq"><a-input-number v-model:value="form.invoiceSeq" :min="0" :precision="0" class="full" /></a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item :label="$t('ecomVat.profile.creditPrefix')" name="creditPrefix"><a-input v-model:value="form.creditPrefix" :maxlength="16" placeholder="DE-CN-" /></a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item :label="$t('ecomVat.profile.creditSeq')" name="creditSeq"><a-input-number v-model:value="form.creditSeq" :min="0" :precision="0" class="full" /></a-form-item>
          </a-col>
        </a-row>
        <div class="tip">{{ $t('ecomVat.profile.seqTip') }}</div>
        <a-form-item :label="$t('ecomVat.profile.note')" name="note"><a-textarea v-model:value="form.note" :maxlength="500" :rows="2" /></a-form-item>
        <a-form-item :label="$t('common.field.status')" name="status">
          <a-switch :checked="form.status === STATUS_ENABLED" @change="(v) => (form.status = v ? STATUS_ENABLED : STATUS_DISABLED)" />
        </a-form-item>
      </a-form>
    </FormDrawer>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import FormDrawer from '@/components/FormDrawer.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { addVatProfile, deleteVatProfile, listVatProfiles, updateVatProfile } from '@/api/ecom/vatInvoice'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { STATUS_DISABLED, STATUS_ENABLED } from '@/utils/constants'
import { optionsWithCurrent } from '@/utils/dict'
import { t } from '@/locales'

/** 各站点的卖家税号、开票抬头与发票号规则 */
const dict = useDict('ecom_marketplace')
const nextNo = (prefix, seq) => prefix + String((seq || 0) + 1).padStart(6, '0')
const columns = [
  { title: t('ecomVat.common.marketplace'), key: 'marketplace', width: 100 },
  { title: t('ecomVat.common.store'), key: 'storeName', width: 150, ellipsis: true },
  { title: t('ecomVat.profile.legalName'), dataIndex: 'legalName', width: 200, ellipsis: true },
  { title: t('ecomVat.common.vatNo'), dataIndex: 'vatNo', width: 140 },
  { title: t('ecomVat.profile.address'), dataIndex: 'address', width: 240, ellipsis: true },
  { title: t('ecomVat.profile.nextInvoice'), key: 'nextInvoice', width: 170 },
  { title: t('ecomVat.profile.nextCredit'), key: 'nextCredit', width: 170 },
  { title: t('common.field.status'), key: 'status', width: 80 },
  actionColumn(2)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-vat-profile')
const size = ref('middle')
const list = ref([])
const loading = ref(false)
async function load() {
  loading.value = true
  try {
    list.value = (await listVatProfiles()) || []
  } finally {
    loading.value = false
  }
}
onMounted(load)
const remove = useAction(deleteVatProfile, { successKey: 'common.msg.deleteSuccess', reload: () => load() })

const FIELDS = ['marketplace', 'storeId', 'legalName', 'vatNo', 'address', 'invoicePrefix', 'creditPrefix', 'note']
const drawer = useFormDrawer({
  emptyForm: () => ({ id: undefined, ...Object.fromEntries(FIELDS.map((f) => [f, undefined])), invoiceSeq: 0, creditSeq: 0, status: STATUS_ENABLED }),
  create: addVatProfile,
  update: updateVatProfile,
  toPayload: (f) => ({ ...Object.fromEntries(FIELDS.map((k) => [k, f[k] || undefined])), invoiceSeq: f.invoiceSeq || 0, creditSeq: f.creditSeq || 0, status: f.status }),
  onSuccess: load
})
const { form, formRef } = drawer
const required = (key) => ({ required: true, message: t('common.rule.required', { name: t(key) }) })
const prefix = { pattern: /^[A-Za-z0-9/_-]{1,16}$/, message: t('ecomVat.profile.prefixRule') }
const rules = {
  marketplace: [required('ecomVat.common.marketplace')],
  legalName: [required('ecomVat.profile.legalName')],
  vatNo: [required('ecomVat.common.vatNo'), { pattern: /^[A-Za-z0-9]{4,20}$/, message: t('ecomVat.profile.vatNoRule') }],
  address: [required('ecomVat.profile.address')],
  invoicePrefix: [required('ecomVat.profile.invoicePrefix'), prefix],
  creditPrefix: [required('ecomVat.profile.creditPrefix'), prefix]
}
</script>

<style scoped>
.full {
  width: 100%;
}
.tip {
  margin: -8px 0 16px;
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
