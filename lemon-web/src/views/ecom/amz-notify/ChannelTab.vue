<template>
  <div class="table-page">
    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar v-model:size="size" v-model:checked="checked" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:amzNotify:edit'" type="primary" @click="formRef.openCreate()">
          <template #icon><PlusOutlined /></template>{{ $t('ecomNotify.channel.add') }}
        </a-button>
        <a-tooltip :title="$t('ecomNotify.channel.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="false" :scroll="{ x: scrollX, y: '100%' }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'subscriptionCount'">
            <a @click="subRef.open(record)">{{ $t('ecomNotify.channel.subCount', { n: record.subscriptionCount || 0 }) }}</a>
          </template>
          <template v-else-if="column.key === 'credentials'">
            <a-tag :bordered="false" :color="record.hasCredentials ? 'green' : 'default'">{{ record.hasCredentials ? $t('ecomNotify.channel.keySaved') : $t('ecomNotify.channel.keyMissing') }}</a-tag>
          </template>
          <template v-else-if="column.key === 'lastPollTime'">
            <span>{{ record.lastPollTime || '-' }}</span>
            <a-tooltip v-if="record.lastError" :title="record.lastError"><ExclamationCircleOutlined class="err" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'status'"><DictTag type="sys_common_status" :value="record.status" /></template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <ChannelForm ref="formRef" @success="load" />
    <SubscriptionModal ref="subRef" @changed="load" />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ApiOutlined, CloudDownloadOutlined, ExclamationCircleOutlined, InfoCircleOutlined, NotificationOutlined, PlusOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import ChannelForm from './ChannelForm.vue'
import SubscriptionModal from './SubscriptionModal.vue'
import { deleteNotifyChannel, listNotifyChannels, pollNotifyChannel, testNotifyChannel } from '@/api/ecom/amzNotify'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { STATUS_ENABLED } from '@/utils/constants'
import { t } from '@/locales'

/** 店铺的通知队列：连接信息、订阅、最近收取情况 */
const columns = [
  { title: t('ecomNotify.common.store'), dataIndex: 'storeName', width: 160, ellipsis: true },
  { title: t('ecomNotify.channel.queueArn'), dataIndex: 'queueArn', width: 320, ellipsis: true },
  { title: t('ecomNotify.channel.region'), dataIndex: 'region', width: 110 },
  { title: t('ecomNotify.channel.keys'), key: 'credentials', width: 100 },
  { title: t('ecomNotify.channel.subscriptions'), key: 'subscriptionCount', width: 110 },
  { title: t('ecomNotify.channel.lastPollTime'), key: 'lastPollTime', width: 190 },
  { title: t('ecomNotify.channel.lastReceived'), dataIndex: 'lastReceived', width: 100, align: 'right' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 80 },
  { title: t('common.field.remark'), dataIndex: 'remark', width: 160, ellipsis: true },
  actionColumn(5)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-amz-notify-channel')
const size = ref('middle')
const list = ref([])
const loading = ref(false)
const formRef = ref()
const subRef = ref()

async function load() {
  loading.value = true
  try {
    list.value = (await listNotifyChannels()) || []
  } finally {
    loading.value = false
  }
}
onMounted(load)

const test = useAction(testNotifyChannel, { successKey: (n) => t('ecomNotify.channel.testOk', { n }) })
const poll = useAction(pollNotifyChannel, { successKey: (r) => t('ecomNotify.common.result', r), reload: () => load(), loading })
const remove = useAction(deleteNotifyChannel, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
const rowActions = (record) => [
  { key: 'sub', label: t('ecomNotify.channel.subscriptions'), icon: NotificationOutlined, onClick: () => subRef.value.open(record) },
  { key: 'poll', label: t('ecomNotify.channel.poll'), icon: CloudDownloadOutlined, perm: 'ecom:amzNotify:process', show: record.status === STATUS_ENABLED, onClick: () => poll(record.id) },
  { key: 'test', label: t('ecomNotify.channel.test'), icon: ApiOutlined, perm: 'ecom:amzNotify:edit', onClick: () => test(record.id) },
  { type: 'edit', perm: 'ecom:amzNotify:edit', onClick: () => formRef.value.openEdit(record) },
  { type: 'delete', perm: 'ecom:amzNotify:edit', confirm: t('ecomNotify.channel.deleteConfirm'), onClick: () => remove(record.id) }
]
</script>

<style scoped>
.tip-icon {
  color: var(--app-text-3);
  cursor: help;
  align-self: center;
}
.err {
  margin-left: 4px;
  color: var(--status-critical, #cf1322);
}
</style>
