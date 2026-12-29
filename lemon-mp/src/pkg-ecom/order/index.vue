<template>
  <view class="ol">
    <view class="l-sticky">
      <l-search v-model="keyword" :placeholder="t('ecom.order.searchPh')" scan @search="reload">
        <StoreFilter v-model="storeId" @change="reload" />
      </l-search>
      <l-chips v-model="tab" :options="tabs" @change="paged.refresh()" />
      <view class="ol__filters">
        <view class="ol__filter" :class="{ 'ol__filter--danger': overdue }" @click="toggleOverdue">
          <l-icon name="clock" :size="28" :color="overdue ? '#c62f34' : '#8893a5'" /><text class="ol__filter-text">{{ t('ecom.order.overdueOnly') }}</text>
        </view>
        <view class="ol__filter" :class="{ 'ol__filter--active': urgency }" @click="toggleUrgency">
          <l-icon name="list-filter" :size="28" :color="urgency ? '#0b5cd6' : '#8893a5'" /><text class="ol__filter-text">{{ t('ecom.order.urgencySort') }}</text>
        </view>
      </view>
    </view>

    <l-skeleton v-if="!paged.loaded" />
    <view v-for="o in rows" :key="o.id" class="l-item" @click="open(o.id)">
      <view class="ol__head">
        <view class="ol__store">
          <text class="ol__store-name">{{ o.storeName }}</text>
          <text class="ol__time">{{ o.time }}</text>
        </view>
        <l-tag :text="dictText(dict.ecom_local_status, o.localStatus)" :color="tagTone(dict.ecom_local_status, o.localStatus)" />
      </view>

      <view v-for="it in o.items" :key="it.id" class="ol__product">
        <l-thumb :src="it.imageUrl" :size="104" />
        <view class="ol__product-main">
          <view class="ol__product-name">{{ it.title || it.materialName || it.sellerSku || '-' }}</view>
          <view class="ol__product-sku">{{ it.sellerSku || it.materialCode || '-' }}</view>
        </view>
        <view class="ol__qty">× {{ qty(it.qty) }}</view>
      </view>
      <view v-if="o.more > 0" class="ol__more">{{ t('ecom.order.moreItems', { n: o.more }) }}</view>

      <view v-for="a in o.alerts" :key="a.key" class="ol__alert" :class="'ol__alert--' + a.tone">
        <l-icon :name="a.icon" :size="30" :color="a.tone === 'danger' ? '#c62f34' : '#b56200'" />
        <text class="ol__alert-text">{{ a.title }}{{ t('ecom.common.colon') }}{{ a.text }}</text>
      </view>

      <view class="ol__money">
        <view class="ol__amount">
          <text class="ol__total">{{ o.amount }}</text>
          <text class="ol__count">{{ t('ecom.order.pieces', { n: o.pieces }) }}</text>
        </view>
        <view v-if="o.profit" class="ol__profit">
          <text class="ol__profit-label">{{ o.profitLabel }}</text>
          <text class="ol__profit-value" :class="{ 'ol__profit-value--neg': o.loss }">{{ o.profit }}</text>
        </view>
      </view>
      <view class="ol__foot">
        <text class="ol__no">{{ o.platformOrderNo }}</text>
        <text v-if="o.due" class="ol__due" :class="'ol__due--' + o.due.tone">{{ o.due.text }}</text>
        <text v-else-if="o.shipTime">{{ t('ecom.order.shippedAt', { time: shortTime(o.shipTime) }) }}</text>
      </view>
    </view>

    <l-empty :failed="paged.failed" v-if="paged.loaded && !rows.length" icon="shopping-bag" :text="emptyText">
      <button v-if="filtered" class="l-btn l-btn--ghost ol__reset" @click="reset">{{ t('ecom.common.clearFilter') }}</button>
      <button v-else-if="tab !== 'all'" class="l-btn l-btn--ghost ol__reset" @click="showAll">{{ t('ecom.order.viewAll') }}</button>
    </l-empty>
    <l-load-more v-else-if="rows.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onUnload } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { orderStatusCounts, pageOrders } from '@/api/ecom'
import { usePaged } from '@/composables/usePaged'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { ensureLogin } from '@/utils/session'
import { qty, shortTime } from '@/utils/format'
import StoreFilter from '../components/StoreFilter.vue'
import { CHANGED, ORDER_TABS, alertsOf, baseMoney, dueOf, fcMoney, isBlank, profitOf, sumQty, tabOfStatus, tagTone } from '../ecom'

/**
 * 平台订单：状态标签与 Web 端相同，数量按当前筛选汇总。查询参数（首页待办、消息链接）与 Web 端一致：
 * localStatus 定位标签、overdue 只看逾期、keyword 搜索、id 直接打开详情
 */
const { t } = useI18n()
useTitle('ecom.entry.order')
const dict = useDict('ecom_local_status')
const MAX_ITEMS = 2

const tab = ref('pending')
const keyword = ref('')
const storeId = ref(0)
const overdue = ref(false)
const urgency = ref(false)
const counts = ref({})

const filters = () => ({ storeId: storeId.value || undefined, keyword: keyword.value.trim() || undefined, overdue: overdue.value || undefined })
const paged = usePaged((p) => pageOrders({ ...p, ...filters(), localStatuses: ORDER_TABS.find((x) => x.value === tab.value).statuses, sort: urgency.value ? 'urgency' : undefined }))

