<template>
  <l-popup :show="show" :title="title" @update:show="emit('update:show', $event)">
    <view class="ds__content">{{ content }}</view>
    <l-field :label="label" required>
      <picker mode="date" :value="date" :start="start" :end="end" @change="date = $event.detail.value">
        <view class="ds__picker">
          <text>{{ date }}</text>
          <l-icon name="calendar" :size="36" color="#8893a5" />
        </view>
      </picker>
    </l-field>
    <template #footer>
      <view class="ds__btn ds__btn--default" @click="emit('update:show', false)">{{ t('common.cancel') }}</view>
      <view class="ds__btn" @click="emit('confirm', date)">{{ confirmText }}</view>
    </template>
  </l-popup>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useI18n } from '@/locales'
import { today } from '@/utils/format'

/** 选择业务日期后确认（签收货件、退货入库）：content 说明操作的后果，min 为可选的最早日期，最晚为今天 */
const props = defineProps({ show: Boolean, title: String, content: String, label: String, confirmText: String, min: String })
const emit = defineEmits(['update:show', 'confirm'])
const { t } = useI18n()
const date = ref(today())
const start = ref('')
const end = ref(today())

watch(
  () => props.show,
  (v) => {
    if (!v) return
    date.value = end.value = today()
    // 最早日期晚于今天（如计划发运日期填在以后）时不限制，由后端校验
    start.value = props.min && props.min <= end.value ? props.min : ''
  }
)
</script>

<style lang="scss">
.ds {
  &__content {
    margin-bottom: 12rpx;
    padding: 20rpx 24rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    line-height: 1.6;
    color: $l-text-2;
    background: $l-warning-soft;
  }
  &__picker {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 88rpx;
  }
  &__btn {
    flex: 1;
    height: 88rpx;
    border-radius: $l-radius-m;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 88rpx;
    text-align: center;
    color: #fff;
    background: $l-primary;
    &:active {
      opacity: 0.85;
    }
    &--default {
      color: $l-text;
      background: $l-fill;
    }
  }
}
</style>
