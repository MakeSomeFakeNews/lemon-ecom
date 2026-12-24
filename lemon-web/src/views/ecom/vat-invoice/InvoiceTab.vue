<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('ecomVat.common.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :placeholder="$t('common.placeholder.all')" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.invoice.type')" name="invoiceType">
          <a-select v-model:value="query.invoiceType" allow-clear :placeholder="$t('common.placeholder.all')" :options="toOptions(dict.ecom_vat_invoice_type)" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.invoice.uploadStatus')" name="uploadStatus">
          <a-select v-model:value="query.uploadStatus" allow-clear :placeholder="$t('common.placeholder.all')" :options="toOptions(dict.ecom_vat_upload_status)" @change="search" />
        </a-form-item>
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomVat.invoice.keywordPh')" @press-enter="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomVat.invoice.date')" name="range">
          <a-range-picker v-model:value="query.range" value-format="YYYY-MM-DD" class="full" @change="search" />
        </a-form-item>
      </SearchForm>
    </a-card>
    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:vatInvoice:upload'" :disabled="!selectedKeys.length" @click="upload(selectedKeys)">
          <template #icon><CloudUploadOutlined /></template>{{ $t('ecomVat.invoice.upload') }}
        </a-button>
        <a-tooltip :title="$t('ecomVat.invoice.tip')"><InfoCircleOutlined class="tip-icon" /></a-tooltip>
      </TableToolbar>
      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :row-selection="{ ...rowSelection, getCheckboxProps: (r) => ({ disabled: !uploadable(r) }) }"
        :scroll="{ x: scrollX + 32, y: '100%' }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'invoiceNo'">
            <a @click="viewPdf(record)">{{ record.invoiceNo }}</a>
            <div v-if="record.originNo" class="sub-text">{{ $t('ecomVat.invoice.origin', { no: record.originNo }) }}</div>
          </template>
          <template v-else-if="column.key === 'invoiceType'"><DictTag type="ecom_vat_invoice_type" :value="record.invoiceType" /></template>
          <template v-else-if="['netAmount', 'vatAmount', 'grossAmount'].includes(column.key)">{{ money(record[column.key]) }}</template>
          <template v-else-if="column.key === 'creditedAmount'">{{ record.creditedAmount ? money(record.creditedAmount) : '-' }}</template>
          <template v-else-if="column.key === 'uploadStatus'">
            <DictTag type="ecom_vat_upload_status" :value="record.uploadStatus" />
            <a-tooltip v-if="record.uploadMsg" :title="record.uploadMsg"><ExclamationCircleOutlined class="warn" /></a-tooltip>
          </template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>
    <CreditModal ref="creditRef" @success="load" />
    <TransactionModal ref="transactionRef" @success="load" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { CloudUploadOutlined, ExclamationCircleOutlined, FilePdfOutlined, InfoCircleOutlined, NumberOutlined, RollbackOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import CreditModal from './CreditModal.vue'
import TransactionModal from './TransactionModal.vue'
import { pageVatInvoice, uploadVatInvoice, vatInvoicePdf } from '@/api/ecom/vatInvoice'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useTable } from '@/composables/useTable'
import { EcomPlatform, VatInvoiceType, VatUploadStatus } from '@/constants/enums'
import { toOptions } from '@/utils/dict'
import { money } from '@/utils/number'
import { showPdf } from '@/utils/print'
import { t } from '@/locales'
import { showBatchResult } from '../order/order'
import { UPLOAD_KEYS } from './vat'

/** 已开的发票与贷项发票：查看 PDF、开贷项发票、上传到亚马逊欧洲站 */
const dict = useDict('ecom_vat_invoice_type', 'ecom_vat_upload_status')
const columns = [
  { title: t('ecomVat.invoice.no'), key: 'invoiceNo', dataIndex: 'invoiceNo', width: 180, fixed: 'left' },
  { title: t('ecomVat.invoice.type'), key: 'invoiceType', dataIndex: 'invoiceType', width: 100, dict: 'ecom_vat_invoice_type' },
  { title: t('ecomVat.invoice.date'), dataIndex: 'invoiceDate', width: 110 },
  { title: t('ecomVat.common.orderNo'), dataIndex: 'platformOrderNo', width: 190 },
  { title: t('ecomVat.common.store'), dataIndex: 'storeName', width: 140, ellipsis: true },
  { title: t('ecomVat.common.buyer'), dataIndex: 'buyerName', width: 130, ellipsis: true },
  { title: t('ecomVat.common.vatNo'), dataIndex: 'sellerVatNo', width: 130 },
  { title: t('ecomVat.common.currency'), dataIndex: 'currency', width: 70 },
  { title: t('ecomVat.common.net'), key: 'netAmount', dataIndex: 'netAmount', width: 100, align: 'right' },
  { title: t('ecomVat.common.vat'), key: 'vatAmount', dataIndex: 'vatAmount', width: 90, align: 'right' },
  { title: t('ecomVat.common.gross'), key: 'grossAmount', dataIndex: 'grossAmount', width: 100, align: 'right' },
  { title: t('ecomVat.invoice.credited'), key: 'creditedAmount', dataIndex: 'creditedAmount', width: 100, align: 'right' },
  { title: t('ecomVat.invoice.uploadStatus'), key: 'uploadStatus', dataIndex: 'uploadStatus', width: 120, dict: 'ecom_vat_upload_status' },
  { title: t('ecomVat.invoice.uploadTime'), dataIndex: 'uploadTime', width: 160 },
  actionColumn(3)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-vat-invoice')
const showSearch = ref(true)
const emptyQuery = () => ({ storeId: undefined, invoiceType: undefined, uploadStatus: undefined, keyword: undefined, range: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, selectedKeys, rowSelection, load, search, onTableChange, exportAll } = useTable(pageVatInvoice, query, {
  params: ({ range, ...q }) => ({ ...q, beginDate: range?.[0], endDate: range?.[1] })
})
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const creditRef = ref()
const transactionRef = ref()
const uploadable = (r) => r.platform === EcomPlatform.AMAZON && [VatUploadStatus.NONE, VatUploadStatus.FAILED].includes(r.uploadStatus)
async function viewPdf(record) {
  showPdf(await vatInvoicePdf(record.id), record.invoiceNo)
}
async function upload(ids) {
  const list = [...ids]
  showBatchResult(await uploadVatInvoice(list), list.length, UPLOAD_KEYS)
  selectedKeys.value = []
  load()
}
const rowActions = (record) => [
  { key: 'pdf', label: 'PDF', icon: FilePdfOutlined, onClick: () => viewPdf(record) },
  { key: 'upload', label: t('ecomVat.invoice.upload'), icon: CloudUploadOutlined, perm: 'ecom:vatInvoice:upload', show: uploadable(record), onClick: () => upload([record.id]) },
  {
    key: 'credit',
    label: t('ecomVat.credit.title'),
    icon: RollbackOutlined,
    perm: 'ecom:vatInvoice:add',
    show: record.invoiceType === VatInvoiceType.INVOICE && Number(record.creditedAmount || 0) < Number(record.grossAmount),
    onClick: () => creditRef.value.open(record)
  },
  { key: 'transaction', label: t('ecomVat.credit.transactionId'), icon: NumberOutlined, perm: 'ecom:vatInvoice:add', show: record.invoiceType === VatInvoiceType.CREDIT_NOTE && uploadable(record), more: true, onClick: () => transactionRef.value.open(record) }
]
</script>

<style scoped>
.full {
  width: 100%;
}
.sub-text {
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
