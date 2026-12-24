<template>
  <view class="lk">
    <!-- 顶部：搜索（扫码、输入法语音输入，配置了同声传译插件时可按住说话）、显示哪种价格 -->
    <view class="lk-top">
      <l-search v-model="keyword" :placeholder="t('lookup.searchPh')" scan @search="search">
        <view v-if="voice" class="lk-voice" :class="{ 'lk-voice--on': recording }" @touchstart.prevent="voiceStart" @touchend="voiceEnd" @touchcancel="voiceEnd">
          <l-icon name="mic" :size="34" color="#ffffff" />
          <text class="lk-voice__text">{{ recording ? t('lookup.voiceRelease') : t('lookup.voiceHold') }}</text>
        </view>
      </l-search>
      <view class="lk-bar" @click="openSetting">
        <text class="lk-bar__label">{{ t('lookup.showPrice') }}</text>
        <text class="lk-bar__value">{{ priceLabel }}</text>
        <l-icon name="chevron-down" :size="28" color="#1677ff" />
      </view>
      <view v-if="priceDenied" class="lk-denied">{{ t('lookup.priceDenied') }}</view>
    </view>

    <l-skeleton v-if="!loaded" />
    <!-- 每个商品：图片看大图，库存、价格两块各自打开对应的分段；点名称打开详情 -->
    <view v-for="r in rows" :key="r.materialId" class="m-card lk-item">
      <view class="lk-head">
        <view @click="detailRef.open(r, 'image')"><l-thumb :src="r.imageUrl" :size="96" /></view>
        <view class="lk-text" @click="detailRef.open(r, 'stock')">
          <view class="lk-name">{{ r.name }}</view>
          <view class="m-sub">{{ subOf(r) }}</view>
        </view>
      </view>
      <view class="lk-tiles">
        <view class="lk-tile" hover-class="lk-tile--hover" @click="detailRef.open(r, 'stock')">
          <view class="lk-tile__main">
            <view class="lk-tile__label">{{ t('lookup.colQty') }}</view>
            <view class="lk-tile__value" :class="{ 'lk-tile__value--zero': !(Number(r.qty) > 0) }">{{ Number(r.qty) > 0 ? qty(r.qty) : t('lookup.noStock') }}<text v-if="Number(r.qty) > 0" class="lk-tile__unit">{{ r.unit }}</text></view>
          </view>
          <l-icon name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
        <view v-if="showPrice" class="lk-tile" hover-class="lk-tile--hover" @click="openPrice(r)">
          <view class="lk-tile__main">
            <view class="lk-tile__label">{{ priceLabel }}</view>
            <view class="lk-tile__value lk-tile__value--price">{{ price(r.price) }}</view>
          </view>
          <l-icon v-if="canTrace" name="chevron-right" :size="28" color="#b6bfcc" />
        </view>
      </view>
    </view>
    <l-empty v-if="loaded && !rows.length && status !== 'loading'" icon="package-search" :text="keyword ? t('lookup.empty', { text: keyword }) : t('lookup.emptyAll')" />
    <l-load-more v-if="rows.length" :status="status" />

    <LookupSettingSheet ref="settingRef" @change="changePrice" />
    <LookupDetailSheet ref="detailRef" />
  </view>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { onLoad, onReachBottom } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OrderKind, QuickPrice } from '@web/constants/enums'
import { getLookupSetting, lookupPriceOptions, searchLookup } from '@/api/lookup'
import { useTitle } from '@/composables/useTitle'
import { ensureLogin } from '@/utils/session'
import { price, qty } from '@/utils/format'
import { canViewKind, kindOfPrice } from './lookup'
import { startVoice, stopVoice, voiceAvailable } from './voice'
import LookupSettingSheet from './LookupSettingSheet.vue'
import LookupDetailSheet from './LookupDetailSheet.vue'

/**
 * 商品速查（issue #97）：给客户报价时快速查商品的库存和价格。
 * 搜索规则同物料下拉（名称、规格、编码、条码、拼音首字母、去掉分隔符的缩写），可扫码；价格显示个人设置 quickLookup 中选择的一种价格
 * （与 Web 端「供应链 - 销售 - 商品速查」共用，后端按权限过滤，没有权限只显示数量）。
 * 有商品图片（issue #94）的显示主图缩略图。点「库存」看各仓库 / 批次分布，点「价格」看历史参考（进货类价格看进价历史，其他看售价历史），
 * 点图片看全部图片；都在同一个详情弹层（LookupDetailSheet）中，用分段切换，经营历史在库存分段中
 */
const { t } = useI18n()
useTitle('lookup.entry')
const keyword = ref('')
const rows = ref([])
const loaded = ref(false)
/** loading | more | noMore */
const status = ref('more')
const options = ref([])
const setting = ref(null)
/** 后端实际显示的价格（没有权限时为空） */
const shownPrice = ref(null)
const shownLabel = ref('')
const priceDenied = ref(false)
const voice = voiceAvailable()
const recording = ref(false)

const settingRef = ref()
const detailRef = ref()

