<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomOrder.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :placeholder="$t('common.placeholder.all')" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" :placeholder="$t('ecomOrder.inbound.keywordPh')" allow-clear @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <a-tabs v-model:active-key="query.status" class="status-tabs" @change="search">
        <a-tab-pane key="">
          <template #tab>{{ $t('ecomOrder.inbound.allStatus') }}<span class="tab-count">{{ allCount }}</span></template>
        </a-tab-pane>
        <a-tab-pane v-for="s in dict.ecom_inbound_status" :key="s.value">
          <template #tab>{{ s.label }}<span class="tab-count">{{ counts[s.value] || 0 }}</span></template>
        </a-tab-pane>
      </a-tabs>
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:inbound:add'" type="primary" @click="form.openCreate()">
          <template #icon><PlusOutlined /></template>{{ $t('ecomOrder.inbound.addTitle') }}
        </a-button>
        <BatchActionBar v-if="selectedKeys.length" :count="selectedKeys.length" :actions="batchActions" @clear="selectedKeys = []" />
      </TableToolbar>

      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :row-selection="rowSelection"
        :scroll="{ x: scrollX + 32, y: '100%' }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'docNo'">
            <a @click="openDetail(record)">{{ record.docNo }}</a>
          </template>
          <template v-else-if="column.key === 'trackingNo'">
            <div class="ellipsis" :title="record.trackingNo">{{ record.trackingNo || '-' }}</div>
            <div v-if="record.carrier" class="sub-text ellipsis">{{ record.carrier }}</div>
          </template>
          <template v-else-if="column.key === 'etaDate'">
            <div>{{ record.etaDate || '-' }}</div>
            <div v-if="etaHint(record)" :class="['sub-text', { danger: etaHint(record).overdue }]">{{ etaHint(record).text }}</div>
          </template>
          <template v-else-if="column.key === 'totalQty'">{{ qty(record.totalQty) }}</template>
          <template v-else-if="column.key === 'cost'">
            <div class="nowrap">{{ baseMoney(totalCost(record)) }}</div>
            <div class="sub-text nowrap">{{ money(record.freight) }} / {{ money(record.duty) }} / {{ money(record.otherCost) }}</div>
          </template>
          <template v-else-if="column.key === 'status'">
            <DictTag type="ecom_inbound_status" :value="record.status" />
          </template>
          <template v-else-if="column.key === 'action'">
            <TableActions :actions="rowActions(record)" />
          </template>
        </template>
      </a-table>
    </a-card>

    <InboundForm ref="form" @success="afterChange" />
    <InboundDetail ref="detail" @changed="load" @edit="(r) => form.openEdit(r)" @costs="(r) => form.openCosts(r)" @receive="openReceive" />
    <DateConfirmModal ref="dateModal" :label="$t('ecomOrder.inbound.receiveDate')" @done="afterChange" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import dayjs from 'dayjs'
