<template>
  <div class="traffic-page">
    <a-card :bordered="false" class="page-card">
      <div class="filters">
        <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.AMAZON" :placeholder="$t('ecomFba.common.allStores')" class="filter" @update:value="reload" />
        <a-range-picker v-model:value="range" value-format="YYYY-MM-DD" :allow-clear="false" :presets="presets" @change="reload" />
        <a-input v-model:value="query.keyword" allow-clear :placeholder="$t('ecomTraffic.keywordPh')" class="filter" @press-enter="reload" />
        <a-button type="primary" :loading="loadingOverview" @click="reload">
          <template #icon><SearchOutlined /></template>{{ $t('common.action.query') }}
        </a-button>
        <a-button v-perm="'ecom:traffic:sync'" @click="syncRef.open(query.storeId)">
          <template #icon><CloudSyncOutlined /></template>{{ $t('ecomTraffic.sync') }}
        </a-button>
      </div>
      <a-tooltip :title="$t('ecomTraffic.tip')" placement="bottomLeft">
        <div class="sub-text tip"><InfoCircleOutlined /> {{ $t('ecomTraffic.tip') }}</div>
      </a-tooltip>
    </a-card>

    <a-card v-if="overview" :bordered="false" class="page-card">
      <div class="kpis">
        <div v-for="k in kpis" :key="k.key" class="kpi">
          <div class="sub-text">{{ k.label }}</div>
          <div class="kpi-value">{{ k.value }}</div>
          <div class="sub-text">
            <template v-if="k.change !== undefined">{{ $t('ecomTraffic.mom') }} <ChangeText :value="k.change" :point="k.point" /></template>
            <template v-else>{{ k.note }}</template>
          </div>
        </div>
      </div>
      <div class="sub-text notes">
        <span>{{ $t('ecomTraffic.compareRange', { range: `${overview.prevBegin} ~ ${overview.prevEnd}` }) }}</span>
        <span v-if="overview.missingDays" class="warn">{{ $t('ecomTraffic.missingDays', { n: overview.missingDays }) }}</span>
        <span v-if="overview.missingRates.length" class="warn">{{ $t('ecomTraffic.missingRates', { list: overview.missingRates.join(', ') }) }}</span>
      </div>
      <TrafficCharts :days="overview.days" />
    </a-card>

    <a-card :bordered="false" class="page-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" :columns="columns" @refresh="reload">
        <a-select v-model:value="query.sort" :options="sortOptions" class="sort" @change="search" />
      </TableToolbar>
      <a-table
        :row-key="(r) => `${r.storeId}-${r.asin}`"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: scrollX }"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'asin'">
            <a @click="trendRef.open(record, range)">{{ record.asin }}</a>
            <div class="sub-text ellipsis" :title="record.title">{{ record.title }}</div>
          </template>
          <template v-else-if="column.key === 'sellerSku'">
            {{ record.sellerSku }}<span v-if="record.skuCount > 1" class="sub-text"> {{ $t('ecomTraffic.skuCount', { n: record.skuCount }) }}</span>
          </template>
          <template v-else-if="column.kind">
            <div>{{ format(record[column.key], column.kind) }}</div>
            <ChangeText v-if="column.change" :value="record.change?.[column.key]" :point="column.kind === 'percent'" class="small" />
          </template>
        </template>
      </a-table>
    </a-card>

    <TrafficTrendDrawer ref="trendRef" />
    <TrafficSyncModal ref="syncRef" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { CloudSyncOutlined, InfoCircleOutlined, SearchOutlined } from '@ant-design/icons-vue'
import TableToolbar from '@/components/TableToolbar.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { percent } from '@/components/charts/charts'
import { pageTraffic, trafficOverview } from '@/api/ecom/traffic'
import { useColumns } from '@/composables/useColumns'
import { useTable } from '@/composables/useTable'
import { money, num, qty, symMoney } from '@/utils/number'
import { EcomPlatform, TrafficSort } from '@/constants/enums'
import { t } from '@/locales'
import { rangeParams } from '../product-analysis/analytics'
import ChangeText from './ChangeText.vue'
import TrafficCharts from './TrafficCharts.vue'
import TrafficSyncModal from './TrafficSyncModal.vue'
import TrafficTrendDrawer from './TrafficTrendDrawer.vue'
import { recentDays, trafficPresets } from './traffic'

