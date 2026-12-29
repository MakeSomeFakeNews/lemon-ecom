<template>
  <FormDrawer page :drawer="drawer" :create-title="$t('ecomFbaInbound.form.add')" :edit-title="$t('ecomFbaInbound.form.edit', { no: form.planNo || '' })">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-row :gutter="16">
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecom.common.store')" name="storeId">
            <StoreSelect v-model:value="form.storeId" :label="form.storeName" :platform="EcomPlatform.AMAZON" :allow-clear="false" :disabled="sourced" @select="onStore" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item name="shipFromId">
            <template #label>{{ $t('ecomFbaInbound.address.title') }}<a class="label-link" @click.prevent="emit('address')">{{ $t('ecomFbaInbound.address.manage') }}</a></template>
            <a-select v-model:value="form.shipFromId" :options="addressOptions" :placeholder="$t('ecomFbaInbound.form.selectAddress')" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomFbaInbound.common.fromWarehouse')" name="fromWarehouseId">
            <WarehouseSelect v-model:value="form.fromWarehouseId" :allow-clear="false" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomFbaInbound.common.toWarehouse')" name="toWarehouseId">
            <WarehouseSelect v-model:value="form.toWarehouseId" :allow-clear="false" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomFbaInbound.common.planName')" name="planName" :tooltip="$t('ecomFbaInbound.form.nameHint')">
            <a-input v-model:value="form.planName" :maxlength="24" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :lg="18">
          <a-form-item :label="$t('common.field.remark')" name="remark">
            <a-input v-model:value="form.remark" :maxlength="255" />
          </a-form-item>
        </a-col>
      </a-row>

      <div class="items-head">
        <span class="section-title">{{ $t('ecomFbaInbound.common.items') }}</span>
        <a-space :size="16">
          <span>{{ $t('ecomFbaInbound.common.totalQty') }} <b>{{ qty(totalQty) }}</b></span>
          <a-button size="small" :disabled="!form.storeId || sourced" @click="lines.addRow()"><template #icon><PlusOutlined /></template>{{ $t('common.action.addRow') }}</a-button>
        </a-space>
      </div>
      <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.form.ownerHint')" />
      <a-form-item name="items" :rules="itemRules">
        <a-form-item-rest>
          <LineItemsTable :items="form.items" :columns="itemColumns" :min-rows="1">
            <template #cell="{ column, record }">
              <ListingSelect v-if="column.key === 'listingId'" v-model:value="record.listingId" :label="record.listingLabel" :store-id="form.storeId" :disabled="sourced"
                             @select="(l) => (record.listingLabel = listingLabel(l))" />
              <a-input-number v-else-if="column.key === 'qty'" v-model:value="record.qty" :min="1" :max="500000" :precision="0" class="full" />
              <a-select v-else-if="column.key === 'prepOwner'" v-model:value="record.prepOwner" :options="ownerOptions" class="full" />
              <a-select v-else-if="column.key === 'labelOwner'" v-model:value="record.labelOwner" :options="ownerOptions" class="full" />
              <a-date-picker v-else-if="column.key === 'expiration'" v-model:value="record.expiration" value-format="YYYY-MM-DD" class="full" />
              <a-input v-else-if="column.key === 'lotCode'" v-model:value="record.lotCode" :maxlength="64" />
            </template>
          </LineItemsTable>
        </a-form-item-rest>
      </a-form-item>
    </a-form>
  </FormDrawer>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { PlusOutlined } from '@ant-design/icons-vue'
import FormDrawer from '@/components/FormDrawer.vue'
import LineItemsTable from '@/components/common/LineItemsTable.vue'
import WarehouseSelect from '@/components/wms/WarehouseSelect.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import ListingSelect from '@/components/ecom/ListingSelect.vue'
import { addFbaPlan, getFbaPlan, listFbaShipFrom, updateFbaPlan } from '@/api/ecom/fbaInbound'
import { useDict } from '@/composables/useDict'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useLineItems } from '@/composables/useLineItems'
import { EcomPlatform, FbaOwner, FbaPlanSource } from '@/constants/enums'
import { STATUS_ENABLED } from '@/utils/constants'
import { qty, round4 } from '@/utils/number'

/** 入库计划草稿表单（页式）：店铺、发货地址、平台 SKU 与件数、备货 / 贴标负责方。ref 调用 openCreate()、openEdit(record)、reloadAddresses()；address 事件打开地址维护 */
const emit = defineEmits(['success', 'address'])
const { t } = useI18n()
const dict = useDict('ecom_fba_owner')
const ownerOptions = computed(() => dict.ecom_fba_owner.map((d) => ({ value: d.value, label: d.label })))

