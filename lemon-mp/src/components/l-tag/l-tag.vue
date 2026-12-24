<template>
  <text class="l-tag" :class="'l-tag--' + tone">{{ text }}</text>
</template>

<script setup>
import { computed } from 'vue'

/** 状态标签。color 可用 Web 端字典的 tagColor（green / red / blue / orange / gold / cyan / purple…）或 success / danger / warning / primary */
const props = defineProps({ text: [String, Number], color: String })

const TONES = {
  green: 'success',
  success: 'success',
  cyan: 'success',
  red: 'danger',
  error: 'danger',
  danger: 'danger',
  volcano: 'danger',
  orange: 'warning',
  gold: 'warning',
  warning: 'warning',
  blue: 'primary',
  geekblue: 'primary',
  processing: 'primary',
  primary: 'primary',
  purple: 'purple'
}
const tone = computed(() => TONES[props.color] || 'default')
</script>

<style lang="scss">
.l-tag {
  display: inline-block;
  flex-shrink: 0;
  padding: 0 14rpx;
  border-radius: $l-radius-s;
  font-size: 22rpx;
  font-weight: 500;
  line-height: 38rpx;
  white-space: nowrap;
  color: $l-text-2;
  background: $l-fill;
  &--success {
    color: #0b7d4f;
    background: $l-success-soft;
  }
  &--danger {
    color: #c62f34;
    background: $l-danger-soft;
  }
  &--warning {
    color: #b56200;
    background: $l-warning-soft;
  }
  &--primary {
    color: #0b5cd6;
    background: $l-primary-soft;
  }
  &--purple {
    color: #5a42bd;
    background: $l-purple-soft;
  }
}
</style>
