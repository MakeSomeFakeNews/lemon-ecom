<template>
  <view class="l-thumb" :style="{ width: size + 'rpx', height: size + 'rpx' }">
    <image v-if="url" class="l-thumb__img" :src="url" mode="aspectFill" lazy-load />
    <l-icon v-else name="package" :size="Math.round(size * 0.45)" color="#b6bfcc" :stroke="1.6" />
  </view>
</template>

<script setup>
import { computed } from 'vue'
import { fileUrl } from '@/utils/request'

/** 商品缩略图：src 为后端返回的图片地址，没有图片时显示占位图标 */
const props = defineProps({ src: String, size: { type: Number, default: 96 } })
const url = computed(() => fileUrl(props.src))
</script>

<style lang="scss">
.l-thumb {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: $l-radius-m;
  background: $l-fill;
  &__img {
    width: 100%;
    height: 100%;
  }
}
</style>