const selected = computed(() => setting.value || QuickPrice.LAST_SALES)
const showPrice = computed(() => !!shownPrice.value)
/** 能看售价或进价历史时价格才可以点开 */
const canTrace = computed(() => canViewKind(OrderKind.SALES) || canViewKind(OrderKind.PURCHASE))
const subOf = (r) => [r.spec, r.code].filter(Boolean).join(' · ')
const priceLabel = computed(() => {
  if (selected.value === QuickPrice.NONE) return t('lookup.noPrice')
  return shownLabel.value || options.value.find((o) => o.type === selected.value)?.label || t('lookup.colPrice')
})

onLoad(async () => {
  if (!(await ensureLogin())) return
  const [s, opts] = await Promise.all([getLookupSetting().catch(() => null), lookupPriceOptions().catch(() => [])])
  setting.value = s?.price || null
  options.value = opts || []
  search()
})
onReachBottom(() => {
  if (status.value === 'more') load(page + 1)
})

let page = 1
let seq = 0
let timer
async function load(p) {
  const current = ++seq
  status.value = 'loading'
  try {
    const res = await searchLookup({ keyword: keyword.value.trim() || undefined, price: selected.value, current: p })
    if (current !== seq) return
    page = p
    const list = res?.rows || []
    rows.value = p === 1 ? list : rows.value.concat(list.filter((r) => !rows.value.some((x) => x.materialId === r.materialId)))
    shownPrice.value = res?.price || null
    shownLabel.value = res?.priceLabel || ''
    priceDenied.value = !!res?.priceDenied
    status.value = res?.hasMore ? 'more' : 'noMore'
  } catch (e) {
    if (current === seq) status.value = 'more'
  } finally {
    if (current === seq) loaded.value = true
  }
}

let searched = ''
function search() {
  clearTimeout(timer)
  searched = keyword.value
  load(1)
}

// 边输入边搜索；回车、清空、扫码、语音已经直接搜索过的不重复
watch(keyword, (v) => {
  clearTimeout(timer)
  if (v !== searched) timer = setTimeout(search, 400)
})

onBeforeUnmount(() => clearTimeout(timer))

function openSetting() {
  settingRef.value.open(options.value, selected.value)
}

function changePrice(type) {
  setting.value = type
  search()
}

/** 价格历史：没有对应方向的权限时打开另一个方向 */
function openPrice(r) {
  if (!canTrace.value) return
  const kind = kindOfPrice(shownPrice.value)
  const other = kind === OrderKind.SALES ? OrderKind.PURCHASE : OrderKind.SALES
  detailRef.value.open(r, canViewKind(kind) ? kind : other)
}

// ---------------------------------------------------------------- 语音（同声传译插件，见 voice.js）
function voiceStart() {
  recording.value = startVoice({
    onResult: (text) => {
      recording.value = false
      keyword.value = text
      search()
    },
    onError: (key) => {
      recording.value = false
      uni.showToast({ title: t(key), icon: 'none' })
    }
  })
}

function voiceEnd() {
  if (!recording.value) return
  stopVoice()
}
</script>

<style lang="scss">
@import '../mobile.scss';

.lk {
  padding-bottom: env(safe-area-inset-bottom);
}
/* 吸顶（--window-top 为 H5 标题栏高度，小程序中为 0） */
.lk-top {
  position: sticky;
  top: var(--window-top, 0);
  z-index: 5;
  background: $l-bg;
}
.lk-voice {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  height: 76rpx;
  padding: 0 24rpx;
  color: #fff;
  background: $l-primary;
  border-radius: $l-radius-m;
  &--on {
    background: $l-danger;
  }
  &__text {
    margin-left: 8rpx;
    font-size: 26rpx;
  }
}
.lk-bar {
  display: flex;
  align-items: center;
  height: 76rpx;
  padding: 0 32rpx;
  font-size: 26rpx;
  &__label {
    color: $l-text-3;
  }
  &__value {
    margin: 0 6rpx 0 16rpx;
    font-weight: 600;
    color: $l-primary;
  }
}
.lk-denied {
  margin: 0 24rpx 12rpx;
  padding: 16rpx 24rpx;
  border-radius: $l-radius-m;
  font-size: 26rpx;
  color: #b56200;
  background: $l-warning-soft;
}
.lk-item {
  margin-top: 0;
}
.lk-head {
  display: flex;
  align-items: center;
  gap: 20rpx;
}
.lk-text {
  flex: 1;
  min-width: 0;
}
.lk-name {
  font-size: 30rpx;
  font-weight: 600;
  line-height: 1.4;
  word-break: break-word;
}
.lk-tiles {
  display: flex;
  gap: 16rpx;
  margin-top: 20rpx;
}
.lk-tile {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  padding: 14rpx 12rpx 14rpx 20rpx;
  border-radius: $l-radius-m;
  background: $l-fill;
  &--hover {
    opacity: 0.6;
  }
  &__main {
    flex: 1;
    min-width: 0;
  }
  &__label {
    font-size: 24rpx;
    color: $l-text-3;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__value {
    font-size: 40rpx;
    font-weight: 700;
    line-height: 1.3;
    font-family: $l-num;
    word-break: break-all;
    &--price {
      color: $l-primary;
    }
    &--zero {
      font-size: 32rpx;
      line-height: 52rpx;
      color: $l-danger;
    }
  }
  &__unit {
    margin-left: 8rpx;
    font-size: 24rpx;
    font-weight: 400;
    color: $l-text-3;
  }
}
</style>
