<template>
  <a-modal
    :open="open"
    :title="material ? `${$t('wms.units.title')} - ${material.code} ${material.name}` : $t('wms.units.title')"
    width="min(640px, 100vw)"
    destroy-on-close
    :confirm-loading="saving"
    :ok-button-props="{ disabled: !editable || !ready }"
    :ok-text="$t('common.action.save')"
    @ok="save"
    @cancel="emit('update:open', false)"
  >
    <a-alert
      type="info"
      show-icon
      class="tip"
      :message="$t('wms.units.tip', { unit: material?.unit || '-' })"
    />
    <a-alert v-if="failed" type="error" :message="$t('common.msg.loadFailed')">
      <template #action><a-button size="small" @click="load">{{ $t('common.action.refresh') }}</a-button></template>
    </a-alert>
    <a-spin v-else :spinning="loading">
      <a-form v-if="ready" ref="formRef" :model="form" :disabled="saving">
        <a-table row-key="key" size="small" :columns="columns" :data-source="form.rows" :pagination="false" :locale="{ emptyText: $t('wms.units.empty') }">
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'unit'">
              <a-form-item :name="['rows', index, 'unit']" :rules="unitRules" class="cell-item">
                <a-input v-model:value="record.unit" :maxlength="16" :placeholder="$t('wms.units.unitPlaceholder')" :disabled="!editable" />
              </a-form-item>
            </template>
            <template v-else-if="column.key === 'ratio'">
              <a-form-item :name="['rows', index, 'ratio']" :rules="[{ required: true, message: $t('wms.units.inputRatio') }]" class="cell-item">
                <a-input-number
                  v-model:value="record.ratio"
                  :min="0.0001"
                  :precision="4"
                  class="full"
                  :addon-after="material?.unit || undefined"
                  :disabled="!editable"
                />
              </a-form-item>
            </template>
            <template v-else-if="column.key === 'barcode'">
              <a-input v-model:value="record.barcode" :maxlength="64" :placeholder="$t('wms.common.optional')" :disabled="!editable" />
            </template>
            <template v-else-if="column.key === 'action'">
              <a-button v-if="editable" type="link" danger size="small" @click="form.rows.splice(index, 1)"><DeleteOutlined /></a-button>
            </template>
          </template>
        </a-table>
      </a-form>
      <a-button v-if="editable && ready" :disabled="saving" type="dashed" block class="add-row" @click="addRow">
        <template #icon><PlusOutlined /></template>{{ $t('wms.units.add') }}
      </a-button>
    </a-spin>
  </a-modal>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { Modal, message } from 'ant-design-vue'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue'
import { materialUnits, saveMaterialUnits } from '@/api/wms/material'
import { rowKey } from '@/components/wms/wms'
import { t } from '@/locales'
import { useLatest } from '@/composables/useLatest'
import { useRecordWrites } from '@/composables/useRecordWrites'

/** 物料的辅助单位维护：整体保存 */
const props = defineProps({
  open: Boolean,
  /** { id, code, name, unit } */
  material: Object,
  editable: Boolean
})
const emit = defineEmits(['update:open', 'saved'])

const columns = [
  { title: t('wms.units.unit'), key: 'unit', width: 140 },
  { title: t('wms.units.ratio'), key: 'ratio', width: 180 },
  { title: t('wms.units.barcode'), key: 'barcode' },
  { title: '', key: 'action', width: 50 }
]
const unitRules = [
  { required: true, whitespace: true, message: t('wms.units.inputUnit') },
  {
    validator: (_, v) => {
      const name = v?.trim()
      if (!name) return Promise.resolve()
      if (name === props.material?.unit) return Promise.reject(t('wms.units.sameAsBase'))
      if (form.rows.filter((r) => r.unit?.trim() === name).length > 1) return Promise.reject(t('wms.units.duplicate'))
      return Promise.resolve()
    }
  }
]

const formRef = ref()
const form = reactive({ rows: [] })
const loading = ref(false)
const writes = useRecordWrites()
const saving = computed(() => writes.saving(props.material?.id))
const failed = ref(false)
const loadedId = ref()
const ready = computed(() => props.open && loadedId.value != null && loadedId.value === props.material?.id)
let expectedLastId

const latestLoad = useLatest()
watch([() => props.open, () => props.material?.id], load, { immediate: true })
async function load() {
  const isCurrent = latestLoad.begin()
  const id = props.material?.id
  loadedId.value = undefined
  failed.value = false
  loading.value = false
  form.rows = []
  if (!props.open || id == null) return
  loading.value = true
  try {
    await writes.wait(id)
    if (!isCurrent()) return
    const list = await materialUnits(id)
    if (!isCurrent()) return
    if (list.some((u) => !Number.isSafeInteger(u.id) || u.id <= 0)) {
      failed.value = true
      return
    }
    expectedLastId = list.reduce((max, u) => Math.max(max, u.id), 0)
    form.rows = list.map((u) => ({ key: rowKey(), unit: u.unit, ratio: Number(u.ratio), barcode: u.barcode || '' }))
    loadedId.value = id
  } catch {
    if (isCurrent()) failed.value = true
  } finally {
    if (isCurrent()) loading.value = false
  }
}

function addRow() {
  form.rows.push({ key: rowKey(), unit: '', ratio: null, barcode: '' })
}

async function save() {
  if (!props.editable || !ready.value || saving.value) return
  const rows = form.rows
  try {
    await formRef.value?.validate()
  } catch {
    return
  }
  if (!ready.value || rows !== form.rows) return
  if (expectedLastId && !rows.length) {
    Modal.confirm({ title: t('wms.units.confirmClear', { name: props.material.name }), okType: 'danger', onOk: () => persist(rows) })
    return
  }
  await persist(rows)
}

async function persist(rows) {
  if (!props.editable || !ready.value || saving.value || rows !== form.rows) return
  const id = loadedId.value
  const data = rows.map((r) => ({ unit: r.unit.trim(), ratio: r.ratio, barcode: r.barcode?.trim() || null }))
  await writes.track(id, saveMaterialUnits(id, data, expectedLastId))
  if (rows === form.rows && ready.value) {
    message.success(t('common.msg.saveSuccess'))
    emit('update:open', false)
  }
  emit('saved')
}
</script>

<style scoped>
.tip {
  margin-bottom: 12px;
}
.full {
  width: 100%;
}
.cell-item {
  margin-bottom: 0;
}
.add-row {
  margin-top: 8px;
}
</style>
