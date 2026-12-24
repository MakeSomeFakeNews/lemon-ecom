<template>
  <view class="wb">
    <l-nav :solid="scrolled" :placeholder="false">
      <image class="wb__logo" src="/static/logo.png" mode="aspectFit" />
      <text class="wb__app">{{ userState.tenantName || t('common.appName') }}</text>
    </l-nav>

    <view class="wb__hero" :style="{ paddingTop: bar.top + bar.height + 'px' }">
      <view class="wb__hello">{{ greeting }}</view>
      <!-- 电商销售概览 -->
      <template v-if="kpi">
        <view class="wb__periods">
          <text v-for="k in kpis" :key="k.key" class="wb__period" :class="{ 'wb__period--active': k.key === period }" @click="period = k.key">{{ t('ecom.kpi.' + k.key) }}</text>
        </view>
        <view class="wb__main" @click="openKey('ecom-data')">
          <view class="wb__main-label">{{ t('ecom.kpi.sales') }}</view>
          <view class="wb__main-value">{{ shortMoney(kpi.current.sales) }}</view>
          <view class="wb__main-rate">
            <template v-if="kpi.mom?.sales !== null && kpi.mom?.sales !== undefined">
              <l-icon :name="kpi.mom.sales >= 0 ? 'trending-up' : 'trending-down'" :size="30" :color="kpi.mom.sales >= 0 ? '#7be3b5' : '#ffb3a8'" />
              <text class="wb__main-percent">{{ (kpi.mom.sales >= 0 ? '+' : '') + kpi.mom.sales }}%</text>
              <text>{{ t('ecom.kpi.vs.' + kpi.key) }}</text>
            </template>
            <text v-else>{{ t('ecom.kpi.noCompare') }}</text>
          </view>
        </view>
        <view class="wb__metrics">
          <view v-for="m in ['orders', 'units', 'profit']" :key="m" class="wb__metric">
            <view class="wb__metric-value">{{ m === 'profit' ? shortMoney(kpi.current[m]) : qty(kpi.current[m]) }}</view>
            <view class="wb__metric-label">{{ t('ecom.kpi.' + m) }}</view>
          </view>
        </view>
      </template>
    </view>

    <view class="wb__body">
      <!-- 待办：先显示最紧急的几项 -->
      <l-card :title="t('common.todo')">
        <template #extra><text v-if="todos.length > TODO_LIMIT" @click="expanded = !expanded">{{ expanded ? t('common.collapse') : t('common.expand', { n: todos.length }) }}</text></template>
        <view v-if="!todos.length" class="wb__none"><l-icon name="circle-check" :size="40" color="#12a86b" /><text class="wb__none-text">{{ t('common.noTodo') }}</text></view>
        <view v-for="(item, i) in shownTodos" :key="i" class="wb__todo" hover-class="wb__entry--hover" @click="openLink(item.link)">
          <view class="wb__todo-count" :class="'wb__todo-count--' + item.level">{{ item.count > 999 ? '999+' : item.count }}</view>
          <text class="wb__todo-title">{{ item.title }}</text>
          <l-icon v-if="entryOfLink(item.link)" name="chevron-right" :size="32" color="#b6bfcc" />
          <text v-else class="wb__pc">{{ t('common.pcOnly') }}</text>
        </view>
      </l-card>

      <!-- 功能入口：按分组，图标颜色随分组 -->
      <view v-if="groups.length" class="wb__panel">
        <view v-for="g in groups" :key="g.key" class="wb__group">
          <view class="wb__group-title">{{ t('common.group.' + g.key) }}</view>
          <view class="wb__grid">
            <view v-for="e in g.entries" :key="e.key" class="wb__entry" hover-class="wb__entry--hover" @click="openEntry(e)">
              <view class="wb__icon" :style="{ background: TONES[g.key].bg }"><l-icon :name="e.icon" :size="48" :color="TONES[g.key].color" :stroke="1.8" /></view>
              <text class="wb__entry-title">{{ t(e.title) }}</text>
            </view>
          </view>
        </view>
      </view>

      <!-- 经营概览：有对应权限时才有数据 -->
      <l-card v-if="cards.length" :title="t('common.business')">
        <view class="wb__cards">
          <view v-for="c in cards" :key="c.key" class="wb__card">
            <view class="wb__card-label">{{ c.label }}</view>
            <view class="wb__card-value">{{ c.kind === 'MONEY' ? shortMoney(c.value) : qty(c.value) }}</view>
            <view v-if="c.previous !== null && c.previous !== undefined && Number(c.previous) !== 0" class="wb__card-rate" :class="rate(c) >= 0 ? 'up' : 'down'">
              {{ t('common.vsLastMonth', { rate: (rate(c) >= 0 ? '+' : '') + rate(c) + '%' }) }}
            </view>
          </view>
        </view>
      </l-card>
      <l-empty v-if="userState.loaded && !groups.length" :text="t('common.noEntries')" icon="lock" />
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onPageScroll, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { hasPerm, userState } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { applyTabBar, setMessageBadge } from '@/utils/tabbar'
import { navBar } from '@/utils/nav'
import { getBusiness, getTodos } from '@/api/dashboard'
import { getKpi } from '@/api/ecom'
import { unreadCount } from '@/api/message'
import { GROUPS, TONES, entryOfLink, loadEntryRules, openEntry, visibleEntries } from '@/config/entries'
import { qty, shortMoney } from '@/utils/format'
import { requestSubscribe } from '@/utils/subscribe'

