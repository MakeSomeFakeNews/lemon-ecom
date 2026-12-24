<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomTransparency.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.AMAZON" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomTransparency.list.keywordPh')" @press-enter="search" />
        </a-form-item>
        <a-form-item name="lowOnly">
          <a-checkbox v-model:checked="query.lowOnly" @change="search">{{ $t('ecomTransparency.list.lowOnly') }}</a-checkbox>
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:transparency:edit'" type="primary" @click="formRef.openCreate(query.storeId)">
          <template #icon><PlusOutlined /></template>{{ $t('ecomTransparency.list.add') }}
        </a-button>
        <a-button v-perm="'ecom:transparency:import'" @click="voidRef.open()">
          <template #icon><StopOutlined /></template>{{ $t('ecomTransparency.void.title') }}
        </a-button>
        <a-tooltip :title="$t('ecomTransparency.list.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination" :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'availableQty'">
            <span :class="{ low: isLow(record) }">{{ record.availableQty }}</span>
            <a-tooltip v-if="isLow(record)" :title="$t('ecomTransparency.list.lowTip', { n: record.warnQty })"><WarningOutlined class="low icon" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'status'"><DictTag type="sys_common_status" :value="record.status" /></template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <SkuForm ref="formRef" @success="load" />
    <ImportModal ref="importRef" @success="load" />
    <PrintModal ref="printRef" @success="load" />
    <BatchModal ref="batchRef" />
    <VoidModal ref="voidRef" @success="load" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { HistoryOutlined, InfoCircleOutlined, PlusOutlined, PrinterOutlined, StopOutlined, UploadOutlined, WarningOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import BatchModal from './BatchModal.vue'
import ImportModal from './ImportModal.vue'
import PrintModal from './PrintModal.vue'
import SkuForm from './SkuForm.vue'
import VoidModal from './VoidModal.vue'
import { deleteTransparency, pageTransparency } from '@/api/ecom/transparency'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { EcomPlatform } from '@/constants/enums'
import { STATUS_ENABLED } from '@/utils/constants'
import { t } from '@/locales'

/** 亚马逊透明计划：登记 SKU、导入透明码、按数量分配并打印标签，余量不足时提醒 */
const columns = [
  { title: t('ecomTransparency.common.sku'), dataIndex: 'sellerSku', width: 180, fixed: 'left' },
  { title: 'ASIN', dataIndex: 'asin', width: 120 },
  { title: t('ecomTransparency.common.title'), dataIndex: 'title', width: 240, ellipsis: true },
  { title: t('ecomTransparency.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: 'GTIN', dataIndex: 'gtin', width: 140 },
  { title: t('ecomTransparency.list.available'), key: 'availableQty', dataIndex: 'availableQty', width: 90, align: 'right' },
  { title: t('ecomTransparency.list.warnQty'), dataIndex: 'warnQty', width: 90, align: 'right' },
  { title: t('ecomTransparency.list.used'), dataIndex: 'usedQty', width: 90, align: 'right' },
  { title: t('ecomTransparency.list.voided'), dataIndex: 'voidQty', width: 90, align: 'right' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 80, dict: 'sys_common_status' },
  { title: t('common.field.remark'), dataIndex: 'remark', width: 160, ellipsis: true },
  actionColumn(5)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-transparency')
const showSearch = ref(true)
const emptyQuery = () => ({ storeId: undefined, keyword: undefined, lowOnly: false })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(pageTransparency, query)
useRouteOpen({ keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const formRef = ref()
const importRef = ref()
const printRef = ref()
const batchRef = ref()
const voidRef = ref()
const isLow = (r) => r.status === STATUS_ENABLED && r.warnQty > 0 && r.availableQty < r.warnQty
const remove = useAction(deleteTransparency, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
const rowActions = (record) => [
  { key: 'print', label: t('ecomTransparency.print.action'), icon: PrinterOutlined, perm: 'ecom:transparency:print', show: record.status === STATUS_ENABLED && record.availableQty > 0, onClick: () => printRef.value.open(record) },
  { key: 'import', label: t('ecomTransparency.import.title'), icon: UploadOutlined, perm: 'ecom:transparency:import', onClick: () => importRef.value.open(record) },
  { key: 'batch', label: t('ecomTransparency.batch.title'), icon: HistoryOutlined, onClick: () => batchRef.value.open(record) },
  { type: 'edit', perm: 'ecom:transparency:edit', more: true, onClick: () => formRef.value.openEdit(record) },
  { type: 'delete', perm: 'ecom:transparency:edit', more: true, confirm: t('ecomTransparency.list.deleteConfirm'), onClick: () => remove(record.id) }
]
</script>

<style scoped>
.tip-icon {
  color: var(--app-text-3);
  cursor: help;
  align-self: center;
}
.low {
  color: var(--status-critical, #cf1322);
  font-weight: 600;
}
.icon {
  margin-left: 4px;
}
</style>
