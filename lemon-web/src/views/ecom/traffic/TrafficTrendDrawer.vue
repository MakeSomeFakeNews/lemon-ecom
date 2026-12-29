<template>
  <a-drawer v-model:open="open" :title="`${$t('ecomTraffic.trend')} · ${asin}`" width="min(960px, 100vw)" destroy-on-close>
    <a-range-picker v-model:value="range" value-format="YYYY-MM-DD" :allow-clear="false" :presets="presets" class="range" @change="load" />
    <a-spin :spinning="loading">
      <TrafficCharts v-if="data" :days="data.days" />
      <div v-if="data?.missingRates.length" class="warn">{{ $t('ecomTraffic.missingRates', { list: data.missingRates.join(', ') }) }}</div>
    </a-spin>
  </a-drawer>
</template>

<script setup>
import { ref } from 'vue'
import { trafficOverview } from '@/api/ecom/traffic'
import { rangeParams } from '../product-analysis/analytics'
import TrafficCharts from './TrafficCharts.vue'
import { trafficPresets } from './traffic'
import { useLatest } from '@/composables/useLatest'

/** 单个 ASIN 的每日趋势：ref 调用 open(row, range) */
const presets = trafficPresets()
const open = ref(false)
const loading = ref(false)
const storeId = ref()
const asin = ref('')
const range = ref([])
const data = ref(null)

const latestLoad = useLatest()
async function load() {
  const isCurrent = latestLoad.begin()
  loading.value = true
  try {
    const res = await trafficOverview({ storeId: storeId.value, asin: asin.value, ...rangeParams(range.value) })
    if (!isCurrent()) return
    data.value = res
  } finally {
    if (isCurrent()) loading.value = false
  }
}

function show(row, initial) {
  storeId.value = row.storeId
  asin.value = row.asin
  range.value = [...initial]
  data.value = null
  open.value = true
  load()
}

defineExpose({ open: show })
</script>

<style scoped>
.range {
  margin-bottom: 12px;
}
.warn {
  color: var(--status-warning, #d48806);
}
</style>