const TODO_LIMIT = 3
const LEVELS = ['danger', 'warning']
const { t } = useI18n()
const bar = navBar()
const todos = ref([])
const cards = ref([])
const kpis = ref([])
const period = ref('TODAY')
const expanded = ref(false)
const scrolled = ref(false)
onPageScroll((e) => (scrolled.value = e.scrollTop > 40))

const kpi = computed(() => kpis.value.find((k) => k.key === period.value))
const shownTodos = computed(() => (expanded.value ? todos.value : todos.value.slice(0, TODO_LIMIT)))
const greeting = computed(() => {
  const h = new Date().getHours()
  const key = h < 11 ? 'morning' : h < 13 ? 'noon' : h < 18 ? 'afternoon' : 'evening'
  return t('common.greeting.' + key, { name: userState.user?.nickname || userState.user?.username || '' })
})

const groups = computed(() => {
  if (!userState.loaded) return []
  // 底部导航已有的不重复显示
  const entries = visibleEntries().filter((e) => !e.tab)
  return GROUPS.map((key) => ({ key, entries: entries.filter((e) => e.group === key) })).filter((g) => g.entries.length)
})

const rate = (c) => Math.round(((Number(c.value) - Number(c.previous)) / Math.abs(Number(c.previous))) * 1000) / 10
const level = (x) => (LEVELS.includes(x.level) ? LEVELS.indexOf(x.level) : LEVELS.length)

async function load() {
  loadEntryRules()
  const [td, bz, unread, kp] = await Promise.all([
    getTodos().catch(() => []),
    getBusiness().catch(() => []),
    unreadCount().catch(() => 0),
    hasPerm('ecom:dashboard:list') ? getKpi().catch(() => []) : []
  ])
  todos.value = [...(td || [])].sort((a, b) => level(a) - level(b))
  cards.value = bz || []
  kpis.value = kp || []
  setMessageBadge(unread)
}

onShow(async () => {
  applyTabBar()
  if (await ensureLogin()) load()
})

onPullDownRefresh(async () => {
  await load()
  uni.stopPullDownRefresh()
})

function openKey(key) {
  const entry = visibleEntries().find((e) => e.key === key)
  if (entry) openEntry(entry)
}

function openLink(link) {
  requestSubscribe()
  const entry = entryOfLink(link)
  if (entry) openEntry(entry, link)
  else uni.showToast({ title: t('common.onlyOnPc'), icon: 'none' })
}
</script>