const itemColumns = [
  { title: t('ecom.common.sellerSku'), key: 'listingId', width: 340 },
  { title: t('ecomFbaInbound.common.qty'), key: 'qty', width: 120 },
  { title: t('ecomFbaInbound.common.prepOwner'), key: 'prepOwner', width: 120 },
  { title: t('ecomFbaInbound.common.labelOwner'), key: 'labelOwner', width: 120 },
  { title: t('ecomFbaInbound.common.expiration'), key: 'expiration', width: 150 },
  { title: t('ecomFbaInbound.common.lotCode'), key: 'lotCode', width: 140 },
  { title: t('common.action.operation'), key: 'action', width: 60, align: 'center' }
]
const listingLabel = (l) => `${l.sellerSku}${l.title ? `  ${l.title}` : ''}`
const newRow = () => ({ listingId: undefined, listingLabel: '', qty: undefined, prepOwner: FbaOwner.NONE, labelOwner: FbaOwner.SELLER, expiration: undefined, lotCode: '' })
const lines = useLineItems(() => form.value.items, { newRow })

const addresses = ref([])
const addressOptions = computed(() => addresses.value.filter((a) => a.status === STATUS_ENABLED || a.id === form.value.shipFromId).map((a) => ({ value: a.id, label: `${a.alias}（${a.city}, ${a.countryCode}）` })))
async function reloadAddresses() {
  addresses.value = await listFbaShipFrom()
  if (drawer.open.value && !form.value.shipFromId) form.value.shipFromId = defaultAddress(form.value.fromWarehouseId)
}
/** 发货仓对应的地址，没有时取第一个（默认地址排在最前） */
const defaultAddress = (warehouseId) => {
  const list = addresses.value.filter((a) => a.status === STATUS_ENABLED)
  return (list.find((a) => warehouseId && a.warehouseId === warehouseId) || list[0])?.id
}

/** 新增成功后的计划 ID，页面据此打开向导 */
let createdId
const drawer = useFormDrawer({
  emptyForm: () => ({ storeId: undefined, storeName: undefined, sourceType: FbaPlanSource.MANUAL, shipFromId: undefined, fromWarehouseId: undefined, toWarehouseId: undefined, planName: '', remark: '', items: [] }),
  beforeOpen: reloadAddresses,
  fetch: async (record) => {
    const d = await getFbaPlan(record.id)
    return { ...d, items: d.items.map((i) => lines.withKey({ ...i, listingLabel: listingLabel(i), qty: Number(i.qty) })) }
  },
  create: async (data) => (createdId = await addFbaPlan(data)),
  update: updateFbaPlan,
  toPayload: (f) => ({
    planName: f.planName || null,
    storeId: f.storeId,
    shipFromId: f.shipFromId,
    fromWarehouseId: f.fromWarehouseId ?? null,
    toWarehouseId: f.toWarehouseId ?? null,
    remark: f.remark || null,
    items: f.items.map((i) => ({ listingId: i.listingId, qty: i.qty, prepOwner: i.prepOwner, labelOwner: i.labelOwner, expiration: i.expiration || null, lotCode: i.lotCode || null }))
  }),
  onSuccess: () => {
    emit('success', createdId)
    createdId = undefined
  }
})
const { formRef, form } = drawer
/** 由发货计划 / 头程货件生成的计划不能换店铺、加 SKU */
const sourced = computed(() => form.value.sourceType !== FbaPlanSource.MANUAL)
const totalQty = lines.total('qty', round4)

const rules = {
  storeId: [{ required: true, message: t('common.rule.requiredSelect', { name: t('ecom.common.store') }) }],
  shipFromId: [{ required: true, message: t('common.rule.requiredSelect', { name: t('ecomFbaInbound.address.title') }) }],
  fromWarehouseId: [{ required: true, message: t('common.rule.requiredSelect', { name: t('ecomFbaInbound.common.fromWarehouse') }) }],
  toWarehouseId: [{ required: true, message: t('common.rule.requiredSelect', { name: t('ecomFbaInbound.common.toWarehouse') }) }]
}
const itemRules = [
  {
    validator: () => {
      const items = form.value.items
      if (!items.length || items.some((i) => i.listingId == null)) return Promise.reject(t('ecomFbaInbound.form.selectSku'))
      if (items.some((i) => !(Number(i.qty) > 0))) return Promise.reject(t('ecomFbaInbound.form.inputQty'))
      if (new Set(items.map((i) => i.listingId)).size !== items.length) return Promise.reject(t('ecomFbaInbound.form.duplicated'))
      return Promise.resolve()
    }
  }
]

function onStore(store) {
  // 换店铺时原店铺的仓库、发货地址不能沿用；首次选择时保留已填写的
  const kept = form.value.storeName ? {} : form.value
  form.value.storeName = store.name
  form.value.fromWarehouseId = store.warehouseId ?? kept.fromWarehouseId
  form.value.toWarehouseId = store.platformWarehouseId ?? kept.toWarehouseId
  form.value.shipFromId = defaultAddress(form.value.fromWarehouseId) ?? kept.shipFromId
  form.value.items = [lines.withKey(newRow())]
}

const openCreate = () => drawer.openCreate({ items: [lines.withKey(newRow())] })
defineExpose({ openCreate, openEdit: drawer.openEdit, reloadAddresses })
</script>

<style scoped>
.full {
  width: 100%;
}
.block {
  margin-bottom: 12px;
}
.label-link {
  margin-left: 8px;
  font-size: 12px;
}
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}
.section-title {
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
</style>