import { message } from 'ant-design-vue'
import { DollarOutlined, FileProtectOutlined, ImportOutlined, PlusOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import DictTag from '@/components/DictTag.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import BatchActionBar from '@/components/ecom/BatchActionBar.vue'
import DateConfirmModal from '@/components/ecom/DateConfirmModal.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import InboundForm from './InboundForm.vue'
import InboundDetail from './InboundDetail.vue'
import { cancelEcomInbound, deleteEcomInbound, ecomInboundStatusCounts, pageEcomInbound, receiveEcomInbound, submitEcomInbound } from '@/api/ecom/inbound'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { InboundStatus } from '@/constants/enums'
import { money, qty } from '@/utils/number'
import { baseMoney } from '../order/order'
import { canCancel, canDelete, canEditCosts, canReceive, isDraft, totalCost } from './inbound'

/**
 * 头程货件：本地仓 → 平台仓（FBA 等）的调拨。草稿 → 提交发运（配置了审批流程时先审批，生成在途调拨单）→ 签收（调拨收货，平台仓库存增加，
 * 头程运费 / 关税 / 其他费用按数量分摊为单件头程成本）。已发运 / 已签收后可补录物流与费用
 */
const { t } = useI18n()
const dict = useDict('ecom_inbound_status')

const columns = [
  { title: t('ecomOrder.common.docNo'), key: 'docNo', dataIndex: 'docNo', width: 170, fixed: 'left' },
  { title: t('ecomOrder.common.store'), dataIndex: 'storeName', width: 140, ellipsis: true },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 96, dict: 'ecom_inbound_status' },
  { title: t('ecomOrder.inbound.shipmentId'), dataIndex: 'shipmentId', width: 150, ellipsis: true },
  { title: t('ecomOrder.inbound.fromWarehouse'), dataIndex: 'fromWarehouseName', width: 140, ellipsis: true },
  { title: t('ecomOrder.inbound.toWarehouse'), dataIndex: 'toWarehouseName', width: 160, ellipsis: true },
  { title: t('ecomOrder.common.channel'), dataIndex: 'channelName', width: 140, ellipsis: true },
  {
    title: t('ecomOrder.common.trackingNo'),
    key: 'trackingNo',
    width: 180,
    exportColumns: [
      { title: t('ecomOrder.common.carrier'), dataIndex: 'carrier' },
      { title: t('ecomOrder.common.trackingNo'), dataIndex: 'trackingNo' }
    ]
  },
  { title: t('ecomOrder.inbound.shipDate'), dataIndex: 'shipDate', width: 110 },
  { title: t('ecomOrder.inbound.etaDate'), key: 'etaDate', dataIndex: 'etaDate', width: 120 },
  { title: t('ecomOrder.inbound.receiveDate'), dataIndex: 'receiveDate', width: 110 },
  { title: t('ecomOrder.inbound.boxCount'), dataIndex: 'boxCount', width: 70, align: 'right' },
  { title: t('ecomOrder.inbound.totalQty'), key: 'totalQty', dataIndex: 'totalQty', width: 100, align: 'right' },
  {
    title: t('ecomOrder.inbound.totalCost'),
    key: 'cost',
    width: 170,
    align: 'right',
    exportColumns: [
      { title: t('ecomOrder.inbound.freight'), dataIndex: 'freight' },
      { title: t('ecomOrder.inbound.duty'), dataIndex: 'duty' },
      { title: t('ecomOrder.inbound.otherCost'), dataIndex: 'otherCost' },
      { title: t('ecomOrder.inbound.totalCost'), exportValue: totalCost }
    ]
  },
  { title: t('ecomOrder.inbound.transferDoc'), dataIndex: 'transferDocNo', width: 170 },
  { title: t('ecomOrder.common.createBy'), dataIndex: 'createByName', width: 110, ellipsis: true },
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 170 },
  // 查看、编辑、提交发运 / 签收（按状态互斥）、删除 / 更多
  actionColumn(4, [t('common.action.view')])
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-inbound')
const showSearch = ref(true)

const emptyQuery = () => ({ storeId: undefined, status: '', keyword: undefined })
const query = reactive(emptyQuery())
// 从看板、首页待办跳转过来时带上状态（?status=SHIPPED）
const route = useRoute()
if (route.query.status) query.status = String(route.query.status)
if (route.query.keyword) query.keyword = String(route.query.keyword)
const counts = ref({})
const allCount = computed(() => Object.values(counts.value).reduce((n, v) => n + Number(v || 0), 0))
/** 标签页计数：条件与列表相同、不含状态，列表每次加载时一起刷新 */
const fetchPage = (p) => {
  ecomInboundStatusCounts({ storeId: query.storeId || undefined, keyword: query.keyword || undefined }).then((c) => (counts.value = c || {})).catch(() => {})
  return pageEcomInbound(p)
}
const { list, loading, size, pagination, selectedKeys, rowSelection, load, search, onTableChange, exportAll } = useTable(fetchPage, query)
/** 勾选的货件合并生成一张报关单据（跳转到报关单据页，带上货件） */
const router = useRouter()
const batchActions = [
  { key: 'customs', label: t('ecomCustoms.doc.createTitle'), icon: FileProtectOutlined, perm: 'ecom:customsDoc:add', primary: true,
    run: () => router.push({ path: '/ecom/customs-doc', query: { inboundIds: selectedKeys.value.join(',') } }) }
]