<style lang="scss">
.wb {
  padding-bottom: 24rpx;
  &__logo {
    width: 48rpx;
    height: 48rpx;
    margin-right: 16rpx;
  }
  &__app {
    font-size: 30rpx;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__hero {
    padding: 0 32rpx 132rpx;
    color: #fff;
    background: linear-gradient(160deg, $l-brand-from 10%, $l-brand-to 100%);
  }
  &__hello {
    padding-top: 24rpx;
    font-size: 28rpx;
    color: rgba(255, 255, 255, 0.78);
  }
  &__periods {
    display: inline-flex;
    margin-top: 28rpx;
    padding: 6rpx;
    border-radius: 32rpx;
    background: rgba(255, 255, 255, 0.12);
  }
  &__period {
    padding: 0 28rpx;
    border-radius: 26rpx;
    font-size: 24rpx;
    line-height: 52rpx;
    color: rgba(255, 255, 255, 0.8);
    &--active {
      font-weight: 600;
      color: $l-brand-from;
      background: $l-lemon;
    }
  }
  &__main {
    margin-top: 28rpx;
  }
  &__main-label {
    font-size: 26rpx;
    color: rgba(255, 255, 255, 0.72);
  }
  &__main-value {
    margin-top: 4rpx;
    font-size: 76rpx;
    font-weight: 700;
    line-height: 1.2;
    font-family: $l-num;
  }
  &__main-rate {
    display: flex;
    align-items: center;
    margin-top: 8rpx;
    font-size: 24rpx;
    color: rgba(255, 255, 255, 0.72);
  }
  &__main-percent {
    margin: 0 12rpx 0 8rpx;
    font-weight: 600;
    color: #fff;
  }
  &__metrics {
    display: flex;
    margin-top: 32rpx;
  }
  &__metric {
    flex: 1;
  }
  &__metric-value {
    font-size: 36rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__metric-label {
    font-size: 24rpx;
    color: rgba(255, 255, 255, 0.72);
  }
  &__body {
    position: relative;
    margin-top: -92rpx;
  }
  &__panel {
    margin: 20rpx 24rpx;
    padding: 12rpx 12rpx 20rpx;
    background: #fff;
    border-radius: $l-radius;
    box-shadow: $l-shadow;
  }
  &__group-title {
    padding: 20rpx 16rpx 8rpx;
    font-size: 26rpx;
    font-weight: 600;
    color: $l-text-2;
  }
  &__grid {
    display: flex;
    flex-wrap: wrap;
  }
  &__entry {
    width: 20%;
    display: flex;
    flex-direction: column;
    align-items: center;
    padding: 12rpx 0;
    &--hover {
      opacity: 0.6;
    }
  }
  &__icon {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 92rpx;
    height: 92rpx;
    border-radius: 28rpx;
  }
  &__entry-title {
    margin-top: 12rpx;
    font-size: 24rpx;
    text-align: center;
    color: $l-text;
  }
  &__none {
    display: flex;
    align-items: center;
    padding: 8rpx 0;
  }
  &__none-text {
    margin-left: 16rpx;
    color: $l-text-2;
  }
  &__todo {
    display: flex;
    align-items: center;
    padding: 16rpx 0;
  }
  &__todo-count {
    min-width: 72rpx;
    padding: 0 12rpx;
    box-sizing: border-box;
    border-radius: $l-radius-s;
    font-size: 28rpx;
    font-weight: 600;
    font-family: $l-num;
    line-height: 48rpx;
    text-align: center;
    color: #0b5cd6;
    background: $l-primary-soft;
    &--danger {
      color: #c62f34;
      background: $l-danger-soft;
    }
    &--warning {
      color: #b56200;
      background: $l-warning-soft;
    }
  }
  &__todo-title {
    flex: 1;
    min-width: 0;
    margin: 0 20rpx;
    font-size: 28rpx;
  }
  &__pc {
    font-size: 22rpx;
    color: $l-text-4;
  }
  &__cards {
    display: flex;
    flex-wrap: wrap;
    gap: 32rpx 0;
  }
  &__card {
    width: 50%;
  }
  &__card-label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__card-value {
    margin-top: 4rpx;
    font-size: 38rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__card-rate {
    font-size: 22rpx;
    color: $l-text-3;
    &.up {
      color: $l-success;
    }
    &.down {
      color: $l-danger;
    }
  }
}
</style>
