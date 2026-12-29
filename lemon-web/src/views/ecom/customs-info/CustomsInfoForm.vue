<template>
  <FormDrawer page :drawer="drawer" :create-title="$t('ecomCustoms.info.add')" :edit-title="$t('ecomCustoms.info.editTitle', { code: form.materialCode || '' })">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-alert type="info" show-icon :message="$t('ecomCustoms.info.requiredHint')" class="block" />
      <div class="section-title">{{ $t('ecomCustoms.info.declareSection') }}</div>
      <a-row :gutter="16">
        <a-col :xs="24" :lg="12">
          <a-form-item :label="$t('ecomCustoms.info.material')" name="materialId">
            <MaterialSelect v-model:value="form.materialId" :label="form.materialLabel" :disabled="form.id != null" :placeholder="$t('ecomCustoms.info.materialPh')" @select="onMaterial" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.nameCn')" name="nameCn"><a-input v-model:value="form.nameCn" :maxlength="128" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.nameEn')" name="nameEn"><a-input v-model:value="form.nameEn" :maxlength="128" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.hsCode')" name="hsCode"><a-input v-model:value="form.hsCode" :maxlength="20" :placeholder="$t('ecomCustoms.info.hsCodePh')" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.originCountry')" name="originCountry"><a-input v-model:value="form.originCountry" :maxlength="3" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.brandType')" name="brandType">
            <a-select v-model:value="form.brandType" :options="dictOptions(dict.ecom_customs_brand_type)" allow-clear />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.exportPreference')" name="exportPreference">
            <a-select v-model:value="form.exportPreference" :options="dictOptions(dict.ecom_export_preference)" allow-clear />
          </a-form-item>
        </a-col>
        <a-col :span="24">
          <a-form-item :label="$t('ecomCustoms.info.declareElements')" name="declareElements">
            <a-textarea v-model:value="form.declareElements" :maxlength="1000" :rows="2" :placeholder="$t('ecomCustoms.info.declareElementsPh')" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12">
          <a-form-item :label="$t('ecomCustoms.info.texture')" name="texture"><a-input v-model:value="form.texture" :maxlength="128" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12">
          <a-form-item :label="$t('ecomCustoms.info.purpose')" name="purpose"><a-input v-model:value="form.purpose" :maxlength="128" /></a-form-item>
        </a-col>
      </a-row>

      <div class="section-title">{{ $t('ecomCustoms.info.priceSection') }}</div>
      <a-row :gutter="16">
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.declarePrice')" name="declarePrice" :extra="$t('ecomCustoms.info.declarePriceExtra')">
            <a-input-number v-model:value="form.declarePrice" :min="0" :precision="4" class="full" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.currency')" name="currency">
            <a-select v-model:value="form.currency" show-search :options="currencyOptions(currencies)" allow-clear />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.customsUnit')" name="customsUnit"><a-input v-model:value="form.customsUnit" :maxlength="16" :placeholder="$t('ecomCustoms.info.customsUnitPh')" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.unitRatio')" name="unitRatio" :extra="$t('ecomCustoms.info.unitRatioExtra', { unit: form.materialUnit || $t('ecomCustoms.info.materialUnit') })">
            <a-input-number v-model:value="form.unitRatio" :min="0" :precision="6" class="full" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.netWeight')" name="netWeight"><a-input-number v-model:value="form.netWeight" :min="0" :precision="4" class="full" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.grossWeight')" name="grossWeight"><a-input-number v-model:value="form.grossWeight" :min="0" :precision="4" class="full" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.refundRate')" name="refundRate"><a-input-number v-model:value="form.refundRate" :min="0" :max="100" :precision="2" class="full" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomCustoms.info.flags')">
            <a-checkbox :checked="form.hasBattery === 1" @change="(e) => (form.hasBattery = e.target.checked ? 1 : 0)">{{ $t('ecomCustoms.info.battery') }}</a-checkbox>
            <a-checkbox :checked="form.hasMagnet === 1" @change="(e) => (form.hasMagnet = e.target.checked ? 1 : 0)">{{ $t('ecomCustoms.info.magnet') }}</a-checkbox>
          </a-form-item>
        </a-col>
      </a-row>

      <div class="items-head">
        <span class="section-title plain">{{ $t('ecomCustoms.info.destSection') }}</span>
        <a-button size="small" @click="lines.addRow()"><template #icon><PlusOutlined /></template>{{ $t('common.action.addRow') }}</a-button>
      </div>
      <a-form-item name="dests" :rules="destRules">
        <a-form-item-rest>
          <LineItemsTable :items="form.dests" :columns="destColumns">
            <template #cell="{ column, record }">
              <CountryInput v-if="column.key === 'country'" v-model:value="record.country" class="full" />
              <a-input v-else-if="column.key === 'hsCode'" v-model:value="record.hsCode" :maxlength="20" />
              <a-input-number v-else-if="column.key === 'dutyRate'" v-model:value="record.dutyRate" :min="0" :max="1000" :precision="2" class="full" />
            </template>
          </LineItemsTable>
        </a-form-item-rest>
      </a-form-item>
      <a-form-item :label="$t('common.field.remark')" name="remark"><a-input v-model:value="form.remark" :maxlength="255" /></a-form-item>
    </a-form>
  </FormDrawer>
