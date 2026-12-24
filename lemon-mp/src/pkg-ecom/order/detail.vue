<template>
  <view>
    <l-skeleton v-if="!order && !failed" />
    <l-empty v-if="failed" icon="circle-alert" :text="t('ecom.common.loadFailed')">
      <button class="l-btn l-btn--ghost od__retry" @click="load">{{ t('ecom.data.retry') }}</button>
    </l-empty>
    <template v-if="order">
      <!-- 状态：现在到哪一步、多久内要发货 -->
      <l-card>
        <view class="od__status">
          <text class="od__status-text">{{ dictText(dict.ecom_local_status, order.localStatus) }}</text>
          <text v-if="due" class="od__due" :class="'od__due--' + due.tone">{{ due.text }}</text>
          <text v-else-if="order.shipTime" class="od__due">{{ t('ecom.order.shippedAt', { time: shortTime(order.shipTime) }) }}</text>
        </view>
        <view class="od__no" @click="copyText(order.platformOrderNo)">
          <text class="od__no-text">{{ order.platformOrderNo }}</text>
          <l-icon name="copy" :size="30" color="#8893a5" />
        </view>
        <view class="od__tags">
          <l-tag :text="order.storeName" />
          <l-tag :text="dictText(dict.ecom_order_status, order.status)" :color="tagTone(dict.ecom_order_status, order.status)" />
          <l-tag :text="dictText(dict.ecom_fulfillment, order.fulfillment)" :color="tagTone(dict.ecom_fulfillment, order.fulfillment)" />
          <l-tag v-if="showType" :text="dictText(dict.ecom_order_type, order.orderType)" color="purple" />
          <l-tag v-for="tg in order.tags || []" :key="tg.id" :text="tg.name" :color="tg.color" />
        </view>
        <view v-for="a in alerts" :key="a.key" class="od__alert" :class="'od__alert--' + a.tone">
          <l-icon :name="a.icon" :size="34" :color="a.tone === 'danger' ? '#c62f34' : '#b56200'" />
          <view class="od__alert-main">
            <view class="od__alert-title">{{ a.title }}</view>
            <view class="od__alert-text">{{ a.text }}</view>
          </view>
        </view>
      </l-card>

      <l-card :title="t('ecom.order.items')">
        <template #extra>{{ t('ecom.order.pieces', { n: sumQty(order.items) }) }}</template>
        <view v-for="it in items" :key="it.id" class="od__item">
          <view @click="previewImage(it.imageUrl)"><l-thumb :src="it.imageUrl" :size="120" /></view>
          <view class="od__item-main">
            <view class="od__item-name">{{ it.title || it.materialName || it.sellerSku }}</view>
            <view class="od__item-sub">{{ it.sellerSku || '-' }}</view>
            <view v-if="it.material" class="od__item-sub">{{ it.material }}</view>
            <l-tag v-else :text="t('ecom.order.unmapped')" color="danger" />
            <view class="od__item-line">
              <text>{{ it.priceText }}</text>
              <text class="od__item-qty">× {{ qty(it.qty) }}</text>
            </view>
          </view>
        </view>
      </l-card>

      <OrderMoney :order="order" />

      <l-card :title="t('ecom.order.receiver')">
        <template #extra>
          <view class="od__copy" @click="copyText(receiverText)"><l-icon name="copy" :size="28" color="#1677ff" /><text class="od__copy-text">{{ t('ecom.order.copyAddress') }}</text></view>
        </template>
        <view class="od__receiver">{{ [order.shipName || order.buyerName, order.shipPhone].filter(Boolean).join('  ') || '-' }}</view>
        <view class="od__address">{{ address || '-' }}</view>
        <view v-if="order.note" class="od__quote">{{ t('ecom.order.buyerNote') }}{{ t('ecom.common.colon') }}{{ order.note }}</view>
      </l-card>

      <l-card :title="t('ecom.order.packages')">
        <view v-if="!packages.length" class="od__none">{{ order.trackingNo ? [order.carrier, order.trackingNo].filter(Boolean).join(' ') : t('ecom.order.noPackage') }}</view>
        <view v-for="p in packages" :key="p.pkg.id" class="od__package"><OrderPackage :pkg="p.pkg" :events="p.events" /></view>
      </l-card>

      <l-card :title="t('ecom.order.info')">
        <l-cell :label="t('ecom.order.orderTime')" :value="order.orderTime" />
        <l-cell :label="t('ecom.order.paidTime')" :value="order.paidTime" />
        <l-cell :label="t('ecom.order.shipBy')" :value="order.shipBy" />
        <l-cell :label="t('ecom.order.warehouse')" :value="order.warehouseName" />
        <l-cell :label="t('ecom.order.channel')" :value="order.channelName" />
        <l-cell v-if="order.sourceOrderNo" :label="t('ecom.order.sourceOrder')" :value="order.sourceOrderNo" />
        <l-cell v-if="order.remark" :label="t('common.remark')" :value="order.remark" />
      </l-card>

      <l-card :title="t('ecom.order.logs')">
        <template #extra>
          <view v-if="hasPerm('ecom:order:tag')" class="od__copy" @click="openSheet('note')"><l-icon name="pencil" :size="28" color="#1677ff" /><text class="od__copy-text">{{ t('ecom.order.addNote') }}</text></view>
        </template>
        <l-steps v-if="logSteps.length" :items="logSteps" />
        <view v-else class="od__none">{{ t('ecom.order.noLogs') }}</view>
        <view v-if="logs.length > LOG_LIMIT" class="od__more" @click="allLogs = !allLogs">{{ allLogs ? t('common.collapse') : t('common.expand', { n: logs.length }) }}</view>
      </l-card>

      <template v-if="actions.length">
        <view class="l-footer-space" />
        <view class="l-footer">
          <button v-for="a in actions" :key="a.key" class="l-btn" :class="a.primary ? '' : 'l-btn--default'" @click="run(a.key)">{{ a.label }}</button>
        </view>
      </template>
    </template>

    <!-- 挂起（原因必填）、添加备注 -->
    <l-popup :show="!!sheet" :title="sheet ? t('ecom.order.' + sheet + 'Title') : ''" @update:show="sheet = ''">
      <view class="od__tip">{{ sheet ? t('ecom.order.' + sheet + 'Tip') : '' }}</view>
      <l-field :label="sheet === 'hold' ? t('ecom.order.holdReason') : t('ecom.order.noteContent')" required>
        <textarea v-model="text" class="l-textarea" fixed :maxlength="sheet === 'hold' ? 255 : 500" :placeholder="sheet ? t('ecom.order.' + sheet + 'Ph') : ''" placeholder-class="l-placeholder" />
      </l-field>
      <template #footer>
        <button class="l-btn od__sheet-btn" :disabled="!text.trim()" @click="submitSheet">{{ sheet === 'hold' ? t('ecom.order.holdOk') : t('common.save') }}</button>
      </template>
    </l-popup>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { EcomOrderLogAction, EcomOrderType, EcomPackageStatus } from '@web/constants/enums'
