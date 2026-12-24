<template>
  <view class="ss">
    <l-segmented v-model="mode" :options="modes" @change="onMode" />

    <template v-if="mode === 'camera'">
      <!-- #ifdef MP-WEIXIN -->
      <view class="ss__camera">
        <camera v-if="cameraOn" class="ss__camera-view" mode="scanCode" :flash="torch ? 'torch' : 'off'" @scancode="onCamera" @error="onCameraError" />
        <view v-else class="ss__camera-off" @click="cameraOn = true">
          <l-icon name="scan-line" :size="96" color="#ffffff" :stroke="1.6" />
          <text class="ss__camera-text">{{ t('ecom.scan.start') }}</text>
        </view>
      </view>
      <view v-if="cameraOn" class="ss__camera-bar">
        <view class="ss__camera-btn" @click="torch = !torch">{{ t(torch ? 'ecom.scan.torchOff' : 'ecom.scan.torchOn') }}</view>
        <view class="ss__camera-btn" @click="cameraOn = false">{{ t('ecom.scan.stop') }}</view>
      </view>
      <!-- #endif -->
      <!-- #ifndef MP-WEIXIN -->
      <view class="ss__camera-off ss__camera" @click="scanLoop">
        <l-icon name="scan-line" :size="96" color="#ffffff" :stroke="1.6" />
        <text class="ss__camera-text">{{ t('ecom.scan.start') }}</text>
      </view>
      <!-- #endif -->
    </template>
    <l-scan-input v-else :focus="focus" :placeholder="t('ecom.scan.placeholder')" @scan="onInput" />

    <view class="ss__hint"><l-icon name="info" :size="28" color="#8893a5" /><text class="ss__hint-text">{{ t('ecom.scan.hint') }}</text></view>

    <!-- 本次结果：远看也能分清成功、失败 -->
    <view v-if="busy" class="ss__result ss__result--busy">
      <l-icon name="clock" :size="80" color="#1677ff" />
      <view class="ss__result-main">
        <view class="ss__result-title">{{ t('ecom.scan.processing') }}</view>
        <view class="ss__result-code">{{ busy }}</view>
      </view>
    </view>
    <view v-else-if="last" class="ss__result" :class="'ss__result--' + last.tone">
      <l-icon :name="ICONS[last.tone]" :size="104" color="#ffffff" />
      <view class="ss__result-main">
        <view class="ss__result-title">{{ t('ecom.scan.' + last.tone) }}</view>
        <view class="ss__result-code">{{ last.code }}</view>
        <view v-if="last.message" class="ss__result-msg">{{ last.message }}</view>
      </view>
    </view>
    <view v-else class="ss__ready">{{ t('ecom.scan.ready') }}</view>

    <l-card v-if="!busy && last && last.items.length" :title="t('ecom.scan.checkItems')">
      <template #extra>{{ t('ecom.order.pieces', { n: last.pieces }) }}</template>
      <view v-for="it in last.items" :key="it.id" class="ss__item">
        <view class="ss__item-main">
          <view class="ss__item-name">{{ it.name }}</view>
          <view class="ss__item-sub">{{ it.sub }}</view>
        </view>
        <text class="ss__item-qty">{{ it.qty }}<text class="ss__item-unit">{{ it.unit }}</text></text>
      </view>
      <view class="ss__ship">{{ last.ship }}</view>
    </l-card>

    <l-card>
      <view class="l-stats">
        <view v-if="waiting !== null" class="l-stats__item">
          <view class="l-stats__value">{{ waiting }}</view>
          <view class="l-stats__label">{{ t('ecom.scan.waiting') }}</view>
        </view>
        <view class="l-stats__item">
          <view class="l-stats__value ss__ok">{{ okCount }}</view>
          <view class="l-stats__label">{{ t('ecom.scan.okCount') }}</view>
        </view>
        <view class="l-stats__item">
          <view class="l-stats__value" :class="{ ss__bad: failCount }">{{ failCount }}</view>
          <view class="l-stats__label">{{ t('ecom.scan.failCount') }}</view>
        </view>
      </view>
      <view v-if="history.length" class="ss__history">
        <view v-for="h in history" :key="h.seq" class="ss__row">
          <l-icon :name="ICONS[h.tone]" :size="36" :color="h.tone === 'success' ? '#12a86b' : '#e5484d'" />
          <view class="ss__row-main">
            <view class="ss__row-code">{{ h.code }}</view>
            <view class="ss__row-sub">{{ h.tone === 'success' ? h.ship : h.message }}</view>
          </view>
          <text class="ss__row-time">{{ h.time }}</text>
        </view>
      </view>
    </l-card>
  </view>
</template>

<script setup>
import { computed, nextTick, ref } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { EcomPackageStatus } from '@web/constants/enums'
import { packageStatusCounts, scanShip } from '@/api/ecom'
import { scanCode, vibrate } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { hasPerm } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { qty } from '@/utils/format'
import { notifyChanged, sumQty } from '../ecom'

