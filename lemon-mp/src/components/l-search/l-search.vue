<template>
  <view class="l-searchbar">
    <view class="l-searchbar__box">
      <l-icon name="search" :size="34" color="#8893a5" />
      <input
        class="l-searchbar__input"
        :value="modelValue"
        :placeholder="placeholder || t('common.search')"
        placeholder-style="color:#b6bfcc"
        :focus="focus"
        confirm-type="search"
        @input="emit('update:modelValue', $event.detail.value)"
        @confirm="emit('search')"
      />
      <view v-if="modelValue" class="l-searchbar__icon" @click="clear"><l-icon name="circle-x" :size="34" color="#b6bfcc" /></view>
      <view v-if="scan" class="l-searchbar__icon l-searchbar__icon--scan" @click="camera"><l-icon name="scan-line" :size="38" color="#1677ff" /></view>
    </view>
    <slot />
  </view>
</template>

<script setup>
import { useI18n } from '@/locales'
import { scanCode } from '@/composables/useAction'

/** 搜索框：v-model 为关键字，回车 / 清空时触发 search；scan 显示扫码按钮，扫到的内容写入关键字并触发 search。右侧附加按钮放默认插槽 */
defineProps({ modelValue: String, placeholder: String, scan: Boolean, focus: Boolean })
const emit = defineEmits(['update:modelValue', 'search'])
const { t } = useI18n()

function clear() {
  emit('update:modelValue', '')
  emit('search')
}
async function camera() {
  const code = await scanCode()
  if (!code) return
  emit('update:modelValue', code)
  emit('search')
}
</script>

<style lang="scss">
.l-searchbar {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 20rpx 24rpx 0;
  &__box {
    flex: 1;
    min-width: 0;
    display: flex;
    align-items: center;
    height: 76rpx;
    padding: 0 24rpx;
    background: #fff;
    border-radius: $l-radius-m;
  }
  &__input {
    flex: 1;
    min-width: 0;
    height: 76rpx;
    margin-left: 16rpx;
    font-size: 28rpx;
    color: $l-text;
  }
  &__icon {
    padding: 16rpx 0 16rpx 16rpx;
    &--scan {
      margin-left: 16rpx;
      border-left: 1rpx solid $l-line;
      padding: 4rpx 0 4rpx 20rpx;
    }
  }
}
</style>
