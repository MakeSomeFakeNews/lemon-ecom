<template>
  <view>
    <view class="l-nav" :class="{ 'l-nav--solid': solid }" :style="{ paddingTop: bar.top + 'px' }">
      <view class="l-nav__inner" :style="{ height: bar.height + 'px', paddingRight: bar.right + 'px' }"><slot /></view>
    </view>
    <view v-if="placeholder" :style="{ height: bar.top + bar.height + 'px' }" />
  </view>
</template>

<script setup>
import { navBar } from '@/utils/nav'

/** 自定义导航栏（页面 navigationStyle: custom）：避开状态栏和微信右上角的胶囊按钮；solid 为滚动后的底色 */
defineProps({ solid: Boolean, placeholder: { type: Boolean, default: true } })
const bar = navBar()
</script>

<style lang="scss">
.l-nav {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  z-index: 20;
  color: #fff;
  &--solid {
    background: $l-brand-from;
  }
  &__inner {
    display: flex;
    align-items: center;
    padding-left: 32rpx;
    font-size: 32rpx;
    font-weight: 600;
  }
}
</style>
