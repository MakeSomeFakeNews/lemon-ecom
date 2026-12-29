<template>
  <FormDrawer page :drawer="drawer" :create-title="$t('ecomRfq.rfq.add')" :edit-title="$t('ecomRfq.rfq.editTitle', { no: form.rfqNo || '' })">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <div class="section-title">{{ $t('ecomRfq.rfq.source') }}</div>
      <a-row :gutter="16">
        <a-col :xs="24" :sm="12">
          <a-form-item :label="$t('ecomRfq.rfq.inbound')" name="inboundId" :extra="$t('ecomRfq.rfq.sourceExtra')">
            <InboundSelect :value="form.inboundId" :label="form.inboundNo" @update:value="(id) => selectSource('inboundId', id)" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12">
          <a-form-item :label="$t('ecomRfq.rfq.plan')" name="planId">
            <RemoteSelect :value="form.planId" :label="form.planNo" :fetch="pageShipmentPlan" :to-label="(p) => `${p.planNo} · ${p.storeName}`" :disabled="form.inboundId != null"
                          :placeholder="$t('ecomRfq.rfq.planPh')" @update:value="(id) => selectSource('planId', id)" />
          </a-form-item>
        </a-col>
      </a-row>

      <a-alert v-if="fillFailed" type="error" :message="$t('ecomRfq.rfq.fillFailed')">
        <template #action><a-button size="small" @click="fill">{{ $t('common.action.refresh') }}</a-button></template>
      </a-alert>
      <div class="section-title">{{ $t('ecomRfq.rfq.cargo') }}<span class="hint">{{ $t('ecomRfq.rfq.visibleHint') }}</span></div>
      <a-row :gutter="16">
        <a-col :xs="24" :sm="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.shipFrom')" name="shipFrom"><a-input v-model:value="form.shipFrom" :maxlength="128" /></a-form-item></a-col>
        <a-col :xs="24" :sm="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.destCountry')" name="destCountry"><CountryInput v-model:value="form.destCountry" /></a-form-item></a-col>
        <a-col :xs="24" :sm="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.destWarehouse')" name="destWarehouse"><a-input v-model:value="form.destWarehouse" :maxlength="128" /></a-form-item></a-col>
        <a-col :xs="24" :sm="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.destPostcode')" name="destPostcode"><a-input v-model:value="form.destPostcode" :maxlength="16" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.boxCount')" name="boxCount"><a-input-number v-model:value="form.boxCount" :min="1" :max="99999" :precision="0" class="full" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.weight')" name="weight"><a-input-number v-model:value="form.weight" :min="0" :precision="3" class="full" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.volume')" name="volume"><a-input-number v-model:value="form.volume" :min="0" :precision="4" class="full" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.volumeDivisor')" name="volumeDivisor"><a-input-number v-model:value="form.volumeDivisor" :min="1000" :max="10000" :precision="0" class="full" /></a-form-item></a-col>
        <a-col :xs="24" :lg="12">
          <a-form-item :label="$t('ecomRfq.rfq.cargoNature')" name="cargoNatures">
            <a-select v-model:value="form.cargoNatures" mode="multiple" :options="dict.ecom_cargo_nature.map((d) => ({ value: d.value, label: d.label }))" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :lg="12"><a-form-item :label="$t('ecomRfq.rfq.cargoDesc')" name="cargoDesc"><a-input v-model:value="form.cargoDesc" :maxlength="255" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.expectDays')" name="expectDays"><a-input-number v-model:value="form.expectDays" :min="1" :max="365" :precision="0" class="full" /></a-form-item></a-col>
        <a-col :xs="12" :lg="6"><a-form-item :label="$t('ecomRfq.rfq.readyDate')" name="readyDate"><a-date-picker v-model:value="form.readyDate" value-format="YYYY-MM-DD" class="full" /></a-form-item></a-col>
        <a-col :xs="24" :lg="12"><a-form-item :label="$t('ecomRfq.rfq.note')" name="note"><a-input v-model:value="form.note" :maxlength="500" :placeholder="$t('ecomRfq.rfq.notePh')" /></a-form-item></a-col>
      </a-row>

      <div class="section-title">{{ $t('ecomRfq.rfq.forwarders') }}</div>
      <a-row :gutter="16">
        <a-col :xs="24" :lg="12">
          <a-form-item :label="$t('ecomRfq.rfq.suppliers')" name="supplierIds">
            <CarrierMultiSelect v-model:value="form.supplierIds" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomRfq.rfq.deadline')" name="deadline"><a-date-picker v-model:value="form.deadline" show-time value-format="YYYY-MM-DD HH:mm:ss" class="full" /></a-form-item>
        </a-col>
        <a-col :span="24"><a-form-item :label="$t('ecomRfq.rfq.remark')" name="remark"><a-input v-model:value="form.remark" :maxlength="255" /></a-form-item></a-col>
      </a-row>
    </a-form>
    <template #actions="{ saving, loading }">
      <a-button type="primary" :loading="saving || filling" :disabled="loading || fillFailed || filling" @click="drawer.submit">{{ $t('common.action.save') }}</a-button>
    </template>
  </FormDrawer>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import dayjs from 'dayjs'
