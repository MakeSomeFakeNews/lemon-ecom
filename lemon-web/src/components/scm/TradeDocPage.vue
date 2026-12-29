<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="activeSearch" @reset="resetQuery">
        <a-form-item :label="$t('scm.trade.docNo')" name="docNo">
          <a-input v-model:value="query.docNo" :placeholder="$t('scm.trade.inputDocNo')" allow-clear />
        </a-form-item>
        <a-form-item :label="$t('scm.trade.orderNo')" name="orderNo">
          <a-input v-model:value="query.orderNo" :placeholder="$t('scm.trade.inputOrderNo')" allow-clear />
        </a-form-item>
        <a-form-item :label="orderConf.partnerLabel" name="partnerId">
          <PartnerSelect v-model:value="query.partnerId" :type="orderConf.partner" :placeholder="$t('common.placeholder.all')" allow-clear />
        </a-form-item>
        <a-form-item :label="$t('scm.trade.warehouse')" name="warehouseId">
          <WarehouseSelect v-model:value="query.warehouseId" :placeholder="$t('common.placeholder.all')" />
        </a-form-item>
        <a-form-item :label="$t('scm.trade.bizDate')" name="range">
          <a-range-picker v-model:value="query.range" value-format="YYYY-MM-DD" style="width: 100%" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <!-- 业务参数「进销存单据先存草稿」开启或有草稿时显示「单据」「草稿」页签，否则只有单据列表（不显示页签栏） -->
      <a-tabs v-model:active-key="tab" :class="{ 'no-tab-bar': !showTabs }" @change="onTab">
        <a-tab-pane key="doc" :tab="$t('scm.trade.tabDocs')">
          <TableToolbar
            :exporter="exportAll"
            v-model:size="size"
            v-model:checked="checked"
            v-model:show-search="showSearch"
            :columns="columns"
            @refresh="load"
          >
            <a-button v-perm="`scm:${kind}:add`" type="primary" @click="tradeForm.openCreate()">
              <template #icon><PlusOutlined /></template>{{ $t('scm.trade.addKind', { kind: conf.label }) }}
            </a-button>
          </TableToolbar>

          <a-table
            row-key="id"
            :size="size"
            :columns="visibleColumns"
            :data-source="list"
            :loading="loading"
            :pagination="pagination"
            :scroll="{ x: scrollX, y: '100%' }"
            @change="onTableChange"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'docNo'">
                <a @click="openDetail(record)">{{ record.docNo }}</a>
              </template>
              <template v-else-if="column.key === 'orderNo'">
                <a-tag v-if="record.orderSource === OrderSource.DIRECT" color="blue" :bordered="false">{{ $t('scm.trade.direct') }}</a-tag>
                <span v-else>{{ record.orderNo }}</span>
              </template>
              <template v-else-if="column.key === 'warehouse'">
                <WarehouseNames :name="record.warehouseName" :names="record.warehouseNames" />
              </template>
              <template v-else-if="column.key === 'createTime'">{{ record.createTime ? String(record.createTime).slice(0, 16) : '' }}</template>
              <template v-else-if="column.key === 'partner'">
                <div class="cell-ellipsis" :title="record.partnerName">{{ record.partnerName }}</div>
                <div class="sub-text">{{ record.partnerCode }}</div>
              </template>
              <template v-else-if="column.key === 'totalQty'">{{ formatQty(record.totalQty) }}</template>
              <template v-else-if="column.key === 'totalAmount'">
                {{ symMoney(record.totalAmount) }}
                <div v-if="Number(record.discountAmount)" class="sub-text">{{ $t('scm.wholeDiscount.value', { amount: symMoney(record.discountAmount) }) }}</div>
                <div v-if="Number(record.freight)" class="sub-text">{{ $t('scm.freight.value', { amount: symMoney(record.freight) }) }}</div>
              </template>
              <template v-else-if="column.key === 'action'">
                <TableActions :actions="[{ type: 'view', onClick: () => openDetail(record) }]" />
              </template>
            </template>
          </a-table>
        </a-tab-pane>
        <a-tab-pane key="draft" :tab="draftTotal === 0 ? $t('scm.trade.tabDrafts') : $t('scm.trade.tabDraftsN', { n: draftTotal ?? '—' })">
          <TradeDraftTable
            ref="draftTable"
            v-model:show-search="showSearch"
            :kind="kind"
            :query="query"
            @edit="(r) => tradeForm.openDraft(r)"
            @refresh="loadDraftTotal"
            @changed="onDraftChanged"
          >
            <template #toolbar>
              <a-button v-perm="`scm:${kind}:add`" type="primary" @click="tradeForm.openCreate()">
                <template #icon><PlusOutlined /></template>{{ $t('scm.trade.addKind', { kind: conf.label }) }}
              </a-button>
            </template>
          </TradeDraftTable>
        </a-tab-pane>
      </a-tabs>
    </a-card>

    <TradeDocForm ref="tradeForm" :kind="kind" :latest-open="latestOpen" @success="onSaved" />
    <TradeDocDetail v-model:open="detailOpen" :kind="kind" :doc-id="detailId" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { PlusOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import WarehouseSelect from '@/components/wms/WarehouseSelect.vue'
import WarehouseNames from '@/components/wms/WarehouseNames.vue'
import PartnerSelect from './PartnerSelect.vue'
import TradeDocDetail from './TradeDocDetail.vue'
import TradeDocForm from './TradeDocForm.vue'
import TradeDraftTable from './TradeDraftTable.vue'
import { pageTrade, pageTradeDraft } from '@/api/scm/trade'
import { useBizRules } from '@/composables/useBizRules'
import { useColumns } from '@/composables/useColumns'
import { useLatest } from '@/composables/useLatest'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import { useTable } from '@/composables/useTable'
import { formatQty, warehouseText } from '@/components/wms/wms'
import { ORDER_KINDS, TRADE_KINDS, formatMoney } from './scm'
import { useI18n } from 'vue-i18n'
import { OrderSource } from '@/constants/enums'
import { symMoney } from '@/utils/number'

/**
 * 采购入库 / 采购退货 / 销售出库 / 销售退货列表页，四个页面共用。
 * 业务参数「进销存单据先存草稿」（scm.tradeDoc.draft）开启或还有草稿时显示「草稿」页签（?tab=draft 直接打开，如首页待办）
 */
const props = defineProps({
  kind: { type: String, required: true }
})

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const conf = TRADE_KINDS[props.kind]
const orderConf = ORDER_KINDS[conf.orderKind]

// 导出（exportValue）：往来单位为「编码 名称」，金额、数量为原始数值，见 useTable
const columns = [
  { title: t('scm.trade.docNo'), key: 'docNo', width: 140 },
  {
    title: t('scm.trade.orderNo'),
    key: 'orderNo',
    width: 140,
    exportValue: (r) => (r.orderSource === OrderSource.DIRECT ? t('scm.trade.direct') : r.orderNo || '')
  },
  { title: orderConf.partnerLabel, key: 'partner', width: 160, exportValue: (r) => [r.partnerCode, r.partnerName].filter(Boolean).join(' ') },
  { title: t('scm.trade.warehouse'), key: 'warehouse', width: 120, exportValue: warehouseText },
  { title: t('scm.trade.bizDate'), dataIndex: 'bizDate', width: 100 },
  { title: t('common.field.quantity'), key: 'totalQty', width: 80, align: 'right' },
  {
    title: t('scm.trade.totalAmount'),
    key: 'totalAmount',
    width: 130,
    align: 'right',
    exportColumns: [
      { title: t('scm.trade.totalAmount'), dataIndex: 'totalAmount' },
      { title: t('scm.wholeDiscount.label'), exportValue: (r) => (Number(r.discountAmount) ? Number(r.discountAmount) : '') },
      { title: t('scm.freight.label'), exportValue: (r) => (Number(r.freight) ? Number(r.freight) : '') }
    ]
  },
  { title: t('scm.trade.wmsDocNo'), dataIndex: 'wmsDocNo', width: 140 },
  { title: t('scm.trade.createBy'), dataIndex: 'createByName', width: 90, ellipsis: true },
  // 创建时间不写宽度：占剩余宽度（显示到分钟），1600 宽时全部列不用横向滚动
  { title: t('common.field.createTime'), key: 'createTime', dataIndex: 'createTime' },
  actionColumn(1, [t('common.action.view')])
]
const { checked, visibleColumns, scrollX } = useColumns(columns, `scm-${props.kind}`)
const showSearch = ref(true)

const emptyQuery = () => ({ docNo: undefined, orderNo: undefined, partnerId: undefined, warehouseId: undefined, range: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable((params) => pageTrade(props.kind, params), query, {
  params: ({ range, ...rest }) => ({ ...rest, beginDate: range?.[0], endDate: range?.[1] }),
  onLoad: loadDraftTotal
})

// ---------------------------------------------------------------- 草稿
const { rules: bizRules } = useBizRules({ 'scm.tradeDoc.draft': false })
const tab = ref(route.query.tab === 'draft' ? 'draft' : 'doc')
const draftTable = ref()
const draftTotal = ref(0)
const showTabs = computed(() => bizRules['scm.tradeDoc.draft'] === true || draftTotal.value !== 0 || tab.value === 'draft')
// 页签表示该类单据的全部草稿，不能因当前筛选没有命中而消失。计数未知时保留入口，两张表刷新都会重试。
const latestDraftTotal = useLatest()
async function loadDraftTotal() {
  const isCurrent = latestDraftTotal.begin()
  if (draftTotal.value !== 0) draftTotal.value = null
  const res = await pageTradeDraft(props.kind, { current: 1, size: 1 }).catch(() => null)
  if (isCurrent()) draftTotal.value = res?.total ?? null
}
const activeSearch = () => (tab.value === 'draft' ? draftTable.value?.search() : search())

function onTab(key) {
  // 切换后按当前查询条件刷新（另一个页签中可能已审核或新增了单据）
  key === 'draft' ? draftTable.value?.load() : load()
}

/** 只刷新当前页签，首次打开草稿时由子表挂载触发。 */
function onSaved({ posted } = {}) {
  if (!posted) tab.value = 'draft'
  onTab(tab.value)
}

function onDraftChanged({ posted }) {
  // 审核期间已切回单据页，补刷刚生成的单据。草稿表已自行刷新。
  if (posted && tab.value === 'doc') load()
}

function resetQuery() {
  Object.assign(query, emptyQuery())
  activeSearch()
}

onMounted(() => {
  if (tab.value === 'doc') load()
  // 从应收应付等页面跳转过来时（?id=单据ID）直接打开单据详情
  const id = Number(route.query.id)
  if (id) {
    openDetail({ id })
    router.replace({ query: {} })
  }
})

const tradeForm = ref()
const latestOpen = useLatest()
const detailOpen = ref(false)
const detailId = ref()
function openDetail(record) {
  latestOpen.cancel()
  detailId.value = record.id
  detailOpen.value = true
}

</script>

<style scoped>
.cell-ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.no-tab-bar :deep(> .ant-tabs-nav) {
  display: none;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
