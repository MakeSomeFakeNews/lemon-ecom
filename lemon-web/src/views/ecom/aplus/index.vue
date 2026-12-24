<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomAplus.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.AMAZON" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.status')" name="status">
          <a-select v-model:value="query.status" allow-clear :placeholder="$t('common.placeholder.all')" :options="toOptions(dict.ecom_aplus_status)" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomAplus.list.keywordPh')" @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:aplus:edit'" type="primary" @click="formRef.openCreate(query.storeId)">
          <template #icon><PlusOutlined /></template>{{ $t('ecomAplus.form.add') }}
        </a-button>
        <a-tooltip :title="query.storeId ? '' : $t('ecomAplus.list.syncTip')">
          <a-button v-perm="'ecom:aplus:edit'" :disabled="!query.storeId" :loading="syncing" @click="sync(query.storeId)">
            <template #icon><SyncOutlined /></template>{{ $t('ecomAplus.list.sync') }}
          </a-button>
        </a-tooltip>
        <a-tooltip :title="$t('ecomAplus.list.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination" :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'name'"><a @click="detailRef.open(record)">{{ record.name }}</a></template>
          <template v-else-if="column.key === 'status'">
            <DictTag type="ecom_aplus_status" :value="record.status" />
            <a-tooltip v-if="record.errorMsg" :title="record.errorMsg"><ExclamationCircleOutlined class="warn" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'dirty'">
            <a-tag v-if="record.dirty" color="orange" :bordered="false">{{ $t('ecomAplus.list.dirty') }}</a-tag>
            <span v-else>-</span>
          </template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <AplusDetail ref="detailRef" @edit="(d) => formRef.openEdit(d)" @changed="load" />
    <AplusForm ref="formRef" @success="afterSave" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ExclamationCircleOutlined, InfoCircleOutlined, PlusOutlined, StopOutlined, SyncOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import AplusDetail from './AplusDetail.vue'
import AplusForm from './AplusForm.vue'
import { deleteAplus, pageAplus, suspendAplus, syncAplus } from '@/api/ecom/aplus'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { AplusStatus, EcomPlatform } from '@/constants/enums'
import { toOptions } from '@/utils/dict'
import { t } from '@/locales'

/** 亚马逊 A+ 页面：同步、编辑、校验、保存到亚马逊、提交审核 */
const dict = useDict('ecom_aplus_status')
const columns = [
  { title: t('ecomAplus.common.name'), key: 'name', dataIndex: 'name', width: 260, ellipsis: true, fixed: 'left' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 130, dict: 'ecom_aplus_status' },
  { title: t('ecomAplus.list.local'), key: 'dirty', dataIndex: 'dirty', width: 110 },
  { title: t('ecomAplus.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: t('ecomAplus.common.locale'), dataIndex: 'locale', width: 80 },
  { title: t('ecomAplus.list.type'), dataIndex: 'contentType', width: 100 },
  { title: t('ecomAplus.list.asinCount'), dataIndex: 'asinCount', width: 90, align: 'right' },
  { title: t('ecomAplus.list.amzUpdateTime'), dataIndex: 'amzUpdateTime', width: 160 },
  { title: t('ecomAplus.list.submitTime'), dataIndex: 'submitTime', width: 160 },
  { title: t('ecomAplus.list.syncTime'), dataIndex: 'syncTime', width: 160 },
  { title: t('common.field.remark'), dataIndex: 'remark', width: 160, ellipsis: true },
  actionColumn(4)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-aplus')
const showSearch = ref(true)
const emptyQuery = () => ({ storeId: undefined, status: undefined, keyword: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(pageAplus, query)
const detailRef = ref()
const formRef = ref()
useRouteOpen({ id: (id) => detailRef.value.open({ id }), keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}
function afterSave() {
  load()
  detailRef.value.reload()
}

const syncing = ref(false)
const sync = useAction(syncAplus, { successKey: (r) => t('ecomAplus.list.syncDone', r), loading: syncing, reload: () => load() })
const remove = useAction(deleteAplus, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
const suspend = useAction(suspendAplus, { successKey: 'ecomAplus.action.suspended', reload: () => load() })
const rowActions = (record) => [
  { type: 'view', onClick: () => detailRef.value.open(record) },
  { type: 'edit', perm: 'ecom:aplus:edit', show: record.status !== AplusStatus.SUBMITTED, onClick: () => formRef.value.openEdit(record) },
  { key: 'suspend', label: t('ecomAplus.action.suspend'), icon: StopOutlined, perm: 'ecom:aplus:submit', danger: true, show: record.status === AplusStatus.APPROVED, confirm: { title: t('ecomAplus.action.suspendConfirm'), okType: 'danger' }, onClick: () => suspend(record.id) },
  { type: 'delete', perm: 'ecom:aplus:edit', show: [AplusStatus.LOCAL, AplusStatus.REMOVED].includes(record.status), confirm: t('ecomAplus.list.deleteConfirm'), onClick: () => remove(record.id) }
]
</script>

<style scoped>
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
