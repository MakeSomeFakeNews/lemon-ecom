<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecom.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.AMAZON" :placeholder="$t('common.placeholder.all')" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" :placeholder="$t('ecomFbaInbound.list.keywordPh')" allow-clear @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <a-tabs v-model:active-key="query.status" class="status-tabs" @change="search">
        <a-tab-pane key="">
          <template #tab>{{ $t('ecomFbaInbound.list.all') }}<span class="tab-count">{{ allCount }}</span></template>
        </a-tab-pane>
        <a-tab-pane v-for="s in dict.ecom_fba_plan_status" :key="s.value">
          <template #tab>{{ s.label }}<span class="tab-count">{{ counts[s.value] || 0 }}</span></template>
        </a-tab-pane>
      </a-tabs>
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-dropdown v-if="userStore.hasPerm('ecom:fbaInbound:add')">
          <a-button type="primary"><template #icon><PlusOutlined /></template>{{ $t('ecomFbaInbound.list.add') }}<DownOutlined /></a-button>
          <template #overlay>
            <a-menu @click="({ key }) => openCreate(key)">
              <a-menu-item :key="FbaPlanSource.MANUAL">{{ $t('ecomFbaInbound.list.addManual') }}</a-menu-item>
              <a-menu-item :key="FbaPlanSource.SHIPMENT_PLAN">{{ $t('ecomFbaInbound.list.addFromPlan') }}</a-menu-item>
              <a-menu-item :key="FbaPlanSource.INBOUND">{{ $t('ecomFbaInbound.list.addFromInbound') }}</a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
        <a-button @click="addressRef.open()"><template #icon><EnvironmentOutlined /></template>{{ $t('ecomFbaInbound.address.title') }}</a-button>
      </TableToolbar>

      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination"
               :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'planNo'">
            <a @click="wizardRef.open(record.id)">{{ record.planNo }}</a>
            <div v-if="record.planName" class="sub-text">{{ record.planName }}</div>
          </template>
          <template v-else-if="column.key === 'status'">
            <DictTag type="ecom_fba_plan_status" :value="record.status" />
            <a-tooltip v-if="record.runningBatch" :title="$t('ecomFbaInbound.common.processing')"><LoadingOutlined class="running" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'source'">
            <DictTag type="ecom_fba_plan_source" :value="record.sourceType" />
            <div v-if="record.sourceNo" class="sub-text">{{ record.sourceNo }}</div>
          </template>
          <template v-else-if="column.key === 'warehouse'">{{ record.fromWarehouseName || '-' }} → {{ record.toWarehouseName || '-' }}</template>
          <template v-else-if="column.key === 'totalQty'">{{ qty(record.totalQty) }}</template>
          <template v-else-if="column.key === 'placementFee'">{{ record.placementFee == null ? '-' : feeText(record.placementFee, record.placementCurrency) }}</template>
          <template v-else-if="column.key === 'transportFee'">{{ record.transportFee == null ? '-' : feeText(record.transportFee, record.transportCurrency) }}</template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <PlanForm ref="formRef" @success="afterSave" @address="addressRef.open()" />
    <SourceModal ref="sourceRef" @success="afterSave" />
    <PlanWizard ref="wizardRef" @changed="load" @edit="(r) => formRef.openEdit(r)" />
    <AddressModal ref="addressRef" @changed="formRef.reloadAddresses()" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import { DownOutlined, EnvironmentOutlined, LoadingOutlined, PlusOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import DictTag from '@/components/DictTag.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import AddressModal from './AddressModal.vue'
import PlanForm from './PlanForm.vue'
import PlanWizard from './PlanWizard.vue'
import SourceModal from './SourceModal.vue'
import { deleteFbaPlan, fbaPlanStatusCounts, pageFbaPlan } from '@/api/ecom/fbaInbound'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { useUserStore } from '@/store/user'
import { EcomPlatform, FbaPlanSource } from '@/constants/enums'
import { qty } from '@/utils/number'
import { canDelete, feeText, isDraft } from './fbaPlan'

/** FBA 入库计划：在系统内完成亚马逊建计划、装箱、分仓、运输，完成后生成头程货件（不用去卖家后台建货件） */
const { t } = useI18n()
const userStore = useUserStore()
const dict = useDict('ecom_fba_plan_status', 'ecom_fba_plan_source')

const columns = [
  { title: t('ecomFbaInbound.common.planNo'), key: 'planNo', dataIndex: 'planNo', width: 180, fixed: 'left' },
  { title: t('ecom.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 130, dict: 'ecom_fba_plan_status' },
  { title: t('ecomFbaInbound.common.source'), key: 'source', dataIndex: 'sourceType', width: 150, dict: 'ecom_fba_plan_source' },
  { title: t('ecomFbaInbound.common.totalQty'), key: 'totalQty', dataIndex: 'totalQty', width: 100, align: 'right' },
  { title: t('ecomFbaInbound.common.shipmentCount'), dataIndex: 'shipmentCount', width: 100, align: 'right' },
  { title: t('ecomFbaInbound.common.placementFee'), key: 'placementFee', dataIndex: 'placementFee', width: 130, align: 'right' },
  { title: t('ecomFbaInbound.common.transportFee'), key: 'transportFee', dataIndex: 'transportFee', width: 130, align: 'right' },
  { title: t('ecomFbaInbound.common.warehouse'), key: 'warehouse', width: 220, ellipsis: true },
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 170 },
  actionColumn(3)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-fba-inbound')
const showSearch = ref(true)

const emptyQuery = () => ({ storeId: undefined, status: '', keyword: undefined })
const query = reactive(emptyQuery())
const route = useRoute()
if (route.query.status) query.status = String(route.query.status)
const counts = ref({})
const allCount = computed(() => Object.values(counts.value).reduce((n, v) => n + Number(v || 0), 0))
const fetchPage = (p) => {
  fbaPlanStatusCounts({ storeId: query.storeId || undefined, keyword: query.keyword || undefined }).then((c) => (counts.value = c || {})).catch(() => {})
  return pageFbaPlan(p)
}
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(fetchPage, query)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const formRef = ref()
const sourceRef = ref()
const wizardRef = ref()
const addressRef = ref()
useRouteOpen({ id: (id) => wizardRef.value.open(id), keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(load)

const openCreate = (source) => (source === FbaPlanSource.MANUAL ? formRef.value.openCreate() : sourceRef.value.open(source))
/** 新增 / 生成草稿后直接进入向导；修改后刷新已打开的向导 */
function afterSave(id) {
  load()
  if (id) wizardRef.value.open(id)
  else wizardRef.value.reload()
}
const remove = useAction(deleteFbaPlan, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
const rowActions = (record) => [
  { type: 'detail', label: t('ecomFbaInbound.list.open'), onClick: () => wizardRef.value.open(record.id) },
  { type: 'edit', perm: 'ecom:fbaInbound:edit', show: isDraft(record) && !record.runningBatch, onClick: () => formRef.value.openEdit(record) },
  { type: 'delete', perm: 'ecom:fbaInbound:remove', show: canDelete(record), confirm: t('ecomFbaInbound.list.deleteConfirm', { no: record.planNo }), onClick: () => remove(record.id) }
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
.running {
  margin-left: 6px;
  color: var(--app-primary);
}
</style>
