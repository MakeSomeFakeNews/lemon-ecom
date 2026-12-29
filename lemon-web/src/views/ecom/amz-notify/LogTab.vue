<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomNotify.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.AMAZON" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomNotify.common.type')" name="notificationType">
          <a-select v-model:value="query.notificationType" allow-clear :placeholder="$t('common.placeholder.all')" :options="toOptions(dict.ecom_amz_notification_type)" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.status')" name="status">
          <a-select v-model:value="query.status" allow-clear :placeholder="$t('common.placeholder.all')" :options="toOptions(dict.ecom_amz_notification_status)" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomNotify.log.bizKey')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomNotify.log.keywordPh')" @press-enter="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomNotify.log.receiveTime')" name="range">
          <a-range-picker v-model:value="query.range" value-format="YYYY-MM-DD" class="full" @change="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:amzNotify:process'" :disabled="!selectedKeys.length" @click="retry(selectedKeys)">
          <template #icon><RedoOutlined /></template>{{ $t('ecomNotify.log.retry') }}
        </a-button>
      </TableToolbar>
      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :row-selection="{ ...rowSelection, getCheckboxProps: (r) => ({ disabled: r.status === AmzNotificationStatus.DONE }) }"
        :scroll="{ x: scrollX, y: '100%' }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'notificationType'"><DictTag type="ecom_amz_notification_type" :value="record.notificationType" /></template>
          <template v-else-if="column.key === 'status'"><DictTag type="ecom_amz_notification_status" :value="record.status" /></template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <a-modal v-model:open="detailOpen" :title="$t('ecomNotify.log.payload')" :width="760" :footer="null">
      <pre class="payload">{{ payload }}</pre>
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { RedoOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { getNotifyLog, pageNotifyLog, retryNotifyLog } from '@/api/ecom/amzNotify'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useTable } from '@/composables/useTable'
import { useLatest } from '@/composables/useLatest'
import { toOptions } from '@/utils/dict'
import { AmzNotificationStatus, EcomPlatform } from '@/constants/enums'
import { t } from '@/locales'

/** 通知日志：收到的通知、处理结果，失败和已忽略的可重新处理 */
const dict = useDict('ecom_amz_notification_type', 'ecom_amz_notification_status')
const columns = [
  { title: t('ecomNotify.log.receiveTime'), dataIndex: 'createTime', width: 160 },
  { title: t('ecomNotify.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: t('ecomNotify.common.type'), key: 'notificationType', dataIndex: 'notificationType', width: 130, dict: 'ecom_amz_notification_type' },
  { title: t('ecomNotify.log.bizKey'), dataIndex: 'bizKey', width: 190, ellipsis: true },
  { title: t('ecomNotify.log.eventTime'), dataIndex: 'eventTime', width: 160 },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 90, dict: 'ecom_amz_notification_status' },
  { title: t('ecomNotify.log.message'), dataIndex: 'message', width: 280, ellipsis: true },
  { title: t('ecomNotify.log.attempts'), dataIndex: 'attempts', width: 90, align: 'right' },
  { title: t('ecomNotify.log.nextTime'), dataIndex: 'nextTime', width: 160 },
  { title: t('ecomNotify.log.notificationId'), dataIndex: 'notificationId', width: 280, ellipsis: true },
  actionColumn(2, [t('ecomNotify.log.payload')])
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-amz-notify-log')
const showSearch = ref(true)
const emptyQuery = () => ({ storeId: undefined, notificationType: undefined, status: undefined, keyword: undefined, range: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, selectedKeys, rowSelection, load, search, onTableChange, exportAll } = useTable(pageNotifyLog, query, {
  params: ({ range, ...q }) => ({ ...q, beginDate: range?.[0], endDate: range?.[1] })
})
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const detailOpen = ref(false)
const payload = ref('')
const latestOpenPayload = useLatest()
async function openPayload(record) {
  const isCurrent = latestOpenPayload.begin()
  const d = await getNotifyLog(record.id)
  if (!isCurrent()) return
  try {
    payload.value = JSON.stringify(JSON.parse(d.payload), null, 2)
  } catch {
    payload.value = d.payload
  }
  detailOpen.value = true
}
const retry = useAction(retryNotifyLog, {
  successKey: (r) => t('ecomNotify.common.result', r),
  reload: () => {
    selectedKeys.value = []
    return load()
  }
})
const rowActions = (record) => [
  { type: 'view', label: t('ecomNotify.log.payload'), onClick: () => openPayload(record) },
  { key: 'retry', label: t('ecomNotify.log.retry'), icon: RedoOutlined, perm: 'ecom:amzNotify:process', show: record.status !== AmzNotificationStatus.DONE, onClick: () => retry([record.id]) }
]
</script>

<style scoped>
.full {
  width: 100%;
}
.payload {
  max-height: 60vh;
  overflow: auto;
  margin: 0;
  font-size: 12px;
}
</style>