import { addOrderNote, auditOrder, confirmOrderShipment, getOrder, getOrderCheck, getOrderLogs, getOrderTracks, holdOrder, unholdOrder } from '@/api/ecom'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { hasPerm } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { price, qty, shortTime } from '@/utils/format'
import OrderMoney from './OrderMoney.vue'
import OrderPackage from './OrderPackage.vue'
import { alertBox, alertsOf, canAudit, canHold, canShipConfirm, canUnhold, confirmBox, copyText, dueOf, notifyChanged, previewImage, sumQty, tagTone } from '../ecom'

/**
 * 平台订单详情：状态与问题、商品、金额与利润、收件信息、包裹与轨迹、处理记录。
 * 手机上只做审核、挂起 / 取消挂起、备注、重新回传发货，出库、拆分、改地址等在电脑端处理
 */
const { t } = useI18n()
useTitle('ecom.order.detailTitle')
const dict = useDict('ecom_local_status', 'ecom_order_status', 'ecom_fulfillment', 'ecom_order_type')
const LOG_LIMIT = 4

let id = 0
const order = ref(null)
const failed = ref(false)
const logs = ref([])
const tracks = ref([])
const check = ref(null)
const allLogs = ref(false)

async function load() {
  failed.value = false
  try {
    const [o, l, tr, c] = await Promise.all([getOrder(id), getOrderLogs(id).catch(() => []), getOrderTracks(id).catch(() => []), getOrderCheck(id).catch(() => null)])
    order.value = o
    logs.value = l || []
    tracks.value = tr || []
    check.value = c
  } catch {
    // 错误已提示；已有内容时保留，首次加载失败显示重试
    failed.value = !order.value
  }
}

onLoad(async (q) => {
  id = Number(q.id)
  if (await ensureLogin()) load()
})
onPullDownRefresh(() => load().finally(() => uni.stopPullDownRefresh()))

