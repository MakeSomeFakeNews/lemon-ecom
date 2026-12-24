<template>
  <view v-if="stores.list.length > 1" class="sf">
    <view class="sf__btn" :class="{ 'sf__btn--active': modelValue }" @click="show = true">
      <l-icon name="store" :size="32" :color="modelValue ? '#1677ff' : '#566173'" />
      <text class="sf__name">{{ label }}</text>
      <l-icon name="chevron-down" :size="26" :color="modelValue ? '#1677ff' : '#8893a5'" />
    </view>
    <l-popup v-model:show="show" :title="t('ecom.store.title')" height="70vh">
      <view v-for="s in options" :key="s.id" class="sf__row" hover-class="sf__row--hover" @click="pick(s.id)">
        <view class="sf__text">
          <view class="sf__title" :class="{ 'sf__title--active': s.id === modelValue }">{{ s.name }}</view>
          <view v-if="s.sub" class="sf__sub">{{ s.sub }}</view>
        </view>
        <l-icon v-if="s.id === modelValue" name="check" :size="40" color="#1677ff" />
      </view>
    </l-popup>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { dictText, useDict } from '@/store/dict'
import { useStores } from '../stores'

/** 店铺筛选：v-model 为店铺 ID，0 表示全部；只有一个店铺时不显示 */
const props = defineProps({ modelValue: { type: Number, default: 0 } })
const emit = defineEmits(['update:modelValue', 'change'])
const { t } = useI18n()
const dict = useDict('ecom_platform')
const stores = useStores()
const show = ref(false)

const options = computed(() => [
  { id: 0, name: t('ecom.store.all'), sub: '' },
  ...stores.list.map((s) => ({ id: s.id, name: s.name, sub: [dictText(dict.ecom_platform, s.platform), s.marketplace].filter(Boolean).join(' · ') }))
])
const label = computed(() => options.value.find((s) => s.id === props.modelValue)?.name || t('ecom.store.all'))

function pick(id) {
  show.value = false
  if (id === props.modelValue) return
  emit('update:modelValue', id)
  emit('change', id)
}
</script>

<style lang="scss">
.sf {
  flex-shrink: 0;
  &__btn {
    display: flex;
    align-items: center;
    height: 76rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-m;
    background: #fff;
    color: $l-text-2;
    &--active {
      color: $l-primary;
      background: $l-primary-soft;
    }
  }
  &__name {
    max-width: 168rpx;
    margin: 0 8rpx;
    font-size: 26rpx;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__row {
    display: flex;
    align-items: center;
    min-height: 100rpx;
    border-bottom: 1rpx solid $l-border;
    &--hover {
      opacity: 0.6;
    }
  }
  &__text {
    flex: 1;
    min-width: 0;
    padding: 16rpx 0;
  }
  &__title {
    font-size: 30rpx;
    color: $l-text;
    &--active {
      font-weight: 600;
      color: $l-primary;
    }
  }
  &__sub {
    margin-top: 2rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
}
</style>