/**
 * 扫描发货：扫到运单号（或包裹号）立即发货（生成销售出库、回传平台），结果大字显示并振动，可以不停顿地连续扫。
 * - 摄像头：微信中用页内相机连续识别，同一个码离开画面 3 秒后才会再次提交
 * - 扫码枪：输入框保持焦点，扫码枪输入加回车
 * - 上一个还在处理时扫到的先排队；正在处理、排队中和本次已发货的码不重复提交
 */
const { t } = useI18n()
useTitle('ecom.entry.scanShip')

const MODE_KEY = 'lemon_mp_scan_ship_mode'
const ICONS = { success: 'circle-check', fail: 'circle-x', duplicate: 'circle-alert' }
/** 摄像头连续识别到同一个码的间隔（毫秒） */
const REPEAT_GAP = 3000

const mode = ref(uni.getStorageSync(MODE_KEY) === 'gun' ? 'gun' : 'camera')
const modes = computed(() => ['camera', 'gun'].map((value) => ({ value, label: t('ecom.scan.mode.' + value) })))
const focus = ref(false)
const cameraOn = ref(false)
const torch = ref(false)

const busy = ref('')
const last = ref(null)
const history = ref([])
const waiting = ref(null)
const okCount = computed(() => history.value.filter((h) => h.tone === 'success').length)
const failCount = computed(() => history.value.length - okCount.value)

const queue = []
/** 本次已发货的运单号、包裹号和扫到的码 */
const shipped = new Set()
const norm = (code) => String(code).trim().toUpperCase()
let seq = 0

function loadWaiting() {
  if (!hasPerm('ecom:package:list')) return
  packageStatusCounts()
    .then((c) => (waiting.value = c?.[EcomPackageStatus.LABELED] || 0))
    .catch(() => {})
}

async function submit(raw) {
  const code = String(raw || '').trim()
  if (!code || norm(busy.value) === norm(code) || queue.some((c) => norm(c) === norm(code))) return
  if (shipped.has(norm(code))) {
    if (!busy.value) last.value = { tone: 'duplicate', code, message: t('ecom.scan.duplicateTip'), items: [] }
    vibrate(false)
    return
  }
  queue.push(code)
  if (busy.value) return
  while (queue.length) await ship(queue.shift())
}

async function ship(code) {
  busy.value = code
  const entry = { seq: ++seq, code, time: new Date().toTimeString().slice(0, 8), items: [], message: '' }
  try {
    const p = await scanShip(code)
    const items = p.items || []
    Object.assign(entry, {
      tone: 'success',
      code: p.packageNo || code,
      ship: [p.storeName, p.carrierName, p.trackingNo, p.shipName].filter(Boolean).join(' · '),
      // 核对的是实物，数量按物料件数（多件装、组合商品已换算）
      items: items.map((it) => ({
        id: it.id,
        name: it.materialName || it.title || it.sellerSku,
        sub: [it.materialSpec, it.sellerSku, it.platformOrderNo].filter(Boolean).join(' · '),
        qty: qty(it.materialQty ?? it.qty),
        unit: it.unit || ''
      })),
      pieces: sumQty(items.map((it) => ({ qty: it.materialQty ?? it.qty })))
    })
    ;[code, p.packageNo, p.trackingNo].filter(Boolean).forEach((c) => shipped.add(norm(c)))
  } catch (e) {
    // 网络中断时不知道是否已发货，提示再扫一次确认（已发货的会提示已发货）
    const unknown = e?.message === t('common.networkError')
    Object.assign(entry, { tone: 'fail', message: unknown ? t('ecom.scan.unknown') : e?.message || t('ecom.scan.fail') })
  } finally {
    busy.value = ''
  }
  last.value = entry
  history.value = [entry, ...history.value]
  const ok = entry.tone === 'success'
  vibrate(ok)
  if (ok) {
    loadWaiting()
    notifyChanged('order')
  }
}

// ---------------------------------------------------------------- 扫码枪
/** 提交后让输入框重新获得焦点，等待下一次扫描 */
function refocus() {
  focus.value = false
  nextTick(() => setTimeout(() => (focus.value = mode.value === 'gun'), 50))
}
function onInput(code) {
  submit(code)
  refocus()
}

function onMode(value) {
  uni.setStorageSync(MODE_KEY, value)
  cameraOn.value = false
  refocus()
}

