<template>
  <view class="l-scan-input">
    <l-icon name="scan-barcode" :size="40" color="#8893a5" />
    <input
      v-model="text"
      class="l-scan-input__input"
      :placeholder="placeholder || t('common.scanPlaceholder')"
      placeholder-style="color:#b6bfcc"
      :focus="focus"
      confirm-type="search"
      confirm-hold
      @confirm="submit"
    />
    <view class="l-scan-input__btn" @click="camera">
      <l-icon name="scan-line" :size="36" color="#ffffff" />
      <text class="l-scan-input__text">{{ t('common.scan') }}</text>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from '@/locales'
import { scanCode } from '@/composables/useAction'

/**
 * 扫码输入：点「扫码」调用摄像头；PDA 扫码枪按键盘输入加回车（confirm）。扫描结果通过 scan 事件返回，输入框随即清空并保持焦点（confirm-hold），可以连续扫描
 */
defineProps({ placeholder: String, focus: Boolean })
const emit = defineEmits(['scan'])
const { t } = useI18n()
const text = ref('')

function submit() {
  const code = text.value.trim()
  text.value = ''
  if (code) emit('scan', code)
}

async function camera() {
  const code = await scanCode()
  if (code) emit('scan', code)
}
</script>

<style lang="scss">
.l-scan-input {
  display: flex;
  align-items: center;
  margin: 20rpx 24rpx;
  padding: 10rpx 10rpx 10rpx 24rpx;
  background: #fff;
  border-radius: $l-radius;
  box-shadow: $l-shadow;
  &__input {
    flex: 1;
    min-width: 0;
    height: 80rpx;
    margin: 0 16rpx;
    font-size: 28rpx;
  }
  &__btn {
    display: flex;
    align-items: center;
    height: 80rpx;
    padding: 0 28rpx;
    color: #fff;
    background: $l-primary;
    border-radius: $l-radius-m;
    &:active {
      opacity: 0.85;
    }
  }
  &__text {
    margin-left: 10rpx;
    font-size: 28rpx;
    font-weight: 600;
  }
}
</style>
