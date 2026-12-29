<template>
  <view class="l-empty">
    <view class="l-empty__icon"><l-icon :name="icon" :size="72" color="#9fb2cf" :stroke="1.5" /></view>
    <text class="l-empty__text">{{ failed ? t('common.loadFailed') : text || t('common.empty') }}</text>
    <view v-if="$slots.default" class="l-empty__action"><slot /></view>
  </view>
</template>

<script setup>
import { useI18n } from '@/locales'

/** 空状态：说明现在为什么是空的、可以做什么；操作按钮放在默认插槽。failed：没有读取到数据（usePaged 的 failed） */
defineProps({ text: String, failed: Boolean, icon: { type: String, default: 'inbox' } })
const { t } = useI18n()
</script>

<style lang="scss">
.l-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 120rpx 48rpx;
  &__icon {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 144rpx;
    height: 144rpx;
    margin-bottom: 24rpx;
    border-radius: 50%;
    background: #e9eef7;
  }
  &__text {
    font-size: 26rpx;
    line-height: 1.6;
    text-align: center;
    color: $l-text-3;
  }
  &__action {
    margin-top: 32rpx;
  }
}
</style>
