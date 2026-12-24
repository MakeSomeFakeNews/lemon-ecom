<template>
  <a-modal v-model:open="visible" :title="$t('ecomFbaInbound.address.title')" width="min(960px, 100vw)" :footer="null">
    <div class="toolbar">
      <span class="sub-text">{{ $t('ecomFbaInbound.address.hint') }}</span>
      <a-button v-perm="'ecom:fbaInbound:address'" type="primary" size="small" @click="drawer.openCreate({ isDefault: list.length ? 0 : 1 })">
        <template #icon><PlusOutlined /></template>{{ $t('common.action.add') }}
      </a-button>
    </div>
    <a-table row-key="id" size="small" :columns="columns" :data-source="list" :loading="loading" :pagination="false" :scroll="{ y: 400 }">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'alias'">
          {{ record.alias }}
          <a-tag v-if="record.isDefault === 1" color="blue" :bordered="false">{{ $t('ecomFbaInbound.address.default') }}</a-tag>
          <a-tag v-if="record.status === STATUS_DISABLED" :bordered="false">{{ $t('common.action.disable') }}</a-tag>
        </template>
        <template v-else-if="column.key === 'contact'">{{ record.contactName }}<div class="sub-text">{{ record.phone }}</div></template>
        <template v-else-if="column.key === 'address'">{{ addressText(record) }}</template>
        <template v-else-if="column.key === 'action'">
          <TableActions :actions="[
            { type: 'edit', perm: 'ecom:fbaInbound:address', onClick: () => drawer.openEdit(record) },
            { type: 'delete', perm: 'ecom:fbaInbound:address', confirm: $t('ecomFbaInbound.address.deleteConfirm', { name: record.alias }), onClick: () => remove(record.id) }
          ]" />
        </template>
      </template>
    </a-table>

    <FormDrawer :drawer="drawer" :create-title="$t('ecomFbaInbound.address.add')" :edit-title="$t('ecomFbaInbound.address.edit')">
      <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
        <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.address.english')" />
        <a-row :gutter="16">
          <a-col v-for="f in FIELDS" :key="f.name" :xs="24" :sm="f.full ? 24 : 12">
            <a-form-item :label="$t(`ecomFbaInbound.address.${f.name}`)" :name="f.name">
              <a-input v-model:value="form[f.name]" :maxlength="f.max" :placeholder="f.ph" />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item :label="$t('ecomFbaInbound.address.warehouseId')" name="warehouseId" :tooltip="$t('ecomFbaInbound.address.warehouseHint')">
              <WarehouseSelect v-model:value="form.warehouseId" />
            </a-form-item>
          </a-col>
          <a-col :xs="12" :sm="6">
            <a-form-item :label="$t('ecomFbaInbound.address.default')" name="isDefault">
              <a-switch v-model:checked="form.isDefault" :checked-value="1" :un-checked-value="0" />
            </a-form-item>
          </a-col>
          <a-col :xs="12" :sm="6">
            <a-form-item :label="$t('common.field.status')" name="status">
              <a-switch v-model:checked="form.status" :checked-value="STATUS_ENABLED" :un-checked-value="STATUS_DISABLED" />
            </a-form-item>
          </a-col>
        </a-row>
      </a-form>
    </FormDrawer>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { PlusOutlined } from '@ant-design/icons-vue'
import FormDrawer from '@/components/FormDrawer.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import WarehouseSelect from '@/components/wms/WarehouseSelect.vue'
import { addFbaShipFrom, deleteFbaShipFrom, listFbaShipFrom, updateFbaShipFrom } from '@/api/ecom/fbaInbound'
import { useAction } from '@/composables/useAction'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { STATUS_DISABLED, STATUS_ENABLED } from '@/utils/constants'

/** FBA 发货地址维护（可多个，字段长度按亚马逊接口限制）。ref 调用 open()，增删改后触发 changed */
const emit = defineEmits(['changed'])
const { t } = useI18n()

/** 必填：名称、联系人、电话、国家、城市、地址、邮编 */
const FIELDS = [
  { name: 'alias', max: 64, required: true },
  { name: 'contactName', max: 50, required: true },
  { name: 'companyName', max: 50 },
  { name: 'phone', max: 20, required: true },
  { name: 'email', max: 128 },
  { name: 'countryCode', max: 2, required: true, ph: 'CN' },
  { name: 'state', max: 64, ph: 'Guangdong' },
  { name: 'city', max: 30, required: true, ph: 'Shenzhen' },
  { name: 'district', max: 50 },
  { name: 'postcode', max: 32, required: true },
  { name: 'addressLine1', max: 180, required: true, full: true },
  { name: 'addressLine2', max: 60, full: true }
]
const rules = Object.fromEntries(
  FIELDS.filter((f) => f.required).map((f) => [f.name, [{ required: true, message: t('common.rule.required', { name: t(`ecomFbaInbound.address.${f.name}`) }) }]])
)
rules.countryCode.push({ pattern: /^[A-Z]{2}$/, message: t('ecomFbaInbound.address.countryRule') })

const columns = [
  { title: t('ecomFbaInbound.address.alias'), key: 'alias', width: 180 },
  { title: t('ecomFbaInbound.address.contactName'), key: 'contact', width: 150 },
  { title: t('ecomFbaInbound.address.addressLine1'), key: 'address' },
  actionColumn(2)
]
const addressText = (a) => [a.addressLine1, a.addressLine2, a.district, a.city, a.state, a.postcode, a.countryCode].filter(Boolean).join(', ')

const visible = ref(false)
const loading = ref(false)
const list = ref([])
async function load() {
  loading.value = true
  try {
    list.value = await listFbaShipFrom()
  } finally {
    loading.value = false
  }
}
async function afterChange() {
  await load()
  emit('changed')
}
const drawer = useFormDrawer({
  emptyForm: () => ({ ...Object.fromEntries(FIELDS.map((f) => [f.name, undefined])), warehouseId: undefined, isDefault: 0, status: STATUS_ENABLED }),
  create: addFbaShipFrom,
  update: updateFbaShipFrom,
  onSuccess: afterChange
})
const { formRef, form } = drawer
const remove = useAction(deleteFbaShipFrom, { successKey: 'common.msg.deleteSuccess', reload: afterChange })

function open() {
  visible.value = true
  load()
}
defineExpose({ open })
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}
.block {
  margin-bottom: 12px;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