const due = computed(() => dueOf(order.value))
const showType = computed(() => order.value.orderType && order.value.orderType !== EcomOrderType.PLATFORM)
const alerts = computed(() => {
  const list = alertsOf(order.value)
  if (check.value?.blacklistId) list.push({ key: 'blacklist', tone: 'danger', icon: 'user', title: t('ecom.order.blacklisted'), text: check.value.blacklistDesc || '-' })
  if (confirmFailed.value) list.push({ key: 'confirm', tone: 'danger', icon: 'circle-alert', title: t('ecom.order.confirmFailed'), text: t('ecom.order.confirmFailedTip') })
  return list
})

const items = computed(() =>
  (order.value.items || []).map((it) => ({
    ...it,
    priceText: `${order.value.currency || ''} ${price(it.price)}`.trim(),
    // 组合商品列出各组件，单品为映射的物料
    material:
      it.bundle === 1 && it.parts?.length
        ? it.parts.map((p) => `${p.materialName} × ${qty(p.unitQty)}`).join(', ')
        : it.materialId
          ? [it.materialCode, it.materialName, it.materialSpec].filter(Boolean).join(' ')
          : ''
  }))
)

const address = computed(() => {
  const o = order.value
  return [o.shipAddress, o.shipCity, o.shipState, o.shipPostcode, o.shipCountry].filter(Boolean).join(', ')
})
const receiverText = computed(() => [order.value.shipName, order.value.shipPhone, address.value].filter(Boolean).join('\n'))

/** 包裹与轨迹；已取消的包裹放在最后 */
const packages = computed(() => {
  const cancelled = (p) => (p.status === EcomPackageStatus.CANCELLED ? 1 : 0)
  return [...(order.value.packages || [])].sort((a, b) => cancelled(a) - cancelled(b)).map((pkg) => ({ pkg, events: tracks.value.find((x) => x.pkg?.id === pkg.id)?.events || [] }))
})
const shippedPackages = computed(() => (order.value.packages || []).filter((p) => p.status === EcomPackageStatus.SHIPPED))
const confirmFailed = computed(() => shippedPackages.value.some((p) => p.shipConfirm === 0))

const A = EcomOrderLogAction
const LOG_TONES = {
  success: [A.AUDIT, A.SHIP, A.SHIP_CONFIRM, A.UNHOLD],
  danger: [A.EXCEPTION, A.OUT_OF_STOCK, A.CANCEL, A.HOLD],
  warning: [A.NOTE, A.RETURN, A.REFUND, A.RESEND]
}
const logSteps = computed(() =>
  (allLogs.value ? logs.value : logs.value.slice(0, LOG_LIMIT)).map((l) => ({
    title: `${t('ecom.order.log.' + l.action)} · ${l.createByName || t('ecom.order.system')}`,
    time: shortTime(l.createTime),
    desc: l.content,
    tone: Object.keys(LOG_TONES).find((k) => LOG_TONES[k].includes(l.action))
  }))
)

// ---------------------------------------------------------------- 操作
const actions = computed(() => {
  const o = order.value
  const list = []
  if (canHold(o) && hasPerm('ecom:order:audit')) list.push({ key: 'hold', label: t('ecom.order.hold') })
  // 每个包裹都回传成功的不需要再回传；整单回传的结果只记在处理记录中，保留入口
  if (canShipConfirm(o) && hasPerm('ecom:order:ship') && !(shippedPackages.value.length && shippedPackages.value.every((p) => p.shipConfirm === 1))) {
    list.push({ key: 'confirm', label: t('ecom.order.reconfirm'), primary: confirmFailed.value })
  }
  if (canUnhold(o) && hasPerm('ecom:order:audit')) list.push({ key: 'unhold', label: t('ecom.order.unhold'), primary: true })
  if (canAudit(o) && hasPerm('ecom:order:audit')) list.push({ key: 'audit', label: t('ecom.order.audit'), primary: true })
  return list
})

async function changed() {
  notifyChanged('order')
  await load()
}

async function audit() {
  if (!(await confirmBox(t('ecom.order.auditTitle'), t('ecom.order.auditTip'), t('ecom.order.audit')))) return
  uni.showLoading({ title: t('common.processing'), mask: true })
  let result
  try {
    result = await auditOrder(id)
  } catch {
    return
  } finally {
    uni.hideLoading()
  }
  // 批量接口：没有通过的在结果中给出原因（库存不足、SKU 未匹配等），订单状态可能已改变
  const reason = Object.values(result || {})[0]
  if (reason) alertBox(t('ecom.order.auditFailed'), reason)
  else uni.showToast({ title: t('ecom.order.audited'), icon: 'none' })
  await changed()
}

