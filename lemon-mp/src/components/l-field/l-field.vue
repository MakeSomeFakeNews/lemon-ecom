<template>
  <view class="l-field">
    <view class="l-field__label">
      <text v-if="required" class="l-field__required">*</text>
      <text>{{ label }}</text>
    </view>
    <view class="l-field__control"><slot /></view>
  </view>
</template>

<script setup>
/** 表单项：标签 + 控件（input / picker / textarea 放在默认插槽中，控件加 class="l-input"） */
defineProps({ label: String, required: Boolean })
</script>

<style lang="scss">
.l-field {
  padding: 16rpx 0;
  &__label {
    margin-bottom: 12rpx;
    font-size: 26rpx;
    font-weight: 500;
    color: $l-text-2;
  }
  &__required {
    margin-right: 4rpx;
    color: $l-danger;
  }
  &__control {
    padding: 0 24rpx;
    font-size: 28rpx;
    color: $l-text;
    background: $l-fill;
    border-radius: $l-radius-m;
  }
}
</style>
