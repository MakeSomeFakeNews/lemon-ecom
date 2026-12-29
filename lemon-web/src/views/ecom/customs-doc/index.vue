<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomCustoms.doc.destCountry')" name="destCountry"><CountryInput v-model:value="query.destCountry" /></a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" :placeholder="$t('ecomCustoms.doc.keywordPh')" allow-clear @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <a-tabs v-model:active-key="query.status" class="status-tabs" @change="search">
        <a-tab-pane key=""><template #tab>{{ $t('ecomCustoms.common.allStatus') }}<span class="tab-count">{{ allCount }}</span></template></a-tab-pane>
        <a-tab-pane v-for="s in dict.ecom_customs_status" :key="s.value"><template #tab>{{ s.label }}<span class="tab-count">{{ counts[s.value] || 0 }}</span></template></a-tab-pane>
      </a-tabs>
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:customsDoc:add'" type="primary" @click="createRef.open()">
          <template #icon><PlusOutlined /></template>{{ $t('ecomCustoms.doc.createTitle') }}
        </a-button>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination"
               :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <a v-if="column.key === 'docNo'" @click="detailRef.open(record.id)">{{ record.docNo }}</a>
          <DictTag v-else-if="column.key === 'status'" type="ecom_customs_status" :value="record.status" />
          <template v-else-if="column.key === 'tradeMode'"><DictTag v-if="record.tradeMode" type="ecom_trade_mode" :value="record.tradeMode" /><span v-else>-</span></template>
          <template v-else-if="column.key === 'totalAmount'">{{ money(record.totalAmount) }} {{ record.currency }}</template>
          <TableActions v-else-if="column.key === 'action'" :actions="[
            { type: 'detail', onClick: () => detailRef.open(record.id) },
            { type: 'delete', perm: 'ecom:customsDoc:remove', show: canDelete(record), confirm: $t('ecomCustoms.doc.deleteConfirm', { no: record.docNo }), onClick: () => remove(record.id) }
          ]" />
        </template>
      </a-table>
    </a-card>
    <CustomsDocCreate ref="createRef" @created="onCreated" />
    <CustomsDocDetail ref="detailRef" @changed="load" />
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
import CustomsDocCreate from './CustomsDocCreate.vue'
import CustomsDocDetail from './CustomsDocDetail.vue'
import { customsDocStatusCounts, deleteCustomsDoc, pageCustomsDoc } from '@/api/ecom/customs'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useLatest } from '@/composables/useLatest'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { money, qty } from '@/utils/number'
import { canDelete } from './customsDoc'

/** 报关单据：由头程货件生成（头程货件页勾选后带 ?inboundIds= 跳转过来），登记申报、放行，打印报关草单 / 发票 / 装箱单 / 申报要素 */
const { t } = useI18n()
const dict = useDict('ecom_customs_status')
const columns = [
  { title: t('ecomCustoms.doc.docNo'), key: 'docNo', dataIndex: 'docNo', width: 170, fixed: 'left' },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 96, dict: 'ecom_customs_status' },
  { title: t('ecomCustoms.doc.inbounds'), dataIndex: 'inboundNos', width: 200, ellipsis: true },
  { title: t('ecomCustoms.doc.destCountry'), dataIndex: 'destCountry', width: 90 },
  { title: t('ecomCustoms.doc.declarationNo'), dataIndex: 'declarationNo', width: 180 },
  { title: t('ecomCustoms.doc.declareDate'), dataIndex: 'declareDate', width: 110 },
  { title: t('ecomCustoms.doc.releaseDate'), dataIndex: 'releaseDate', width: 110 },
  { title: t('ecomCustoms.doc.broker'), dataIndex: 'broker', width: 140, ellipsis: true },
  { title: t('ecomCustoms.doc.exportPort'), dataIndex: 'exportPort', width: 110, ellipsis: true },
  { title: t('ecomCustoms.doc.tradeMode'), key: 'tradeMode', dataIndex: 'tradeMode', width: 150, dict: 'ecom_trade_mode' },
  {
    title: t('ecomCustoms.doc.totalAmount'),
    key: 'totalAmount',
    width: 150,
    align: 'right',
    exportColumns: [{ title: t('ecomCustoms.doc.totalAmount'), dataIndex: 'totalAmount' }, { title: t('ecomCustoms.info.currency'), dataIndex: 'currency' }]
  },
  { title: t('ecomCustoms.doc.boxCount'), dataIndex: 'boxCount', width: 80, align: 'right' },
  { title: t('ecomCustoms.doc.grossWeight'), dataIndex: 'grossWeight', width: 120, align: 'right', customRender: ({ text }) => qty(text, 3) },
  { title: t('ecomCustoms.common.createBy'), dataIndex: 'createByName', width: 100, ellipsis: true },
  { title: t('common.field.createTime'), dataIndex: 'createTime', width: 170 },
  actionColumn(2)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-customs-doc')
const showSearch = ref(true)
const emptyQuery = () => ({ status: '', destCountry: undefined, keyword: undefined })
const query = reactive(emptyQuery())
const counts = ref({})
const latestCounts = useLatest()
const allCount = computed(() => Object.values(counts.value).reduce((n, v) => n + Number(v || 0), 0))
const fetchPage = (p) => {
  const isCurrent = latestCounts.begin()
  customsDocStatusCounts({ destCountry: query.destCountry, keyword: query.keyword || undefined })
    .then((c) => {
      if (isCurrent()) counts.value = c || {}
    })
    .catch(() => {})
  return pageCustomsDoc(p)
}
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(fetchPage, query)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const createRef = ref()
const detailRef = ref()
useRouteOpen({ id: (id) => detailRef.value.open(id), keyword: (kw) => (query.keyword = kw), reload: () => search() })
const route = useRoute()
const router = useRouter()
onMounted(() => {
  load()
  const ids = String(route.query.inboundIds || '').split(',').map(Number).filter(Boolean)
  if (ids.length) {
    createRef.value.open(ids)
    router.replace({ query: {} })
  }
})
function onCreated(id, openDetail) {
  load()
  if (openDetail) detailRef.value.open(id)
}
const remove = useAction(deleteCustomsDoc, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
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