// ---------------------------------------------------------------- 摄像头
// #ifdef MP-WEIXIN
let seen = { code: '', at: 0 }
function onCamera(e) {
  const code = String(e.detail?.result || '').trim()
  if (!code) return
  const now = Date.now()
  const repeat = code === seen.code && now - seen.at < REPEAT_GAP
  seen = { code, at: now }
  if (!repeat) submit(code)
}
function onCameraError() {
  cameraOn.value = false
  uni.showModal({
    title: t('ecom.scan.cameraDenied'),
    content: t('ecom.scan.cameraDeniedTip'),
    confirmText: t('ecom.scan.openSetting'),
    cancelText: t('common.cancel'),
    success: (r) => r.confirm && uni.openSetting()
  })
}
// #endif

// #ifndef MP-WEIXIN
/** 没有页内相机的平台：扫完一个显示结果后自动打开下一次，取消时结束 */
async function scanLoop() {
  for (let code = await scanCode(); code; code = await scanCode()) {
    await submit(code)
    await new Promise((resolve) => setTimeout(resolve, 1200))
  }
}
// #endif

onLoad(async () => {
  if (await ensureLogin()) loadWaiting()
})
onShow(() => {
  if (mode.value === 'gun') refocus()
  // #ifdef MP-WEIXIN
  uni.setKeepScreenOn({ keepScreenOn: true })
  // #endif
})
onHide(() => {
  cameraOn.value = false
})
onUnload(() => {
  // #ifdef MP-WEIXIN
  uni.setKeepScreenOn({ keepScreenOn: false })
  // #endif
})
</script>

<style lang="scss">
.ss {
  padding-bottom: 40rpx;
  &__camera {
    height: 360rpx;
    margin: 20rpx 24rpx;
    overflow: hidden;
    border-radius: $l-radius;
    background: $l-brand-from;
  }
  &__camera-view {
    width: 100%;
    height: 100%;
  }
  &__camera-off {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    height: 360rpx;
    color: #fff;
  }
  &__camera-text {
    margin-top: 20rpx;
    font-size: 32rpx;
    font-weight: 600;
  }
  &__camera-bar {
    display: flex;
    gap: 20rpx;
    margin: 0 24rpx 20rpx;
  }
  &__camera-btn {
    flex: 1;
    height: 72rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    line-height: 72rpx;
    text-align: center;
    color: $l-text-2;
    background: #fff;
  }
  &__hint {
    display: flex;
    align-items: flex-start;
    padding: 0 32rpx;
  }
  &__hint-text {
    flex: 1;
    margin-left: 10rpx;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
  }
  &__ready {
    margin: 20rpx 24rpx;
    padding: 56rpx 28rpx;
    border: 2rpx dashed $l-line;
    border-radius: $l-radius;
    font-size: 28rpx;
    text-align: center;
    color: $l-text-3;
  }
  &__result {
    display: flex;
    align-items: center;
    min-height: 180rpx;
    margin: 20rpx 24rpx;
    padding: 32rpx;
    border-radius: $l-radius;
    color: #fff;
    &--success {
      background: $l-success;
    }
    &--fail {
      background: $l-danger;
    }
    &--duplicate {
      background: $l-warning;
    }
    &--busy {
      color: $l-primary;
      background: $l-primary-soft;
    }
  }
  &__result-main {
    flex: 1;
    min-width: 0;
    margin-left: 28rpx;
  }
  &__result-title {
    font-size: 48rpx;
    font-weight: 700;
    line-height: 1.3;
  }
  &__result-code {
    font-size: 28rpx;
    font-weight: 600;
    word-break: break-word;
  }
  &__result-msg {
    margin-top: 8rpx;
    font-size: 28rpx;
    line-height: 40rpx;
    word-break: break-word;
  }
  &__item {
    display: flex;
    align-items: center;
    padding: 16rpx 0;
    border-bottom: 1rpx solid $l-border;
  }
  &__item-main {
    flex: 1;
    min-width: 0;
    margin-right: 20rpx;
  }
  &__item-name {
    font-size: 30rpx;
    font-weight: 500;
  }
  &__item-sub {
    margin-top: 4rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__item-qty {
    flex-shrink: 0;
    font-size: 48rpx;
    font-weight: 700;
    font-family: $l-num;
  }
  &__item-unit {
    margin-left: 6rpx;
    font-size: 24rpx;
    font-weight: 400;
    color: $l-text-3;
  }
  &__ship {
    padding-top: 16rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__ok {
    color: $l-success;
  }
  &__bad {
    color: $l-danger;
  }
  &__history {
    margin-top: 24rpx;
    border-top: 1rpx solid $l-border;
  }
  &__row {
    display: flex;
    align-items: flex-start;
    padding: 20rpx 0 0;
  }
  &__row-main {
    flex: 1;
    min-width: 0;
    margin: 0 16rpx;
  }
  &__row-code {
    font-size: 26rpx;
    font-weight: 600;
    word-break: break-word;
  }
  &__row-sub {
    margin-top: 2rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__row-time {
    flex-shrink: 0;
    font-size: 24rpx;
    color: $l-text-3;
  }
}
</style>