async function run(key) {
  if (key === 'hold') return openSheet('hold')
  if (key === 'audit') return audit()
  if (key === 'unhold') {
    if (await confirmBox(t('ecom.order.unholdTitle'), t('ecom.order.unholdTip'), t('ecom.order.unholdOk'))) {
      await runAction(() => unholdOrder(id), { success: t('ecom.order.unheld'), then: changed })
    }
    return
  }
  if (await confirmBox(t('ecom.order.reconfirmTitle'), t('ecom.order.reconfirmTip', { no: order.value.trackingNo }), t('ecom.order.reconfirmOk'))) {
    const ok = await runAction(() => confirmOrderShipment(id), { success: t('ecom.order.reconfirmed'), then: changed })
    // 失败原因会记入包裹和处理记录
    if (!ok) load()
  }
}

const sheet = ref('')
const text = ref('')
function openSheet(type) {
  text.value = ''
  sheet.value = type
}
async function submitSheet() {
  const value = text.value.trim()
  if (!value) return
  const hold = sheet.value === 'hold'
  await runAction(() => (hold ? holdOrder(id, value) : addOrderNote(id, value)), {
    success: t(hold ? 'ecom.order.held' : 'common.saved'),
    then: () => {
      sheet.value = ''
      return changed()
    }
  })
}
</script>

<style lang="scss">
.od {
  &__retry {
    padding: 0 60rpx;
  }
  &__status {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    justify-content: space-between;
    gap: 4rpx 16rpx;
  }
  &__status-text {
    font-size: 44rpx;
    font-weight: 700;
    line-height: 1.3;
  }
  &__due {
    font-size: 26rpx;
    color: $l-text-3;
    &--danger {
      font-weight: 600;
      color: $l-danger;
    }
    &--warning {
      font-weight: 600;
      color: $l-warning;
    }
  }
  &__no {
    display: flex;
    align-items: center;
    min-height: 60rpx;
  }
  &__no-text {
    margin-right: 12rpx;
    font-size: 26rpx;
    color: $l-text-2;
    word-break: break-word;
  }
  &__tags {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx;
    margin-top: 8rpx;
  }
  &__alert {
    display: flex;
    margin-top: 20rpx;
    padding: 20rpx;
    border-radius: $l-radius-m;
    color: #b56200;
    background: $l-warning-soft;
    &--danger {
      color: #c62f34;
      background: $l-danger-soft;
    }
  }
  &__alert-main {
    flex: 1;
    min-width: 0;
    margin-left: 14rpx;
  }
  &__alert-title {
    font-size: 26rpx;
    font-weight: 600;
    line-height: 36rpx;
  }
  &__alert-text {
    margin-top: 4rpx;
    font-size: 24rpx;
    line-height: 36rpx;
    word-break: break-word;
  }
  &__item {
    display: flex;
    padding: 12rpx 0;
  }
  &__item-main {
    flex: 1;
    min-width: 0;
    margin-left: 20rpx;
  }
  &__item-name {
    font-size: 28rpx;
    line-height: 38rpx;
  }
  &__item-sub {
    margin-top: 4rpx;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__item-line {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    margin-top: 8rpx;
    font-size: 26rpx;
    color: $l-text-2;
  }
  &__item-qty {
    font-size: 32rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text;
  }
  &__copy {
    display: flex;
    align-items: center;
    height: 60rpx;
    margin: -10rpx 0;
    padding-left: 20rpx;
    color: $l-primary;
  }
  &__copy-text {
    margin-left: 8rpx;
    font-size: 26rpx;
  }
  &__receiver {
    font-size: 30rpx;
    font-weight: 600;
  }
  &__address {
    margin-top: 8rpx;
    font-size: 26rpx;
    line-height: 40rpx;
    color: $l-text-2;
    word-break: break-word;
  }
  &__quote {
    margin-top: 16rpx;
    padding: 16rpx 20rpx;
    border-radius: $l-radius-s;
    font-size: 26rpx;
    color: $l-text-2;
    background: $l-fill;
  }
  &__none {
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__package {
    padding: 28rpx 0;
    border-top: 1rpx solid $l-border;
    &:first-child {
      padding-top: 0;
      border-top: none;
    }
    &:last-child {
      padding-bottom: 0;
    }
  }
  &__more {
    height: 60rpx;
    font-size: 26rpx;
    line-height: 60rpx;
    text-align: center;
    color: $l-primary;
  }
  &__tip {
    font-size: 26rpx;
    line-height: 40rpx;
    color: $l-text-2;
  }
  &__sheet-btn {
    flex: 1;
  }
}
</style>
