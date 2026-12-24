<template>
  <view>
    <view class="l-sticky">
      <l-search v-model="keyword" :placeholder="t('approval.start.searchPh')" />
      <l-chips v-if="categories.length > 2 && !keyword.trim()" v-model="category" :options="categories" />
    </view>
    <l-skeleton v-if="!loaded" />
    <view v-for="g in groups" :key="g.value" class="st__group">
      <view class="st__group-title">{{ g.label }}</view>
      <view class="st__panel">
        <view v-for="m in g.items" :key="m.modelKey" class="st__item" hover-class="st__item--hover" @click="open(m)">
          <view class="st__icon" :style="{ background: m.bg }"><l-icon :name="m.iconName" :size="42" :color="m.color" /></view>
          <view class="st__text">
            <view class="st__name">{{ m.name }}</view>
            <view class="st__remark">{{ m.remark || t('approval.start.clickToStart') }}</view>
          </view>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </view>
    </view>
    <l-empty v-if="loaded && !groups.length" :icon="keyword.trim() ? 'search' : 'inbox'" :text="keyword.trim() ? t('approval.start.noMatch') : t('approval.start.empty')" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { listStartModels } from '@/api/workflow'
import { useTitle } from '@/composables/useTitle'
import { useDict } from '@/store/dict'
import { ensureLogin } from '@/utils/session'

/** 可发起的流程：按分类分组，可搜索、按分类筛选 */
const { t } = useI18n()
useTitle('approval.start.title')
const dict = useDict('wf_category')
const models = ref([])
const keyword = ref('')
const loaded = ref(false)
const ALL = ''
const OTHER = '__other'
const category = ref(ALL)

/** 流程模型在电脑端选择的图标（ant-design-icons）→ 小程序图标，没有对应的按分类显示 */
const ICONS = {
  CarOutlined: 'map-pin',
  SafetyCertificateOutlined: 'shield',
  ShoppingOutlined: 'shopping-bag',
  ShoppingCartOutlined: 'shopping-bag',
  FileTextOutlined: 'file-text',
  CalendarOutlined: 'calendar',
  ClockCircleOutlined: 'clock',
  ShopOutlined: 'store',
  TeamOutlined: 'users',
  UserOutlined: 'user',
  DollarOutlined: 'hand-coins',
  PayCircleOutlined: 'hand-coins',
  WalletOutlined: 'wallet',
  AccountBookOutlined: 'receipt-text',
  InboxOutlined: 'package',
  TagOutlined: 'tag',
  PrinterOutlined: 'printer',
  NotificationOutlined: 'megaphone'
}
/** 分类的默认图标与颜色（分类为系统字典 wf_category） */
const CATEGORIES = {
  PURCHASE: { icon: 'package', color: '#1677ff', bg: '#e8f1ff' },
  SALES: { icon: 'receipt-text', color: '#12a86b', bg: '#e6f7f0' },
  INVENTORY: { icon: 'boxes', color: '#0c9aa8', bg: '#e2f6f7' },
  FINANCE: { icon: 'wallet', color: '#f08c00', bg: '#fff4e0' },
  ADMIN: { icon: 'building-2', color: '#6e56cf', bg: '#f1eefd' },
  ECOM: { icon: 'store', color: '#1677ff', bg: '#e8f1ff' }
}
const DEFAULT_STYLE = { icon: 'clipboard-list', color: '#1677ff', bg: '#e8f1ff' }

function decorate(m) {
  const style = CATEGORIES[m.category] || DEFAULT_STYLE
  return { ...m, iconName: ICONS[m.icon] || style.icon, color: style.color, bg: style.bg }
}

/** 按分类分组，分类顺序与字典一致，未分类的放最后（与 Web 端一致） */
function groupBy(list) {
  const result = dict.wf_category.map((d) => ({ value: d.value, label: d.label, items: [] }))
  const other = { value: OTHER, label: t('approval.start.other'), items: [] }
  list.forEach((m) => (result.find((g) => g.value === m.category) || other).items.push(m))
  return [...result, other].filter((g) => g.items.length)
}

const all = computed(() => groupBy(models.value.map(decorate)))
const categories = computed(() => [{ label: t('common.all'), value: ALL }, ...all.value.map((g) => ({ label: g.label, value: g.value, count: g.items.length }))])

/** 搜索时不限分类，避免选了分类后搜不到 */
const groups = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (kw) return groupBy(models.value.filter((m) => (m.name || '').toLowerCase().includes(kw)).map(decorate))
  return category.value === ALL ? all.value : all.value.filter((g) => g.value === category.value)
})

async function load() {
  try {
    models.value = (await listStartModels()) || []
    if (!all.value.some((g) => g.value === category.value)) category.value = ALL
  } catch {
    // 错误已提示
  } finally {
    loaded.value = true
    uni.stopPullDownRefresh()
  }
}

onLoad(async () => {
  if (await ensureLogin()) load()
})
onPullDownRefresh(load)

function open(m) {
  uni.navigateTo({ url: `/pkg-approval/start/form?key=${encodeURIComponent(m.modelKey)}` })
}
</script>

<style lang="scss">
.st {
  &__group {
    margin: 28rpx 24rpx 0;
    &:last-child {
      padding-bottom: 40rpx;
    }
  }
  &__group-title {
    padding: 0 8rpx 12rpx;
    font-size: 26rpx;
    font-weight: 600;
    color: $l-text-2;
  }
  &__panel {
    background: #fff;
    border-radius: $l-radius;
    box-shadow: $l-shadow;
    overflow: hidden;
  }
  &__item {
    display: flex;
    align-items: center;
    padding: 24rpx 28rpx;
    border-bottom: 1rpx solid $l-border;
    &:last-child {
      border-bottom: none;
    }
    &--hover {
      background: #fafbfd;
    }
  }
  &__icon {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 80rpx;
    height: 80rpx;
    border-radius: 24rpx;
  }
  &__text {
    flex: 1;
    min-width: 0;
    margin: 0 20rpx 0 24rpx;
  }
  &__name {
    font-size: 30rpx;
    font-weight: 600;
  }
  &__remark {
    display: -webkit-box;
    margin-top: 4rpx;
    font-size: 24rpx;
    line-height: 1.5;
    color: $l-text-3;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }
}
</style>