/** 已发运未签收：按预计到达提示剩余 / 超期天数 */
function etaHint(r) {
  if (r.status !== InboundStatus.SHIPPED || !r.etaDate) return null
  const left = dayjs(r.etaDate).startOf('day').diff(dayjs().startOf('day'), 'day')
  if (left < 0) return { overdue: true, text: t('ecomOrder.inbound.overdueHint', { n: -left }) }
  return r.shipDate ? { overdue: false, text: t('ecomOrder.inbound.transitHint', { n: dayjs().startOf('day').diff(dayjs(r.shipDate), 'day') }) } : null
}

function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const form = ref()
const detail = ref()
const dateModal = ref()
const openDetail = (record) => detail.value.open(record.id)
function afterChange() {
  load()
  detail.value?.reload()
}
useRouteOpen({ id: (id) => detail.value.open(id), keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(load)

/** 提交发运：返回 true 表示进入审批 */
const submit = useAction(submitEcomInbound, {
  successKey: (res) => (res ? t('ecomOrder.inbound.submitted') : t('ecomOrder.inbound.shipped')),
  reload: afterChange
})
const cancel = useAction(cancelEcomInbound, { successKey: 'ecomOrder.inbound.cancelled', reload: afterChange })
const remove = useAction(deleteEcomInbound, { successKey: 'common.msg.deleteSuccess', reload: afterChange })

function openReceive(record) {
  dateModal.value.open({
    title: t('ecomOrder.inbound.receiveTitle', { no: record.docNo }),
    content: t('ecomOrder.inbound.receiveContent'),
    action: async (date) => {
      await receiveEcomInbound(record.id, date)
      message.success(t('ecomOrder.inbound.received'))
    }
  })
}

const rowActions = (record) => [
  { type: 'view', onClick: () => openDetail(record) },
  { type: 'edit', perm: 'ecom:inbound:edit', show: isDraft(record), onClick: () => form.value.openEdit(record) },
  {
    type: 'submit',
    label: t('ecomOrder.inbound.submit'),
    perm: 'ecom:inbound:ship',
    show: isDraft(record),
    confirm: { title: t('ecomOrder.inbound.submitConfirm', { no: record.docNo }), description: t('ecomOrder.inbound.submitContent') },
    onClick: () => submit(record.id)
  },
  { key: 'receive', label: t('ecomOrder.inbound.receive'), icon: ImportOutlined, perm: 'ecom:inbound:receive', show: canReceive(record), onClick: () => openReceive(record) },
  {
    type: 'delete',
    perm: 'ecom:inbound:remove',
    show: canDelete(record),
    confirm: { title: t('ecomOrder.inbound.deleteConfirm', { no: record.docNo }), okType: 'danger' },
    onClick: () => remove(record.id)
  },
  { key: 'costs', label: t('ecomOrder.inbound.costs'), icon: DollarOutlined, perm: 'ecom:inbound:edit', show: canEditCosts(record), more: true, onClick: () => form.value.openCosts(record) },
  {
    type: 'cancel',
    label: t('ecomOrder.inbound.cancel'),
    perm: 'ecom:inbound:edit',
    show: canCancel(record),
    more: true,
    danger: true,
    confirm: { title: t('ecomOrder.inbound.cancelConfirm', { no: record.docNo }), okType: 'danger' },
    onClick: () => cancel(record.id)
  }
]
</script>

<style scoped>
.tab-count {
  margin-left: 4px;
  color: var(--app-text-3);
  font-size: 12px;
}
.status-tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.ellipsis {
  max-width: 164px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.danger {
  color: var(--status-critical);
}
.nowrap {
  white-space: nowrap;
}
</style>
