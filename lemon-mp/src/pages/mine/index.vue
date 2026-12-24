<template>
  <view class="mine">
    <l-nav :solid="scrolled" :placeholder="false"><text>{{ t('common.tab.mine') }}</text></l-nav>
    <!-- 个人卡片 -->
    <view class="mine__hero" :style="{ paddingTop: bar.top + bar.height + 'px' }">
      <view class="mine__profile">
        <image v-if="avatar" class="mine__avatar" :src="avatar" mode="aspectFill" />
        <view v-else class="mine__avatar mine__avatar--text">{{ displayName.slice(0, 1) }}</view>
        <view class="mine__who">
          <view class="mine__name">{{ displayName }}</view>
          <view class="mine__meta">
            <text>{{ [userState.user?.username, userState.tenantName, profile.deptName !== userState.tenantName && profile.deptName].filter(Boolean).join(' · ') }}</text>
          </view>
          <view v-if="profile.roleNames.length" class="mine__roles">
            <text v-for="r in profile.roleNames.slice(0, 3)" :key="r" class="mine__role">{{ r }}</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 个人数据：点击进入对应页面 -->
    <view v-if="stats.length" class="mine__stats">
      <view v-for="s in stats" :key="s.key" class="mine__stat" @click="s.open">
        <text class="mine__stat-value" :class="{ 'mine__stat-value--alert': s.alert }">{{ s.value }}</text>
        <text class="mine__stat-label">{{ s.label }}</text>
      </view>
    </view>

    <!-- 账号资料 -->
    <view class="mine__panel">
      <view class="mine__panel-title">{{ t('common.mine.account') }}</view>
      <l-cell icon="building-2" :label="t('common.mine.dept')" :value="profile.deptName" />
      <l-cell icon="shield" :label="t('common.mine.roles')" :value="profile.roleNames.join('、')" />
      <l-cell icon="phone" :label="t('common.mine.phone')" :value="userState.user?.phone" />
      <l-cell icon="mail" :label="t('common.mine.email')" :value="userState.user?.email" />
    </view>

    <!-- 设置 -->
    <view class="mine__panel">
      <view class="mine__panel-title">{{ t('common.mine.settings') }}</view>
      <picker :range="LOCALES" range-key="label" :value="localeIndex" @change="changeLocale">
        <l-cell icon="languages" :label="t('common.mine.language')" :value="LOCALES[localeIndex].label" arrow />
      </picker>
      <!-- #ifdef MP-WEIXIN -->
      <l-cell
        v-if="subscribeAvailable()"
        icon="bell"
       
        :label="t('common.subscribe.title')"
        :value="t('common.subscribe.tip')"
        arrow
        @click="requestSubscribe(true)"
      />
      <!-- #endif -->
      <l-cell icon="lock" :label="t('common.mine.password')" arrow @click="go('/pages/mine/password')" />
      <!-- #ifdef MP-WEIXIN -->
      <l-cell icon="arrow-left-right" :label="t('common.mine.switchAccount')" arrow @click="switchAccount" />
      <l-cell icon="unlink" :label="t('common.mine.unbind')" arrow @click="unbind" />
      <!-- #endif -->
    </view>

    <button class="l-btn l-btn--danger mine__logout" @click="doLogout">{{ t('common.mine.logout') }}</button>

    <view class="mine__footer">
      <image class="mine__logo" src="/static/logo.png" mode="aspectFit" />
      <text>{{ t('common.appName') }} · {{ t('common.version', { v: VERSION }) }}</text>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onPageScroll, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { FlowStatus } from '@web/constants/enums'
import { LOCALES, locale, setLocale, useI18n } from '@/locales'
import { hasPerm, resetUser, userState } from '@/store/user'
import { getProfile, logout, miniappUnbind } from '@/api/auth'
import { pageMine, pageTodo } from '@/api/workflow'
import { unreadCount } from '@/api/message'
import { runAction } from '@/composables/useAction'
import { ensureLogin } from '@/utils/session'
import { applyTabBar, setMessageBadge } from '@/utils/tabbar'
import { navBar } from '@/utils/nav'
import { fileUrl } from '@/utils/request'
import { requestSubscribe, subscribeAvailable } from '@/utils/subscribe'
import { openEntry, visibleEntries } from '@/config/entries'

const VERSION = '1.0.0'
const { t } = useI18n()
const bar = navBar()
const scrolled = ref(false)
onPageScroll((e) => (scrolled.value = e.scrollTop > 40))

const profile = reactive({ deptName: '', roleNames: [] })
/** 个人数据：待我审批、审批中的申请、未读消息（没有权限的不显示） */
const counts = reactive({ todo: null, running: null, unread: null })

const displayName = computed(() => userState.user?.nickname || userState.user?.username || '')
const avatar = computed(() => fileUrl(userState.user?.avatar))
const localeIndex = computed(() => Math.max(0, LOCALES.findIndex((l) => l.value === locale.value)))

