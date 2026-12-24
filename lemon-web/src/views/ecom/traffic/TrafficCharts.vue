<template>
  <div>
    <a-radio-group v-model:value="measure" button-style="solid" size="small">
      <a-radio-button v-for="m in MEASURES" :key="m" :value="m">{{ $t(`ecomTraffic.measure.${m}`) }}</a-radio-button>
    </a-radio-group>
    <EChart :option="amountOption" height="240px" />
    <div class="sub-text">{{ $t('ecomTraffic.rates') }}</div>
    <EChart :option="rateOption" height="200px" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import EChart from '@/components/charts/EChart.vue'
import { nz } from '@/utils/number'
import { t } from '@/locales'

/** 每日趋势：上图为访客（自然 + 广告点击）/ 浏览量 / 件数 / 销售额 / 转化率，下图为赢得率与自然占比；没有流量数据的日期留空 */
const props = defineProps({ days: { type: Array, default: () => [] } })
const MEASURES = ['sessions', 'pageViews', 'units', 'sales', 'conversion']
const measure = ref('sessions')

const base = () => ({
  tooltip: { trigger: 'axis' },
  legend: { top: 0 },
  grid: { left: 16, right: 16, top: 36, bottom: 8, containLabel: true },
  xAxis: { type: 'category', data: props.days.map((d) => d.date.slice(5)) }
})
const values = (get) => props.days.map((d) => (d.hasData ? get(d) : null))
const bar = (name, get, extra = {}) => ({ name, type: 'bar', barMaxWidth: 20, data: values(get), ...extra })
const line = (key) => ({
  name: t(`ecomTraffic.${key}`),
  type: 'line',
  symbolSize: 5,
  connectNulls: false,
  data: values((d) => (d[key] == null ? null : Number(d[key])))
})

const amountOption = computed(() => ({
  ...base(),
  yAxis: measure.value === 'conversion' ? { type: 'value', axisLabel: { formatter: '{value}%' } } : { type: 'value' },
  series:
    measure.value === 'sessions'
      ? [
          bar(t('ecomTraffic.naturalSessions'), (d) => d.naturalSessions, { stack: 's' }),
          bar(t('ecomTraffic.adSessions'), (d) => d.sessions - d.naturalSessions, { stack: 's' })
        ]
      : measure.value === 'conversion' ? [line('conversion')] : [bar(t(`ecomTraffic.measure.${measure.value}`), (d) => nz(d[measure.value]))]
}))

const rateOption = computed(() => ({
  ...base(),
  yAxis: { type: 'value', axisLabel: { formatter: '{value}%' } },
  series: ['buyBoxPercent', 'naturalSessionPercent', 'naturalOrderPercent'].map(line)
}))
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
