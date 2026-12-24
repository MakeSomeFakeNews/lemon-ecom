<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomMcf.list.keywordPh')" @press-enter="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomMcf.common.amzStore')" name="amzStoreId">
          <StoreSelect v-model:value="query.amzStoreId" :platform="EcomPlatform.AMAZON" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomMcf.common.orderStore')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <a-tabs v-model:active-key="tab" size="small" class="status-tabs" @change="onTab">
        <a-tab-pane v-for="tb in tabs" :key="tb.key">
          <template #tab>{{ tb.label }}<span class="tab-count">{{ tb.count }}</span></template>
        </a-tab-pane>
      </a-tabs>
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="reload">
        <a-button v-perm="'ecom:mcf:add'" :disabled="!selectedKeys.length" :loading="syncing" @click="sync(selectedKeys)">
          <template #icon><SyncOutlined /></template>{{ $t('ecomMcf.list.sync') }}
        </a-button>
        <a-tooltip :title="$t('ecomMcf.list.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :row-selection="{ ...rowSelection, getCheckboxProps: (r) => ({ disabled: !syncable(r) }) }"
        :scroll="{ x: scrollX + 32, y: '100%' }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'mcfNo'"><a @click="detailRef.open(record.id)">{{ record.mcfNo }}</a></template>
          <template v-else-if="column.key === 'status'">
            <DictTag type="ecom_mcf_status" :value="record.status" />
            <a-tooltip v-if="record.errorMsg" :title="record.errorMsg"><ExclamationCircleOutlined class="warn" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'speed'"><DictTag type="ecom_mcf_speed" :value="record.speed" /></template>
          <template v-else-if="column.key === 'estFee'">
            <div>{{ record.feeCurrency }} {{ money(record.estFee) }}</div>
            <div class="sub-text">{{ symMoney(record.estFeeBase) }}</div>
          </template>
          <template v-else-if="column.key === 'tracking'">
            <div>{{ record.trackingNo || '-' }}</div>
            <div class="sub-text">{{ record.carrierName }}</div>
          </template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>
    <McfDetail ref="detailRef" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { CarOutlined, ExclamationCircleOutlined, InfoCircleOutlined, StopOutlined, SyncOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import McfDetail from './McfDetail.vue'
import { cancelMcf, mcfStatusCounts, pageMcf, resolveMcf, syncMcf } from '@/api/ecom/mcf'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { EcomPlatform, McfStatus } from '@/constants/enums'
import { findDict } from '@/utils/dict'
import { money, symMoney } from '@/utils/number'
import { t } from '@/locales'
import { showBatchResult } from '../order/order'

/** 多渠道配送单：同步状态、取消、处理部分配送。提交入口在「包裹打单」和「平台订单」 */
const dict = useDict('ecom_mcf_status', 'ecom_mcf_speed')
const RESULT_KEYS = { done: 'ecomMcf.list.syncDone', partial: 'ecomMcf.list.syncPartial', title: 'ecomMcf.list.syncFailTitle' }
const columns = [
  { title: t('ecomMcf.common.mcfNo'), key: 'mcfNo', dataIndex: 'mcfNo', width: 170, fixed: 'left' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 130, dict: 'ecom_mcf_status' },
  { title: t('ecomMcf.common.orderNos'), dataIndex: 'orderNos', width: 180, ellipsis: true },
  { title: t('ecomMcf.common.orderStore'), dataIndex: 'storeName', width: 140, ellipsis: true },
  { title: t('ecomMcf.common.amzStore'), dataIndex: 'amzStoreName', width: 140, ellipsis: true },
  { title: t('ecomMcf.common.packageNo'), dataIndex: 'packageNo', width: 160 },
  { title: t('ecomMcf.common.speed'), key: 'speed', dataIndex: 'speed', width: 80, dict: 'ecom_mcf_speed' },
  {
    title: t('ecomMcf.common.estFee'),
    key: 'estFee',
    width: 120,
    align: 'right',
    exportColumns: [
      { title: t('ecomMcf.common.feeCurrency'), dataIndex: 'feeCurrency' },
      { title: t('ecomMcf.common.estFee'), dataIndex: 'estFee' },
      { title: t('ecomMcf.common.estFeeBase'), dataIndex: 'estFeeBase' }
    ]
  },
  {
    title: t('ecomMcf.common.trackingNo'),
    key: 'tracking',
    width: 180,
    exportColumns: [
      { title: t('ecomMcf.common.carrier'), dataIndex: 'carrierName' },
      { title: t('ecomMcf.common.trackingNo'), dataIndex: 'trackingNo' }
    ]
  },
  { title: t('ecomMcf.common.estArrival'), dataIndex: 'estArrival', width: 160 },
  { title: t('ecomMcf.common.submitTime'), dataIndex: 'submitTime', width: 160 },
  { title: t('ecomMcf.common.shipTime'), dataIndex: 'shipTime', width: 160 },
  actionColumn(4)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-mcf')
const showSearch = ref(true)
const emptyQuery = () => ({ keyword: undefined, amzStoreId: undefined, storeId: undefined })
const query = reactive(emptyQuery())
const tab = ref('all')
const { list, loading, size, pagination, selectedKeys, rowSelection, load, search: doSearch, onTableChange, exportAll } = useTable(pageMcf, query, {
  params: (q) => ({ ...q, status: tab.value === 'all' ? undefined : tab.value })
})
const counts = ref({})
const tabs = computed(() => [
  { key: 'all', label: t('common.status.all'), count: Object.values(counts.value).reduce((s, n) => s + Number(n || 0), 0) },
  ...Object.values(McfStatus).map((s) => ({ key: s, label: findDict(dict.ecom_mcf_status, s)?.label || s, count: counts.value[s] || 0 }))
])
async function loadCounts() {
  counts.value = (await mcfStatusCounts({ ...query })) || {}
}
function reload() {
  load()
  loadCounts()
}
function search() {
  doSearch()
  loadCounts()
}
function onTab() {
  selectedKeys.value = []
  doSearch()
}
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}
const detailRef = ref()
useRouteOpen({ id: (id) => detailRef.value.open(id), keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(reload)

const syncable = (r) => [McfStatus.SUBMITTING, McfStatus.SUBMITTED, McfStatus.OUTBOUND].includes(r.status)
const cancellable = (r) => [McfStatus.SUBMITTING, McfStatus.SUBMITTED].includes(r.status)
function afterChange() {
  selectedKeys.value = []
  reload()
  detailRef.value?.reload()
}
const syncing = ref(false)
async function sync(ids) {
  syncing.value = true
  try {
    showBatchResult(await syncMcf([...ids]), ids.length, RESULT_KEYS)
    afterChange()
  } finally {
    syncing.value = false
  }
}
const cancel = useAction(cancelMcf, { successKey: (st) => t(st === McfStatus.CANCELLED ? 'ecomMcf.list.cancelled' : 'ecomMcf.list.cancelRequested'), reload: afterChange })
const resolve = useAction(resolveMcf, { reload: afterChange })
const rowActions = (record) => [
  { type: 'view', onClick: () => detailRef.value.open(record.id) },
  { key: 'sync', label: t('ecomMcf.list.sync'), icon: SyncOutlined, perm: 'ecom:mcf:add', show: syncable(record), onClick: () => sync([record.id]) },
  { type: 'cancel', perm: 'ecom:mcf:cancel', show: cancellable(record), danger: true, confirm: { title: t('ecomMcf.list.cancelConfirm'), description: t('ecomMcf.list.cancelContent'), okType: 'danger' }, onClick: () => cancel(record.id) },
  { key: 'ship', label: t('ecomMcf.list.shipAll'), icon: CarOutlined, perm: 'ecom:mcf:cancel', show: record.status === McfStatus.EXCEPTION && !!record.trackingNo, confirm: t('ecomMcf.list.shipAllConfirm'), onClick: () => resolve(record.id, true) },
  { key: 'close', label: t('ecomMcf.list.close'), icon: StopOutlined, perm: 'ecom:mcf:cancel', show: record.status === McfStatus.EXCEPTION, confirm: t('ecomMcf.list.closeConfirm'), onClick: () => resolve(record.id, false) }
]
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.status-tabs {
  margin-top: -8px;
}
.status-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}
.tab-count {
  margin-left: 4px;
  color: var(--app-text-3);
  font-size: 12px;
}
.tip-icon {
  color: var(--app-text-3);
  cursor: help;
  align-self: center;
}
.warn {
  margin-left: 4px;
  color: var(--ant-color-warning, #faad14);
}
</style>