const entry = (key) => visibleEntries().find((e) => e.key === key)
const openKey = (key, link) => () => {
  const e = entry(key)
  if (e) openEntry(e, link)
}

const stats = computed(() =>
  [
    counts.todo !== null && { key: 'todo', value: counts.todo, label: t('common.mine.statTodo'), alert: counts.todo > 0, open: openKey('approval', '/workflow/todo') },
    counts.running !== null && { key: 'running', value: counts.running, label: t('common.mine.statRunning'), open: openKey('approval', '/workflow/mine') },
    counts.unread !== null && { key: 'unread', value: counts.unread, label: t('common.mine.statUnread'), alert: counts.unread > 0, open: () => uni.switchTab({ url: '/pages/message/index' }) }
  ].filter(Boolean)
)

async function load() {
  const [p, todo, running, unread] = await Promise.all([
    getProfile().catch(() => null),
    hasPerm('wf:task:todo') ? pageTodo({ current: 1, size: 1 }).catch(() => null) : null,
    hasPerm('wf:instance:mine') ? pageMine({ current: 1, size: 1, status: FlowStatus.RUNNING }).catch(() => null) : null,
    unreadCount().catch(() => null)
  ])
  profile.deptName = p?.deptName || ''
  profile.roleNames = p?.roleNames || []
  counts.todo = todo ? todo.total : null
  counts.running = running ? running.total : null
  counts.unread = unread ?? null
  if (unread !== null) setMessageBadge(unread)
}

onShow(async () => {
  if (await ensureLogin()) load()
})

onPullDownRefresh(async () => {
  await load()
  uni.stopPullDownRefresh()
})

function go(url) {
  uni.navigateTo({ url })
}

function changeLocale(e) {
  setLocale(LOCALES[e.detail.value].value)
  applyTabBar()
}

async function signOut(url) {
  await logout().catch(() => {})
  resetUser()
  uni.reLaunch({ url })
}

function doLogout() {
  // 退出后回到登录页但不自动登录，否则绑定了微信的账号会立即重新登录
  runAction(() => Promise.resolve(), { confirm: t('common.mine.logoutConfirm'), success: ' ', then: () => signOut('/pages/login/index?switch=1') })
}

function switchAccount() {
  signOut('/pages/login/index?switch=1')
}

function unbind() {
  runAction(() => miniappUnbind(), { confirm: t('common.mine.unbindConfirm'), success: t('common.mine.unbound'), then: () => signOut('/pages/login/index?switch=1') })
}
</script>

<style lang="scss">
.mine {
  padding-bottom: 32rpx;
  &__hero {
    padding: 0 32rpx 140rpx;
    color: #fff;
    background: linear-gradient(160deg, $l-brand-from 10%, $l-brand-to 100%);
  }
  &__profile {
    display: flex;
    align-items: center;
    padding-top: 32rpx;
  }
  &__avatar {
    flex-shrink: 0;
    width: 124rpx;
    height: 124rpx;
    margin-right: 28rpx;
    border-radius: 40rpx;
    background: #fff;
    &--text {
      font-size: 52rpx;
      font-weight: 600;
      line-height: 124rpx;
      text-align: center;
      color: $l-brand-from;
      background: $l-lemon;
    }
  }
  &__who {
    flex: 1;
    min-width: 0;
  }
  &__name {
    font-size: 40rpx;
    font-weight: 600;
  }
  &__meta {
    margin-top: 4rpx;
    font-size: 24rpx;
    color: rgba(255, 255, 255, 0.75);
  }
  &__roles {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx;
    margin-top: 14rpx;
  }
  &__role {
    padding: 0 16rpx;
    border-radius: $l-radius-s;
    font-size: 22rpx;
    line-height: 38rpx;
    background: rgba(255, 255, 255, 0.16);
  }
  &__stats {
    position: relative;
    display: flex;
    margin: -92rpx 24rpx 0;
    padding: 32rpx 0;
    background: #fff;
    border-radius: $l-radius;
    box-shadow: $l-shadow;
  }
  &__stat {
    flex: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
  }
  &__stat-value {
    font-size: 44rpx;
    font-weight: 600;
    line-height: 1.2;
    font-family: $l-num;
    &--alert {
      color: $l-primary;
    }
  }
  &__stat-label {
    margin-top: 6rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__panel {
    margin: 20rpx 24rpx 0;
    padding: 12rpx 28rpx;
    background: #fff;
    border-radius: $l-radius;
    box-shadow: $l-shadow;
  }
  &__panel-title {
    padding: 16rpx 0 4rpx;
    font-size: 26rpx;
    font-weight: 600;
    color: $l-text-2;
  }
  &__logout {
    margin: 32rpx 24rpx 0;
  }
  &__footer {
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 40rpx 0 16rpx;
    font-size: 22rpx;
    color: $l-text-3;
  }
  &__logo {
    width: 32rpx;
    height: 32rpx;
    margin-right: 12rpx;
  }
}
</style>
