<template>
  <a-modal v-model:open="visible" :title="$t('ecomTransparency.batch.titleOf', { sku: sku?.sellerSku || '' })" :width="760" :footer="null">
    <a-table row-key="id" size="small" :columns="columns" :data-source="list" :loading="loading" :pagination="{ pageSize: 10, hideOnSinglePage: true }">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'batchType'"><DictTag type="ecom_transparency_batch_type" :value="record.batchType" /></template>
        <template v-else-if="column.key === 'printCount'">{{ record.batchType === TransparencyBatchType.PRINT ? record.printCount : '-' }}</template>
        <template v-else-if="column.key === 'action'">
          <a-popconfirm v-if="record.batchType === TransparencyBatchType.PRINT" :title="$t('ecomTransparency.batch.reprintConfirm')" @confirm="reprint(record.id)">
            <a-button v-perm="'ecom:transparency:print'" type="link" size="small">{{ $t('ecomTransparency.batch.reprint') }}</a-button>
          </a-popconfirm>
        </template>
      </template>
    </a-table>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import DictTag from '@/components/DictTag.vue'
import { reprintTransparency, transparencyBatches } from '@/api/ecom/transparency'
import { useAction } from '@/composables/useAction'
import { TransparencyBatchType } from '@/constants/enums'
import { t } from '@/locales'
import { printTransparency } from './codes'

/** SKU 的导入与打印记录，打印批次可补打（重印同一批码）：open(SKU) */
const visible = ref(false)
const loading = ref(false)
const sku = ref(null)
const list = ref([])
const columns = [
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 160 },
  { title: t('ecomTransparency.batch.type'), key: 'batchType', width: 80 },
  { title: t('ecomTransparency.batch.qty'), dataIndex: 'qty', width: 80, align: 'right' },
  { title: t('ecomTransparency.batch.remark'), dataIndex: 'remark', ellipsis: true },
  { title: t('ecomTransparency.batch.printCount'), key: 'printCount', width: 90, align: 'right' },
  { title: t('ecomTransparency.batch.operator'), dataIndex: 'createByName', width: 100 },
  { title: t('common.action.operation'), key: 'action', width: 80 }
]
async function load() {
  loading.value = true
  try {
    list.value = (await transparencyBatches(sku.value.id)) || []
  } finally {
    loading.value = false
  }
}
function open(record) {
  sku.value = record
  list.value = []
  visible.value = true
  load()
}
const reprint = useAction(reprintTransparency, {
  successKey: false,
  reload: async (labels) => {
    load()
    await printTransparency(labels)
  }
})
defineExpose({ open })
</script>
