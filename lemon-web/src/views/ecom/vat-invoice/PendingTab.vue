<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomVat.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomVat.pending.keywordPh')" @press-enter="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.pending.orderDate')" name="range">
          <a-range-picker v-model:value="query.range" value-format="YYYY-MM-DD" class="full" @change="search" />
        </a-form-item>
      </SearchForm>
    </a-card>
    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:vatInvoice:add'" type="primary" :disabled="!selectedKeys.length" @click="openGenerate(selectedKeys)">
          <template #icon><FileDoneOutlined /></template>{{ $t('ecomVat.pending.generate') }}
        </a-button>
        <a-tooltip :title="$t('ecomVat.pending.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :row-selection="{ ...rowSelection, getCheckboxProps: (r) => ({ disabled: !r.hasProfile }) }"
        :scroll="{ x: scrollX + 32, y: '100%' }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'marketplace'"><DictTag type="ecom_marketplace" :value="record.marketplace" /></template>
          <template v-else-if="column.key === 'amount'">{{ record.currency }} {{ money(record.totalAmount) }}</template>
          <template v-else-if="column.key === 'refundAmount'">{{ Number(record.refundAmount) ? money(record.refundAmount) : '-' }}</template>
          <template v-else-if="column.key === 'vatRate'">{{ percent(record.vatRate, 2) }}</template>
          <template v-else-if="column.key === 'hasProfile'">
            <a-tag :bordered="false" :color="record.hasProfile ? 'green' : 'red'">{{ record.hasProfile ? $t('ecomVat.pending.profileSet') : $t('ecomVat.pending.profileMissing') }}</a-tag>
          </template>
          <template v-else-if="column.key === 'action'">
            <TableActions :actions="[{ key: 'gen', label: $t('ecomVat.pending.generate'), icon: FileDoneOutlined, perm: 'ecom:vatInvoice:add', show: !!record.hasProfile, onClick: () => openGenerate([record.id]) }]" />
          </template>
        </template>
      </a-table>
    </a-card>

    <a-modal v-model:open="modalOpen" :title="$t('ecomVat.pending.confirmTitle', { n: targetIds.length })" :confirm-loading="saving" @ok="generate">
      <p>{{ $t('ecomVat.pending.confirmContent') }}</p>
      <a-checkbox v-if="userStore.hasPerm('ecom:vatInvoice:upload')" v-model:checked="upload">{{ $t('ecomVat.pending.uploadToo') }}</a-checkbox>
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { FileDoneOutlined, InfoCircleOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { generateVatInvoice, pageVatPending } from '@/api/ecom/vatInvoice'
import { useColumns } from '@/composables/useColumns'
import { useTable } from '@/composables/useTable'
import { useUserStore } from '@/store/user'
import { money } from '@/utils/number'
import { percent } from '@/components/charts/charts'
import { t } from '@/locales'
import { showBatchResult } from '../order/order'
import { GENERATE_KEYS } from './vat'

/** 待开票的订单：已发货、税额由卖家申报、还没有开票；批量开票，亚马逊订单可同时排队上传 */
const userStore = useUserStore()
const columns = [
  { title: t('ecomVat.common.orderNo'), dataIndex: 'platformOrderNo', width: 190 },
  { title: t('ecomVat.common.store'), dataIndex: 'storeName', width: 150, ellipsis: true },
  { title: t('ecomVat.common.marketplace'), key: 'marketplace', dataIndex: 'marketplace', width: 90, dict: 'ecom_marketplace' },
  { title: t('ecomVat.pending.orderDate'), dataIndex: 'orderTime', width: 160 },
  { title: t('ecomVat.common.buyer'), dataIndex: 'buyerName', width: 130, ellipsis: true },
  { title: t('ecomVat.pending.country'), dataIndex: 'shipCountry', width: 80 },
  {
    title: t('ecomVat.common.gross'),
    key: 'amount',
    width: 120,
    align: 'right',
    exportColumns: [
      { title: t('ecomVat.common.currency'), dataIndex: 'currency' },
      { title: t('ecomVat.common.gross'), dataIndex: 'totalAmount' }
    ]
  },
  { title: t('ecomVat.pending.refund'), key: 'refundAmount', dataIndex: 'refundAmount', width: 100, align: 'right' },
  { title: t('ecomVat.common.vatRate'), key: 'vatRate', dataIndex: 'vatRate', width: 90, align: 'right' },
  { title: t('ecomVat.pending.profile'), key: 'hasProfile', width: 100 },
  actionColumn(1, [t('ecomVat.pending.generate')])
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-vat-pending')
const showSearch = ref(true)
const emptyQuery = () => ({ storeId: undefined, keyword: undefined, range: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, selectedKeys, rowSelection, load, search, onTableChange, exportAll } = useTable(pageVatPending, query, {
  params: ({ range, ...q }) => ({ ...q, beginDate: range?.[0], endDate: range?.[1] })
})
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const modalOpen = ref(false)
const saving = ref(false)
const upload = ref(false)
const targetIds = ref([])
function openGenerate(ids) {
  targetIds.value = [...ids]
  modalOpen.value = true
}
async function generate() {
  saving.value = true
  try {
    const ids = targetIds.value
    showBatchResult(await generateVatInvoice({ orderIds: ids, upload: upload.value }), ids.length, GENERATE_KEYS)
    modalOpen.value = false
    selectedKeys.value = []
    load()
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.full {
  width: 100%;
}
.tip-icon {
  color: var(--app-text-3);
  cursor: help;
  align-self: center;
}
</style>
