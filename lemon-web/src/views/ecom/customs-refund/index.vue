<template>
  <div class="table-page">
    <a-card :bordered="false" class="page-card table-card">
      <a-alert type="info" show-icon :message="$t('ecomCustoms.refund.help')" class="help" />
      <div class="filters">
        <span>{{ $t('ecomCustoms.doc.declareDate') }}</span>
        <a-range-picker v-model:value="range" value-format="YYYY-MM-DD" :allow-clear="false" :presets="presets" @change="load" />
        <span>{{ $t('ecomCustoms.refund.totalRefund') }} <b class="total">{{ money(total.refundAmount) }}</b></span>
        <a-button class="export" :disabled="!rows.length" @click="doExport"><template #icon><DownloadOutlined /></template>{{ $t('common.action.export') }}</a-button>
      </div>
      <a-table row-key="docId" size="middle" :columns="columns" :data-source="rows" :loading="loading" :pagination="pagination" :scroll="{ x: scrollX, y: '100%' }"
               @change="(p) => applyPageChange(pagination, p)">
        <template #expandedRowRender="{ record }">
          <a-table row-key="materialId" size="small" :columns="lineColumns" :data-source="record.lines" :pagination="false">
            <template #bodyCell="{ column, record: l }">
              <template v-if="column.key === 'basis'">
                <a-tag :color="BASIS_COLORS[l.basis]">{{ $t(`ecomCustoms.refund.basis.${l.basis}`) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'refundAmount'">
                <span v-if="l.refundAmount != null">{{ money(l.refundAmount) }}</span>
                <span v-else class="warn">{{ l.refundRate == null ? $t('ecomCustoms.refund.noRate') : $t('ecomCustoms.refund.noCost') }}</span>
              </template>
            </template>
          </a-table>
        </template>
        <template #bodyCell="{ column, record }">
          <router-link v-if="column.key === 'docNo' && userStore.hasPerm('ecom:customsDoc:list')" :to="{ path: '/ecom/customs-doc', query: { id: record.docId } }">{{ record.docNo }}</router-link>
          <DictTag v-else-if="column.key === 'status'" type="ecom_customs_status" :value="record.status" />
          <template v-else-if="column.key === 'declareAmount'">{{ money(record.declareAmount) }} {{ record.currency }}</template>
          <template v-else-if="column.key === 'note'">
            <a-tag v-if="record.estimated" color="orange">{{ $t('ecomCustoms.refund.estimated') }}</a-tag>
            <a-tag v-if="record.incomplete" color="red">{{ $t('ecomCustoms.refund.incomplete') }}</a-tag>
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { DownloadOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import { applyPageChange, exportRows, localPagination, rangeParams, rangePresets, sumFields, thisMonth } from '@/components/ecom/ecomReport'
import { customsRefund } from '@/api/ecom/customs'
import { sumWidth } from '@/composables/useColumns'
import { RefundBasis } from '@/constants/enums'
import { useUserStore } from '@/store/user'
import { money, price, qty } from '@/utils/number'

/** 出口退税测算：按已申报、已放行的报关单据汇总可退税额（只供参考，不做申报），展开看各物料的计税依据来源 */
const { t } = useI18n()
const userStore = useUserStore()
const BASIS_COLORS = { [RefundBasis.INVOICE]: 'green', [RefundBasis.REF_COST]: 'orange', [RefundBasis.NONE]: 'red' }
const presets = rangePresets()
const range = ref(thisMonth())
const rows = ref([])
const loading = ref(false)
const pagination = reactive(localPagination(20))
const amount = (title, key, width = 140) => ({ title, key, dataIndex: key, width, align: 'right', kind: 'money', customRender: ({ text }) => money(text) })
const columns = [
  { title: t('ecomCustoms.doc.docNo'), key: 'docNo', dataIndex: 'docNo', width: 170 },
  { title: t('ecomCustoms.doc.declarationNo'), dataIndex: 'declarationNo', width: 180 },
  { title: t('ecomCustoms.doc.declareDate'), dataIndex: 'declareDate', width: 110 },
  { title: t('common.field.status'), key: 'status', dataIndex: 'status', width: 100, dict: 'ecom_customs_status' },
  { title: t('ecomCustoms.doc.destCountry'), dataIndex: 'destCountry', width: 90 },
  { title: t('ecomCustoms.doc.totalAmount'), key: 'declareAmount', dataIndex: 'declareAmount', width: 160, align: 'right' },
  amount(t('ecomCustoms.refund.costAmount'), 'costAmount'),
  amount(t('ecomCustoms.refund.refundAmount'), 'refundAmount'),
  {
    title: t('ecomCustoms.refund.note'),
    key: 'note',
    width: 200,
    exportValue: (r) => [r.estimated && t('ecomCustoms.refund.estimated'), r.incomplete && t('ecomCustoms.refund.incomplete')].filter(Boolean).join(' / ')
  }
]
const lineColumns = [
  { title: t('ecomCustoms.info.materialCode'), dataIndex: 'materialCode', width: 150 },
  { title: t('ecomCustoms.info.materialName'), dataIndex: 'materialName', ellipsis: true },
  { title: t('ecomCustoms.info.hsCode'), dataIndex: 'hsCode', width: 130 },
  { title: t('ecomCustoms.doc.materialQty'), dataIndex: 'qty', width: 100, align: 'right', customRender: ({ text }) => qty(text) },
  { title: t('ecomCustoms.refund.basisTitle'), key: 'basis', width: 130 },
  { title: t('ecomCustoms.refund.unitCost'), dataIndex: 'unitCost', width: 120, align: 'right', customRender: ({ text }) => (text == null ? '-' : price(text)) },
  { title: t('ecomCustoms.refund.costAmount'), dataIndex: 'costAmount', width: 130, align: 'right', customRender: ({ text }) => money(text) },
  { title: t('ecomCustoms.info.refundRate'), dataIndex: 'refundRate', width: 100, align: 'right', customRender: ({ text }) => qty(text) },
  { title: t('ecomCustoms.refund.refundAmount'), key: 'refundAmount', width: 140, align: 'right' }
]
const scrollX = sumWidth(columns) + 48
const total = computed(() => sumFields(rows.value, ['costAmount', 'refundAmount']))

let seq = 0
async function load() {
  const current = ++seq
  loading.value = true
  try {
    const res = await customsRefund(rangeParams(range.value))
    if (current !== seq) return
    rows.value = res || []
    pagination.current = 1
  } finally {
    if (current === seq) loading.value = false
  }
}
const doExport = () => exportRows(`${t('ecomCustoms.refund.title')}_${range.value.join('_')}`, columns, rows.value, { ...total.value, docNo: t('ecomCustoms.doc.total') })
onMounted(load)
</script>

<style scoped>
.help {
  margin-bottom: 12px;
}
.filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
}
.total {
  color: var(--app-primary);
  font-size: 16px;
}
.export {
  margin-left: auto;
}
.warn {
  color: var(--ant-color-warning, #faad14);
}
</style>
