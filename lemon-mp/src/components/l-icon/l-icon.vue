<template>
  <image class="l-icon" :src="src" :style="{ width: size + 'rpx', height: size + 'rpx' }" />
</template>

<script setup>
import { computed } from 'vue'
import { ICONS } from './icons'

/** 线条图标：name 见 icons.js，size 单位 rpx，color 为十六进制颜色 */
const props = defineProps({ name: String, size: { type: Number, default: 40 }, color: { type: String, default: '#566173' }, stroke: { type: Number, default: 2 } })

const src = computed(() => {
  const body = ICONS[props.name] || ''
  const svg = `<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='${props.color}' stroke-width='${props.stroke}' stroke-linecap='round' stroke-linejoin='round'>${body}</svg>`
  return 'data:image/svg+xml,' + encodeURIComponent(svg)
})
</script>

<style lang="scss">
.l-icon {
  display: block;
  flex-shrink: 0;
}
</style>
