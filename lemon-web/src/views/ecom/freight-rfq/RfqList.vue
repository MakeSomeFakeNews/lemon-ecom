<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomRfq.rfq.destCountry')" name="destCountry"><CountryInput v-model:value="query.destCountry" /></a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" :placeholder="$t('ecomRfq.rfq.keywordPh')" allow-clear @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>
    <a-card :bordered="false" class="page-card table-card">
      <a-tabs v-model:active-key="query.status" class="status-tabs" @change="search">
        <a-tab-pane key=""><template #tab>{{ $t('ecomRfq.rfq.allStatus') }}<span class="tab-count">{{ allCount }}</span></template></a-tab-pane>
        <a-tab-pane v-for="s in dict.ecom_freight_rfq_status" :key="s.value"><template #tab>{{ s.label }}<span class="tab-count">{{ counts[s.value] || 0 }}</span></template></a-tab-pane>
      </a-tabs>
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:freightRfq:add'" type="primary" @click="formRef.openCreate()"><template #icon><PlusOutlined /></template>{{ $t('ecomRfq.rfq.add') }}</a-button>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination" :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <a v-if="column.key === 'rfqNo'" @click="detailRef.open(record.id)">{{ record.rfqNo }}</a>
          <DictTag v-else-if="column.key === 'status'" type="ecom_freight_rfq_status" :value="record.status" />
          <template v-else-if="column.key === 'quoted'">{{ record.quotedCount }} / {{ record.supplierCount }}</template>
          <TableActions v-else-if="column.key === 'action'" :actions="[
            { type: 'detail', onClick: () => detailRef.open(record.id) },
            { type: 'edit', perm: 'ecom:freightRfq:edit', show: isDraft(record), onClick: () => formRef.openEdit(record) },
            { type: 'delete', perm: 'ecom:freightRfq:remove', show: canDelete(record), confirm: $t('ecomRfq.rfq.deleteConfirm', { no: record.rfqNo }), onClick: () => remove(record.id) }
          ]" />
        </template>
      </a-table>
    </a-card>
    <RfqForm ref="formRef" @success="afterSave" />
    <RfqDetail ref="detailRef" @changed="load" @edit="(r) => formRef.openEdit(r)" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { PlusOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import DictTag from '@/components/DictTag.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import CountryInput from '@/components/ecom/CountryInput.vue'
import RfqDetail from './RfqDetail.vue'
import RfqForm from './RfqForm.vue'
import { deleteFreightRfq, freightRfqStatusCounts, pageFreightRfq } from '@/api/ecom/freightRfq'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { qty } from '@/utils/number'
import { canDelete, isDraft } from './rfq'

/** 询价单列表：头程货件 / 发货计划详情中「询价」带 ?inboundId= / ?planId= 跳转过来时直接打开新增表单 */
const { t } = useI18n()
const dict = useDict('ecom_freight_rfq_status')
const columns = [
  { title: t('ecomRfq.rfq.rfqNo'), key: 'rfqNo', dataIndex: 'rfqNo', width: 160, fixed: 'left' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 96, dict: 'ecom_freight_rfq_status' },
  { title: t('ecomRfq.rfq.destCountry'), dataIndex: 'destCountry', width: 90 },
  { title: t('ecomRfq.rfq.destWarehouse'), dataIndex: 'destWarehouse', width: 150, ellipsis: true },
  { title: t('ecomRfq.rfq.boxCount'), dataIndex: 'boxCount', width: 80, align: 'right' },
  { title: t('ecomRfq.rfq.weight'), dataIndex: 'weight', width: 110, align: 'right', customRender: ({ text }) => qty(text, 3) },
  { title: t('ecomRfq.rfq.volume'), dataIndex: 'volume', width: 110, align: 'right', customRender: ({ text }) => qty(text) },
  { title: t('ecomRfq.rfq.quoted'), key: 'quoted', width: 100, exportValue: (r) => `${r.quotedCount} / ${r.supplierCount}` },
  { title: t('ecomRfq.rfq.deadline'), dataIndex: 'deadline', width: 170 },
  { title: t('ecomRfq.rfq.store'), dataIndex: 'storeName', width: 130, ellipsis: true },
  { title: t('ecomRfq.rfq.inbound'), dataIndex: 'inboundNo', width: 160 },
  { title: t('ecomRfq.rfq.appliedTo'), dataIndex: 'appliedInboundNo', width: 160 },
  { title: t('ecomRfq.rfq.createBy'), dataIndex: 'createByName', width: 100, ellipsis: true },
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 170 },
  actionColumn(3)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-freight-rfq')
const showSearch = ref(true)
const emptyQuery = () => ({ status: '', destCountry: undefined, keyword: undefined })
const query = reactive(emptyQuery())
const counts = ref({})
const allCount = computed(() => Object.values(counts.value).reduce((n, v) => n + Number(v || 0), 0))
const fetchPage = (p) => {
  freightRfqStatusCounts({ destCountry: query.destCountry, keyword: query.keyword || undefined }).then((c) => (counts.value = c || {})).catch(() => {})
  return pageFreightRfq(p)
}
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(fetchPage, query)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}
const formRef = ref()
const detailRef = ref()
useRouteOpen({ id: (id) => detailRef.value.open(id), keyword: (kw) => (query.keyword = kw), reload: () => search() })
const route = useRoute()
const router = useRouter()
onMounted(() => {
  load()
  const inboundId = Number(route.query.inboundId)
  const planId = Number(route.query.planId)
  if (inboundId || planId) {
    formRef.value.openCreate(inboundId ? { inboundId } : { planId })
    router.replace({ query: {} })
  }
})
function afterSave() {
  load()
  detailRef.value?.reload()
}
const remove = useAction(deleteFreightRfq, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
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
</style>
