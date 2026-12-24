<template>
  <span :class="['change', cls]">{{ text }}</span>
</template>

<script setup>
import { computed } from 'vue'
import { growthTag } from '@/components/charts/charts'
import { t } from '@/locales'

/** 环比：增长率（%）；point 时为相差的百分点。没有上期数据时为 - */
const props = defineProps({ value: { type: [Number, String], default: null }, point: { type: Boolean, default: false } })
const n = computed(() => (props.value === null || props.value === undefined ? null : Number(props.value)))
const text = computed(() => {
  if (n.value === null) return '-'
  if (!props.point) return growthTag(n.value).text
  return t('ecomTraffic.points', { n: `${n.value >= 0 ? '↑' : '↓'} ${Math.abs(n.value).toFixed(2)}` })
})
const cls = computed(() => (!n.value ? '' : n.value > 0 ? 'up' : 'down'))
</script>

<style scoped>
.change {
  white-space: nowrap;
  color: var(--app-text-3);
}
.up {
  color: var(--status-success, #389e0d);
}
.down {
  color: var(--status-critical, #cf1322);
}
</style>
