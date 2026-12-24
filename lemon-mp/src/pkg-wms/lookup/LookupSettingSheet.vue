<template>
  <l-popup v-model:show="visible" :title="t('lookup.setting.title')">
    <view class="ls-tip">{{ t('lookup.setting.tip') }}</view>
    <view v-for="g in groups" :key="g.key">
      <view class="ls-group">{{ g.title }}</view>
      <view class="ls-options">
        <view
          v-for="o in g.options"
          :key="o.type"
          class="ls-option"
          :class="{ 'ls-option--disabled': !o.allowed, 'ls-option--active': o.type === current }"
          @click="choose(o)"
        >
          <text class="ls-option__label">{{ o.label }}</text>
          <text v-if="!o.allowed" class="ls-option__flag">{{ t('lookup.setting.noPermission') }}</text>
          <l-icon v-else-if="o.type === current" name="check" :size="32" color="#1677ff" />
        </view>
      </view>
    </view>
  </l-popup>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { QuickPrice } from '@web/constants/enums'
import { saveLookupSetting } from '@/api/lookup'

/**
 * 「查询价格」设置：按进货类 / 成本 / 销售类分组列出后端返回的可选价格（停用的价格列不列出），没有权限的置灰不可选；
 * 选择后保存到个人设置 quickLookup（与 Web 端共用），emit change(type)。用法：ref.open(options, current)
 */
const emit = defineEmits(['change'])
const { t } = useI18n()
const visible = ref(false)
const options = ref([])
const current = ref(null)

const GROUPS = [
  { key: 'SALES', title: 'lookup.setting.sales' },
  { key: 'PURCHASE', title: 'lookup.setting.purchase' },
  { key: 'COST', title: 'lookup.setting.cost' },
  { key: null, title: 'lookup.setting.none' }
]
const groups = computed(() =>
  GROUPS.map((g) => ({ key: g.key || 'none', title: t(g.title), options: options.value.filter((o) => (o.side || null) === g.key) })).filter(
    (g) => g.options.length
  )
)

async function choose(o) {
  if (!o.allowed) return
  if (o.type === current.value) {
    visible.value = false
    return
  }
  try {
    await saveLookupSetting({ price: o.type })
  } catch {
    // 错误已提示
    return
  }
  current.value = o.type
  uni.showToast({ title: t('lookup.setting.saved'), icon: 'none' })
  visible.value = false
  emit('change', o.type)
}

defineExpose({
  open(list, value) {
    options.value = list || []
    current.value = value || QuickPrice.LAST_SALES
    visible.value = true
  }
})
</script>

<style lang="scss">
.ls-tip {
  font-size: 26rpx;
  line-height: 1.5;
  color: $l-text-3;
}
.ls-group {
  padding: 28rpx 0 16rpx;
  font-size: 26rpx;
  font-weight: 600;
  color: $l-text-2;
}
.ls-options {
  display: flex;
  flex-wrap: wrap;
  gap: 16rpx;
}
.ls-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8rpx;
  width: calc((100% - 16rpx) / 2);
  min-height: 88rpx;
  padding: 12rpx 24rpx;
  box-sizing: border-box;
  border-radius: $l-radius-m;
  background: $l-fill;
  &__label {
    flex: 1;
    min-width: 0;
    font-size: 28rpx;
    line-height: 1.3;
    color: $l-text;
  }
  &__flag {
    flex-shrink: 0;
    font-size: 22rpx;
    color: $l-text-3;
  }
  &--active {
    background: $l-primary-soft;
  }
  &--active &__label {
    font-weight: 600;
    color: #0b5cd6;
  }
  &--disabled &__label {
    color: $l-text-4;
  }
}
</style>