/**
 * 流量转化：店铺 / ASIN 的访客数、浏览量、购买按钮赢得率、订购件数、转化率，环比，
 * 结合广告点击、广告订单估算自然流量与自然订单占比（口径见 docs/development.md「流量转化」）
 */
const presets = trafficPresets()
const range = ref(recentDays(30))
const query = reactive({ storeId: undefined, keyword: '', sort: TrafficSort.SESSIONS })
const params = (q) => ({ storeId: q.storeId, keyword: q.keyword?.trim() || undefined, ...rangeParams(range.value) })
const sortOptions = Object.values(TrafficSort).map((v) => ({ value: v, label: t(`ecomTraffic.sort.${v}`) }))

const format = (v, kind) => (v === null || v === undefined ? '-' : { int: num, qty, money, percent: (n) => percent(n, 2) }[kind](v))
const m = (key, kind, extra = {}) => ({ title: t(`ecomTraffic.${key}`), key, dataIndex: key, kind, width: 110, align: 'right', ...extra })
const columns = [
  { title: t('ecomFba.common.store'), key: 'storeName', dataIndex: 'storeName', width: 140, ellipsis: true, fixed: 'left' },
  { title: 'ASIN', key: 'asin', dataIndex: 'asin', width: 210, fixed: 'left', exportColumns: [{ title: 'ASIN', dataIndex: 'asin' }, { title: t('ecomAnalytics.common.title'), dataIndex: 'title' }] },
  { title: t('ecomTraffic.parentAsin'), key: 'parentAsin', dataIndex: 'parentAsin', width: 130 },
  { title: t('ecomFba.common.sku'), key: 'sellerSku', dataIndex: 'sellerSku', width: 170 },
  m('sessions', 'int', { change: true }),
  m('pageViews', 'int', { change: true }),
  m('buyBoxPercent', 'percent', { change: true, width: 130 }),
  m('units', 'int', { change: true }),
  m('sales', 'money', { change: true, width: 120 }),
  { title: t('ecomFba.common.currency'), key: 'currency', dataIndex: 'currency', width: 70 },
  m('conversion', 'percent', { change: true }),
  m('adClicks', 'int'),
  m('naturalSessionPercent', 'percent', { change: true, width: 130 }),
  m('adOrders', 'int'),
  m('naturalOrderPercent', 'percent', { width: 120 }),
  m('systemUnits', 'qty', { width: 120 })
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-traffic')
const { list, loading, size, pagination, search, onTableChange, exportAll } = useTable(pageTraffic, query, {
  params: (q) => ({ ...params(q), sort: q.sort })
})

const overview = ref(null)
const loadingOverview = ref(false)
let seq = 0
async function loadOverview() {
  const current = ++seq
  loadingOverview.value = true
  try {
    const res = await trafficOverview(params(query))
    if (current === seq) overview.value = res
  } finally {
    if (current === seq) loadingOverview.value = false
  }
}

function reload() {
  loadOverview()
  search()
}
onMounted(reload)

const kpis = computed(() => {
  const { total, change } = overview.value
  const kpi = (key, kind) => ({
    key,
    label: t(`ecomTraffic.${key}`),
    value: kind === 'base' ? symMoney(total[key]) : format(total[key], kind),
    change: change[key],
    point: kind === 'percent'
  })
  return [
    kpi('sessions', 'int'),
    kpi('pageViews', 'int'),
    kpi('units', 'int'),
    kpi('sales', 'base'),
    kpi('conversion', 'percent'),
    kpi('buyBoxPercent', 'percent'),
    kpi('naturalSessionPercent', 'percent'),
    {
      key: 'system',
      label: t('ecomTraffic.systemUnits'),
      value: qty(total.systemUnits),
      note: t('ecomTraffic.systemOrders', { n: num(total.systemOrders) })
    }
  ]
})

const trendRef = ref()
const syncRef = ref()
</script>

<style scoped>
.traffic-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.traffic-page > .page-card + .page-card {
  margin-top: 0;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
}
.filter {
  width: 220px;
}
.sort {
  width: 180px;
}
.tip {
  margin-top: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: help;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.small {
  font-size: 12px;
}
.ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.kpis {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 12px;
}
.kpi {
  padding: 10px 16px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
}
.kpi-value {
  margin: 2px 0;
  font-size: 20px;
  font-weight: 600;
}
.notes {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  margin: 8px 0 12px;
}
.warn {
  color: var(--status-warning, #d48806);
}
</style>