import FormDrawer from '@/components/FormDrawer.vue'
import RemoteSelect from '@/components/common/RemoteSelect.vue'
import CountryInput from '@/components/ecom/CountryInput.vue'
import CarrierMultiSelect from './CarrierMultiSelect.vue'
import InboundSelect from './InboundSelect.vue'
import { addFreightRfq, freightRfqPrefill, getFreightRfq, updateFreightRfq } from '@/api/ecom/freightRfq'
import { pageShipmentPlan } from '@/api/ecom/shipmentPlan'
import { useDict } from '@/composables/useDict'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useLatest } from '@/composables/useLatest'

/** 头程询价单表单（页式）：选头程货件 / 发货计划后带出目的仓、箱数、重量、体积、货物性质。ref 调用 openCreate(source?)、openEdit(record) */
const emit = defineEmits(['success'])
const { t } = useI18n()
const dict = useDict('ecom_cargo_nature')
const FIELDS = ['shipFrom', 'destCountry', 'destWarehouse', 'destPostcode', 'boxCount', 'weight', 'volume', 'volumeDivisor', 'cargoNatures', 'cargoDesc', 'expectDays', 'readyDate', 'note', 'remark',
  'deadline', 'supplierIds']

const emptyForm = () => ({
  inboundId: undefined, inboundNo: undefined, planId: undefined, planNo: undefined, shipFrom: '', destCountry: undefined, destWarehouse: '', destPostcode: '', boxCount: undefined,
  weight: undefined, volume: undefined, volumeDivisor: 6000, cargoNatures: ['GENERAL'], cargoDesc: '', expectDays: undefined, readyDate: undefined, note: '', remark: '',
  deadline: dayjs().add(2, 'day').hour(18).minute(0).second(0).format('YYYY-MM-DD HH:mm:ss'), supplierIds: []
})
const drawer = useFormDrawer({
  emptyForm,
  beforeSubmit: () => !filling.value && !fillFailed.value,
  fetch: async (record) => {
    const d = await getFreightRfq(record.id)
    return { ...d, cargoNatures: d.cargoNature ? d.cargoNature.split(',') : [], supplierIds: d.suppliers.map((s) => s.supplierId) }
  },
  create: addFreightRfq,
  update: updateFreightRfq,
  toPayload: (f) => ({ inboundId: f.inboundId ?? null, planId: f.inboundId != null ? null : (f.planId ?? null), ...Object.fromEntries(FIELDS.map((k) => [k, f[k] === '' ? null : (f[k] ?? null)])) }),
  onSuccess: () => emit('success')
})
const { formRef, form } = drawer

const required = (key, select) => [{ required: true, message: t(select ? 'common.rule.requiredSelect' : 'common.rule.required', { name: t(`ecomRfq.rfq.${key}`) }) }]
const rules = {
  destCountry: required('destCountry'),
  boxCount: required('boxCount'),
  weight: required('weight'),
  deadline: required('deadline', true),
  supplierIds: [{ required: true, type: 'array', min: 1, message: t('common.rule.requiredSelect', { name: t('ecomRfq.rfq.suppliers') }) }]
}

const latestFill = useLatest()
const filling = ref(false)
const fillFailed = ref(false)
const cargoFields = ['shipFrom', 'destCountry', 'destWarehouse', 'boxCount', 'weight', 'volume', 'cargoNatures', 'cargoDesc']
/** 上一个来源带出的内容 { 字段: 带出值 }：换来源时清掉没有手工改过的，不能留在新来源上 */
let filled = {}
function selectSource(key, id) {
  const f = form.value
  const empty = emptyForm()
  for (const k of cargoFields) {
    if (k in filled && JSON.stringify(f[k]) === filled[k]) f[k] = empty[k]
  }
  resetFill()
  Object.assign(f, { inboundId: undefined, inboundNo: undefined, planId: undefined, planNo: undefined, [key]: id })
  if (id) return fill()
}

/** 只有当前来源读取成功才能保存。清空选择后允许手工录入。 */
async function fill() {
  const f = form.value
  const source = f.inboundId ? { inboundId: f.inboundId } : { planId: f.planId }
  const isCurrent = latestFill.begin()
  filling.value = true
  fillFailed.value = false
  try {
    const p = await freightRfqPrefill(source)
    if (!isCurrent() || f !== form.value) return
    for (const k of cargoFields) {
      if (p[k] == null) continue
      f[k] = p[k]
      filled[k] = JSON.stringify(f[k])
    }
    if (source.inboundId) f.inboundNo = p.sourceNo
    else f.planNo = p.sourceNo
  } catch {
    if (isCurrent()) fillFailed.value = true
  } finally {
    if (isCurrent()) filling.value = false
  }
}
function resetFill() {
  latestFill.cancel()
  filling.value = false
  fillFailed.value = false
  filled = {}
}
async function openCreate(source) {
  resetFill()
  const opening = drawer.openCreate(source || {})
  const f = form.value
  await opening
  if (f === form.value && (f.inboundId || f.planId)) await fill()
}
async function openEdit(record) {
  resetFill()
  await drawer.openEdit(record)
  const f = form.value
  if (f.id === record.id && (f.inboundId || f.planId)) {
    filled = Object.fromEntries(cargoFields.map((k) => [k, JSON.stringify(f[k])]))
  }
}
defineExpose({ openCreate, openEdit })
</script>

<style scoped>
.full {
  width: 100%;
}
.section-title {
  margin: 4px 0 12px;
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
.hint {
  margin-left: 8px;
  color: var(--app-text-3);
  font-size: 12px;
  font-weight: normal;
}
</style>