const tabs = computed(() =>
  ORDER_TABS.map((x) => {
    const statuses = x.statuses.length ? x.statuses : Object.keys(counts.value)
    return { value: x.value, label: t('ecom.order.tab.' + x.value), count: statuses.reduce((sum, s) => sum + (Number(counts.value[s]) || 0), 0) }
  })
)

const rows = computed(() =>
  paged.list.map((o) => {
    const items = o.items || []
    const profit = profitOf(o)
    return {
      ...o,
      items: items.slice(0, MAX_ITEMS),
      more: items.length - MAX_ITEMS,
      pieces: sumQty(items),
      time: shortTime(o.orderTime),
      amount: fcMoney(o.currency, o.totalAmount),
      profit: isBlank(profit.value) ? '' : baseMoney(profit.value),
      loss: Number(profit.value) < 0,
      profitLabel: t(profit.est ? 'ecom.order.estProfit' : 'ecom.order.profit'),
      due: dueOf(o),
      alerts: alertsOf(o)
    }
  })
)

const filtered = computed(() => !!(keyword.value.trim() || storeId.value || overdue.value))
const emptyText = computed(() => t(filtered.value ? 'ecom.order.emptyFiltered' : tab.value === 'pending' ? 'ecom.order.emptyPending' : 'ecom.order.empty'))

function loadCounts() {
  orderStatusCounts(filters())
    .then((c) => (counts.value = c || {}))
    .catch(() => {})
}
function reload() {
  loadCounts()
  return paged.refresh()
}
function toggleOverdue() {
  overdue.value = !overdue.value
  reload()
}
function toggleUrgency() {
  urgency.value = !urgency.value
  paged.refresh()
}
function reset() {
  keyword.value = ''
  storeId.value = 0
  overdue.value = false
  reload()
}
function showAll() {
  tab.value = 'all'
  paged.refresh()
}
const open = (id) => uni.navigateTo({ url: `/pkg-ecom/order/detail?id=${id}` })

onLoad(async (q) => {
  if (q.localStatus) tab.value = tabOfStatus(q.localStatus)
  if (q.overdue === '1' || q.overdue === 'true') {
    // 逾期的订单分布在各个未发货状态，没有指定状态时看全部
    overdue.value = true
    if (!q.localStatus) tab.value = 'all'
  }
  if (q.keyword) {
    keyword.value = decodeURIComponent(q.keyword)
    if (!q.localStatus) tab.value = 'all'
  }
  uni.$on(CHANGED.order, reload)
  if (!(await ensureLogin())) return
  reload()
  if (Number(q.id)) open(Number(q.id))
})
onUnload(() => uni.$off(CHANGED.order, reload))
onPullDownRefresh(reload)
onReachBottom(() => paged.more())
</script>

<style lang="scss">
.ol {
  &__filters {
    display: flex;
    flex-wrap: wrap;
    gap: 16rpx;
    padding: 16rpx 24rpx 8rpx;
  }
  &__filter {
    display: flex;
    align-items: center;
    height: 56rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-s;
    font-size: 24rpx;
    color: $l-text-2;
    background: #e9edf4;
    &--active {
      color: #0b5cd6;
      background: $l-primary-soft;
    }
    &--danger {
      color: #c62f34;
      background: $l-danger-soft;
    }
  }
  &__filter-text {
    margin-left: 8rpx;
  }
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
  }
  &__store {
    flex: 1;
    min-width: 0;
    display: flex;
    align-items: baseline;
  }
  &__store-name {
    font-size: 26rpx;
    font-weight: 600;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__time {
    flex-shrink: 0;
    margin-left: 16rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__product {
    display: flex;
    align-items: center;
    margin-top: 20rpx;
  }
  &__product-main {
    flex: 1;
    min-width: 0;
    margin: 0 20rpx;
  }
  &__product-name {
    display: -webkit-box;
    overflow: hidden;
    font-size: 28rpx;
    line-height: 38rpx;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }
  &__product-sku {
    margin-top: 4rpx;
    font-size: 24rpx;
    color: $l-text-3;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__qty {
    flex-shrink: 0;
    font-size: 30rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__more {
    margin: 12rpx 0 0 124rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__alert {
    display: flex;
    align-items: flex-start;
    margin-top: 20rpx;
    padding: 14rpx 18rpx;
    border-radius: $l-radius-s;
    font-size: 24rpx;
    line-height: 34rpx;
    color: #b56200;
    background: $l-warning-soft;
    &--danger {
      color: #c62f34;
      background: $l-danger-soft;
    }
  }
  &__alert-text {
    flex: 1;
    min-width: 0;
    margin-left: 10rpx;
    display: -webkit-box;
    overflow: hidden;
    word-break: break-word;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }
  &__money {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    justify-content: space-between;
    gap: 4rpx 16rpx;
    margin-top: 20rpx;
  }
  &__amount {
    display: flex;
    align-items: baseline;
  }
  &__total {
    font-size: 34rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__count,
  &__profit-label {
    margin-left: 12rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__profit-value {
    margin-left: 10rpx;
    font-size: 28rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-success;
    &--neg {
      color: $l-danger;
    }
  }
  &__foot {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
    margin-top: 16rpx;
    padding-top: 16rpx;
    border-top: 1rpx solid $l-border;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__no {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__due {
    flex-shrink: 0;
    &--danger {
      font-weight: 600;
      color: $l-danger;
    }
    &--warning {
      font-weight: 600;
      color: $l-warning;
    }
  }
  &__reset {
    padding: 0 60rpx;
  }
}
</style>
