<template>
  <view class="sl">
    <view class="sl__tip"><l-icon name="scan-barcode" :size="28" color="#8893a5" /><text class="sl__text">{{ serials.length ? t('trade.form.serialN', { n: serials.length }) : t('trade.form.serialTip') }}</text></view>
    <view v-if="serials.length" class="sl__items">
      <view v-for="s in serials" :key="s" class="sl__item" @click.stop="emit('remove', s)">
        <text class="sl__no">{{ s }}</text>
        <l-icon name="x" :size="26" color="#8893a5" />
      </view>
    </view>
  </view>
</template>

<script setup>
import { useI18n } from '@/locales'

/** 序列号物料已扫描的序列号，点击移除 */
defineProps({ serials: { type: Array, default: () => [] } })
const emit = defineEmits(['remove'])
const { t } = useI18n()
</script>

<style lang="scss">
.sl {
  margin-top: 12rpx;
  &__tip {
    display: flex;
    align-items: flex-start;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-2;
  }
  &__text {
    flex: 1;
    min-width: 0;
    margin-left: 8rpx;
  }
  &__items {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx;
    margin-top: 12rpx;
  }
  &__item {
    display: flex;
    align-items: center;
    gap: 8rpx;
    max-width: 100%;
    min-height: 56rpx;
    padding: 0 16rpx;
    box-sizing: border-box;
    border-radius: $l-radius-s;
    font-size: 24rpx;
    background: $l-fill;
  }
  &__no {
    min-width: 0;
    word-break: break-all;
  }
}
</style>