</template>

<script setup>
import { useI18n } from 'vue-i18n'
import { PlusOutlined } from '@ant-design/icons-vue'
import FormDrawer from '@/components/FormDrawer.vue'
import LineItemsTable from '@/components/common/LineItemsTable.vue'
import CountryInput from '@/components/ecom/CountryInput.vue'
import { currencyOptions, useCurrencies } from '@/components/fin/currency'
import MaterialSelect from '@/components/wms/MaterialSelect.vue'
import { addCustomsInfo, getCustomsInfo, updateCustomsInfo } from '@/api/ecom/customs'
import { useDict } from '@/composables/useDict'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useLineItems } from '@/composables/useLineItems'

/** 物料报关信息表单（页式）：资料可以分次补齐，生成报关单据时检查必填项。ref 调用 openCreate()、openEdit(record) */
const emit = defineEmits(['success'])
const { t } = useI18n()
const dict = useDict('ecom_customs_brand_type', 'ecom_export_preference')
const currencies = useCurrencies()
const dictOptions = (list) => list.map((d) => ({ value: d.value, label: d.label }))

const destColumns = [
  { title: t('ecomCustoms.info.destCountry'), key: 'country', width: 200 },
  { title: t('ecomCustoms.info.destHsCode'), key: 'hsCode', width: 220 },
  { title: t('ecomCustoms.info.dutyRate'), key: 'dutyRate', width: 160 },
  { title: t('common.action.operation'), key: 'action', width: 60, align: 'center' }
]
const lines = useLineItems(() => form.value.dests, { newRow: () => ({ country: undefined, hsCode: '', dutyRate: undefined }), field: 'dests' })

const drawer = useFormDrawer({
  emptyForm: () => ({
    materialId: undefined, materialLabel: undefined, materialCode: undefined, materialUnit: undefined, nameCn: '', nameEn: '', hsCode: '', declareElements: '', texture: '',
    purpose: '', brandType: undefined, exportPreference: undefined, originCountry: 'CN', declarePrice: undefined, currency: 'USD', customsUnit: '', unitRatio: 1,
    netWeight: undefined, grossWeight: undefined, hasBattery: 0, hasMagnet: 0, refundRate: undefined, remark: '', dests: []
  }),
  fetch: async (record) => {
    const d = await getCustomsInfo(record.id)
    return { ...d, materialLabel: `${d.materialCode || ''} ${d.materialName || ''}`.trim(), dests: (d.dests || []).map(lines.withKey) }
  },
  create: addCustomsInfo,
  update: updateCustomsInfo,
  toPayload: (f) => ({
    materialId: f.materialId,
    nameCn: f.nameCn || null,
    nameEn: f.nameEn || null,
    hsCode: f.hsCode || null,
    declareElements: f.declareElements || null,
    texture: f.texture || null,
    purpose: f.purpose || null,
    brandType: f.brandType || null,
    exportPreference: f.exportPreference || null,
    originCountry: f.originCountry || null,
    declarePrice: f.declarePrice ?? null,
    currency: f.currency || null,
    customsUnit: f.customsUnit || null,
    unitRatio: f.unitRatio ?? null,
    netWeight: f.netWeight ?? null,
    grossWeight: f.grossWeight ?? null,
    hasBattery: f.hasBattery,
    hasMagnet: f.hasMagnet,
    refundRate: f.refundRate ?? null,
    remark: f.remark || null,
    dests: f.dests.map((d) => ({ country: d.country, hsCode: d.hsCode, dutyRate: d.dutyRate ?? null }))
  }),
  onSuccess: () => emit('success')
})
const { formRef, form } = drawer

const digits = (v) => String(v || '').replace(/[.\s]/g, '')
const rules = {
  materialId: [{ required: true, message: t('common.rule.requiredSelect', { name: t('ecomCustoms.info.material') }) }],
  hsCode: [{ validator: (_, v) => (!v || /^(\d{10}|\d{13})$/.test(digits(v)) ? Promise.resolve() : Promise.reject(t('ecomCustoms.info.hsCodeInvalid'))) }]
}
const destRules = [
  {
    validator: () => {
      const rows = form.value.dests
      if (rows.some((d) => !d.country || !/^\d{6,12}$/.test(digits(d.hsCode)))) return Promise.reject(t('ecomCustoms.info.destInvalid'))
      return new Set(rows.map((d) => d.country)).size === rows.length ? Promise.resolve() : Promise.reject(t('ecomCustoms.info.destDuplicate'))
    }
  }
]

/** 选物料：带出单位作为报关单位 */
function onMaterial(m) {
  // 报关单位是原物料带出的（没有改过）时跟着更换
  const auto = !form.value.customsUnit || form.value.customsUnit === form.value.materialUnit
  form.value.materialLabel = m.label
  form.value.materialUnit = m.unit
  if (auto) form.value.customsUnit = m.unit || ''
}
defineExpose({ openCreate: drawer.openCreate, openEdit: drawer.openEdit })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.full {
  width: 100%;
}
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.section-title {
  margin: 4px 0 12px;
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
.section-title.plain {
  margin: 0;
}
</style>
