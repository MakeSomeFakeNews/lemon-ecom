<template>
  <a-drawer v-model:open="visible" :title="`${$t('ecomWb.supply.orders')} ${supply?.id || ''}`" width="820">
    <a-alert v-if="problems" type="warning" show-icon class="alert" :message="$t('ecomWb.supply.problems', { n: problems })" />
    <a-table row-key="taskId" size="small" :columns="columns" :data-source="rows" :loading="loading" :pagination="{ pageSize: 50, hideOnSinglePage: true }">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'orderNo'">{{ record.orderNo || $t('ecomWb.supply.notLocal') }}</template>
        <template v-else-if="column.key === 'problem'"><span class="problem">{{ record.problem }}</span></template>
      </template>
    </a-table>
  </a-drawer>
</template>

<script setup>
import { computed, ref } from 'vue'
import { wbSupplyOrders } from '@/api/ecom/wb'
import { t } from '@/locales'

/** 供货单中的装配任务与标识码问题 */
const visible = ref(false)
const loading = ref(false)
const supply = ref(null)
const rows = ref([])
const problems = computed(() => rows.value.filter((r) => r.problem).length)

const columns = [
  { title: t('ecomWb.supply.taskId'), dataIndex: 'taskId', width: 120 },
  { title: t('ecomWb.supply.orderNo'), key: 'orderNo', dataIndex: 'orderNo', width: 230 },
  { title: t('ecomWb.supply.sku'), dataIndex: 'sellerSku', width: 160 },
  { title: t('ecomWb.supply.problem'), key: 'problem', dataIndex: 'problem' }
]

async function open(storeId, record) {
  supply.value = record
  rows.value = []
  visible.value = true
  loading.value = true
  try {
    const list = (await wbSupplyOrders(storeId, record.id)) || []
    if (supply.value === record) rows.value = list
  } catch {
    // 错误已由请求拦截器提示
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.alert {
  margin-bottom: 12px;
}
.problem {
  color: var(--status-critical, #cf1322);
}
</style>
