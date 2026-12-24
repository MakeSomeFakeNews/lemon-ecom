<template>
  <a-modal v-model:open="visible" :title="fromPlan ? $t('ecomFbaInbound.list.addFromPlan') : $t('ecomFbaInbound.list.addFromInbound')" width="min(860px, 100vw)"
           :confirm-loading="saving" :ok-button-props="{ disabled: !selected }" @ok="save">
    <a-alert type="info" show-icon class="block" :message="fromPlan ? $t('ecomFbaInbound.source.planHint') : $t('ecomFbaInbound.source.inboundHint')" />
    <a-input-search v-model:value="keyword" class="block" :placeholder="$t('ecomFbaInbound.source.keywordPh')" allow-clear @search="search" />
    <a-table row-key="id" size="small" :columns="columns" :data-source="list" :loading="loading" :pagination="pagination" :scroll="{ y: 340 }"
             :row-selection="{ type: 'radio', selectedRowKeys: selected ? [selected] : [], onChange: (keys) => (selected = keys[0]) }"
             :custom-row="(r) => ({ onClick: () => (selected = r.id) })" @change="onTableChange">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'no'">{{ record.planNo || record.docNo }}</template>
        <template v-else-if="column.key === 'warehouse'">{{ record.fromWarehouseName }} → {{ record.toWarehouseName }}</template>
        <template v-else-if="column.key === 'totalQty'">{{ qty(record.totalQty) }}</template>
      </template>
    </a-table>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import { fbaPlanFromInbound, fbaPlanFromShipmentPlan } from '@/api/ecom/fbaInbound'
import { pageEcomInbound } from '@/api/ecom/inbound'
import { pageShipmentPlan } from '@/api/ecom/shipmentPlan'
import { useTable } from '@/composables/useTable'
import { FbaPlanSource, InboundStatus, ShipmentPlanStatus } from '@/constants/enums'
import { qty } from '@/utils/number'

/** 选择已确认的发货计划或草稿头程货件，生成入库计划草稿。ref 调用 open(source)，成功后触发 success(id) */
const emit = defineEmits(['success'])
const { t } = useI18n()

const visible = ref(false)
const saving = ref(false)
const source = ref()
const keyword = ref('')
const selected = ref()
const fromPlan = computed(() => source.value === FbaPlanSource.SHIPMENT_PLAN)

const columns = [
  { title: t('ecomFbaInbound.source.no'), key: 'no', width: 170 },
  { title: t('ecom.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: t('ecomFbaInbound.common.warehouse'), key: 'warehouse', ellipsis: true },
  { title: t('ecomFbaInbound.common.totalQty'), key: 'totalQty', width: 90, align: 'right' },
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 160 }
]
const fetchPage = (p) => {
  const params = { ...p, keyword: keyword.value || undefined }
  return fromPlan.value ? pageShipmentPlan({ ...params, status: ShipmentPlanStatus.CONFIRMED }) : pageEcomInbound({ ...params, status: InboundStatus.DRAFT })
}
const { list, loading, pagination, search, onTableChange } = useTable(fetchPage)

function open(s) {
  source.value = s
  keyword.value = ''
  selected.value = undefined
  visible.value = true
  search()
}
async function save() {
  saving.value = true
  try {
    const id = await (fromPlan.value ? fbaPlanFromShipmentPlan : fbaPlanFromInbound)(selected.value)
    message.success(t('ecomFbaInbound.source.created'))
    visible.value = false
    emit('success', id)
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.block {
  margin-bottom: 12px;
}
</style>
