<template>
  <view class="l-bars">
    <view class="l-bars__plot" :style="{ height: height + 'rpx' }">
      <view v-for="(d, i) in data" :key="i" class="l-bars__col" @click="active = active === i ? -1 : i">
        <view v-if="d.compare !== undefined" class="l-bars__bar l-bars__bar--compare" :style="{ height: percent(d.compare) }" />
        <view class="l-bars__bar" :class="{ 'l-bars__bar--dim': active >= 0 && active !== i }" :style="{ height: percent(d.value) }" />
      </view>
    </view>
    <view class="l-bars__axis" :class="{ 'l-bars__axis--each': data.length <= EACH_MAX }">
      <text v-for="(d, i) in ticks" :key="i">{{ d.label }}</text>
    </view>
    <view class="l-bars__tip">
      <template v-if="active >= 0 && data[active]">{{ data[active].tip || `${data[active].label}　${data[active].value}` }}</template>
      <template v-else>{{ hint }}</template>
    </view>
  </view>
</template>

<script setup>
import { computed, ref, watch } from 'vue'

/** 柱状图：data [{ label, value, compare?, tip? }]，compare 为浅色的对比值，点击柱子在下方显示 tip；hint 为没有选中时的说明 */
const props = defineProps({ data: { type: Array, default: () => [] }, height: { type: Number, default: 200 }, hint: String })
const active = ref(-1)
watch(
  () => props.data,
  () => (active.value = -1)
)
const max = computed(() => Math.max(1, ...props.data.map((d) => Math.max(Number(d.value) || 0, Number(d.compare) || 0))))
const percent = (v) => (Number(v) > 0 ? Math.max(2, (Number(v) / max.value) * 100) : 0) + '%'
/** 柱子不多时每根下面都标，多时只标 5 个刻度 */
const EACH_MAX = 8
const ticks = computed(() => {
  const n = props.data.length
  if (n <= EACH_MAX) return props.data
  return [0, 1, 2, 3, 4].map((i) => props.data[Math.round((i * (n - 1)) / 4)])
})
</script>

<style lang="scss">
.l-bars {
  &__plot {
    display: flex;
    align-items: flex-end;
    border-bottom: 1rpx solid $l-line;
  }
  &__col {
    flex: 1;
    display: flex;
    align-items: flex-end;
    justify-content: center;
    gap: 2rpx;
    height: 100%;
    padding: 0 2rpx;
  }
  &__bar {
    flex: 1;
    max-width: 24rpx;
    border-radius: 6rpx 6rpx 0 0;
    background: $l-primary;
    &--compare {
      background: #cfdcf0;
    }
    &--dim {
      opacity: 0.35;
    }
  }
  &__axis {
    display: flex;
    justify-content: space-between;
    padding-top: 10rpx;
    font-size: 20rpx;
    color: $l-text-3;
    &--each text {
      flex: 1;
      text-align: center;
    }
  }
  &__tip {
    min-height: 34rpx;
    margin-top: 12rpx;
    font-size: 24rpx;
    color: $l-text-2;
  }
}
</style>
