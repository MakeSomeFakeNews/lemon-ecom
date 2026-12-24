<template>
  <view>
    <l-skeleton v-if="!doc && !failed" />
    <l-empty v-if="failed" icon="circle-alert" :text="t('ecom.common.loadFailed')">
      <button class="l-btn l-btn--ghost id__retry" @click="load">{{ t('ecom.data.retry') }}</button>
    </l-empty>
    <template v-if="doc">
      <l-card>
        <view class="id__head">
          <view class="id__headline" :class="{ 'id__headline--overdue': headline.overdue }">{{ headline.title }}</view>
          <l-tag :text="dictText(dict.ecom_inbound_status, doc.status)" :color="tagTone(dict.ecom_inbound_status, doc.status)" />
        </view>
        <view v-if="headline.sub" class="id__sub">{{ headline.sub }}</view>
        <view class="id__route">
          <text class="id__place">{{ doc.fromWarehouseName || '-' }}</text>
          <l-icon name="chevron-right" :size="32" color="#8893a5" />
          <text class="id__place id__place--to">{{ doc.toWarehouseName || '-' }}</text>
        </view>
        <view class="id__steps"><l-steps :items="steps" /></view>
      </l-card>

      <l-card>
        <view class="l-stats">
          <view v-for="s in stats" :key="s.key" class="l-stats__item">
            <view class="l-stats__value">{{ s.value }}</view>
            <view class="l-stats__label">{{ s.label }}</view>
          </view>
        </view>
      </l-card>

      <l-card v-if="cost !== null" :title="t('ecom.inbound.costTitle')">
        <view class="l-stats">
          <view class="l-stats__item">
            <view class="l-stats__value">{{ baseMoney(cost) }}</view>
            <view class="l-stats__label">{{ t('ecom.inbound.totalCost') }}</view>
          </view>
          <view class="l-stats__item">
            <view class="l-stats__value">¥{{ price(unitCost.value) }}</view>
            <view class="l-stats__label">{{ t(unitCost.est ? 'ecom.inbound.unitCostEst' : 'ecom.inbound.unitCost') }}</view>
          </view>
        </view>
        <view class="id__fees">
          <l-cell :label="t('ecom.inbound.freight')" :value="baseMoney(doc.freight)" />
          <l-cell :label="t('ecom.inbound.duty')" :value="baseMoney(doc.duty)" />
          <l-cell :label="t('ecom.inbound.otherCost')" :value="baseMoney(doc.otherCost)" />
          <l-cell v-if="Number(doc.importVat)" :label="t('ecom.inbound.importVat')" :value="baseMoney(doc.importVat)" />
        </view>
      </l-card>

      <l-card :title="t('ecom.inbound.items')">
        <template #extra>{{ t('ecom.inbound.itemCount', { n: (doc.items || []).length }) }}</template>
        <view v-for="it in items" :key="it.id" class="id__item">
          <view class="id__item-main">
            <view class="id__item-name">{{ it.materialName || it.title || it.sellerSku }}</view>
            <view class="id__item-sub">{{ it.sub }}</view>
            <view v-if="it.unitText" class="id__item-sub">{{ it.unitText }}</view>
          </view>
          <view class="id__item-right">
            <view class="id__item-qty">{{ qty(it.qty) }}<text class="id__item-unit">{{ it.unit || '' }}</text></view>
            <view v-if="it.receivedText" class="id__item-sub" :class="{ 'id__short': it.short }">{{ it.receivedText }}</view>
          </view>
        </view>
        <view v-if="(doc.items || []).length > ITEM_LIMIT" class="id__more" @click="allItems = !allItems">{{ allItems ? t('common.collapse') : t('common.expand', { n: doc.items.length }) }}</view>
      </l-card>

      <l-card :title="t('ecom.inbound.logistics')">
        <view v-if="doc.trackingNo" class="id__tracking" @click="copyText(doc.trackingNo)">
          <l-icon name="truck" :size="34" color="#566173" />
          <text class="id__tracking-no">{{ [doc.carrier, doc.trackingNo].filter(Boolean).join(' ') }}</text>
          <l-icon name="copy" :size="30" color="#8893a5" />
        </view>
        <l-cell :label="t('ecom.inbound.shipmentId')" :value="doc.shipmentId" />
        <l-cell :label="t('ecom.inbound.docNo')" :value="doc.docNo" />
        <l-cell :label="t('ecom.common.store')" :value="doc.storeName" />
        <l-cell :label="t('ecom.order.channel')" :value="doc.channelName" />
        <l-cell :label="t('ecom.inbound.transferDoc')" :value="doc.transferDocNo" />
        <l-cell :label="t('ecom.inbound.createBy')" :value="doc.createByName" />
        <l-cell v-if="doc.remark" :label="t('common.remark')" :value="doc.remark" />
      </l-card>

      <template v-if="receivable">
        <view class="l-footer-space" />
        <view class="l-footer"><button class="l-btn" @click="sheet = true">{{ t('ecom.inbound.receive') }}</button></view>
      </template>
      <DateSheet
        v-model:show="sheet"
        :title="t('ecom.inbound.receiveTitle')"
        :content="receiveTip"
        :label="t('ecom.inbound.receiveDate')"
        :confirm-text="t('ecom.inbound.receiveOk')"
        :min="doc.shipDate"
        @confirm="receive"
      />
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { InboundStatus } from '@web/constants/enums'
import { getInbound, receiveInbound } from '@/api/ecom'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { hasPerm } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { price, qty } from '@/utils/format'
import DateSheet from '../components/DateSheet.vue'
import { baseMoney, canReceiveInbound, copyText, dayDiff, etaOf, inboundCost, isBlank, notifyChanged, tagTone } from '../ecom'

/** 头程货件详情：进度与预计到达、箱数重量体积、费用与单件头程成本、明细；已发运的可签收。提交发运、补录费用等在电脑端处理 */
const { t } = useI18n()
useTitle('ecom.inbound.detailTitle')
const dict = useDict('ecom_inbound_status')
const ITEM_LIMIT = 5
const S = InboundStatus

let id = 0
const doc = ref(null)
const failed = ref(false)
const allItems = ref(false)
const sheet = ref(false)

async function load() {
  failed.value = false
  try {
    doc.value = await getInbound(id)
  } catch {
    failed.value = !doc.value
  }
}
onLoad(async (q) => {
  id = Number(q.id)
  if (await ensureLogin()) load()
})
onPullDownRefresh(() => load().finally(() => uni.stopPullDownRefresh()))

const headline = computed(() => {
  const d = doc.value
  const eta = etaOf(d)
  if (eta) return { title: eta.text, overdue: eta.overdue, sub: t('ecom.inbound.eta', { date: d.etaDate }) }
  const transit = d.status === S.RECEIVED && d.shipDate && d.receiveDate ? t('ecom.inbound.transitDays', { n: dayDiff(d.shipDate, d.receiveDate) }) : ''
  return { title: t('ecom.inbound.headline.' + d.status), overdue: false, sub: transit }
})

/** 创建 → 发运 → 预计到达 → 签收；没到的步骤为灰色 */
const steps = computed(() => {
  const d = doc.value
  const gone = d.status === S.SHIPPED || d.status === S.RECEIVED
  const list = [{ title: t(d.status === S.APPROVING ? 'ecom.inbound.step.approving' : 'ecom.inbound.step.created'), time: (d.createTime || '').slice(0, 10), tone: gone ? 'success' : 'primary' }]
  if (d.status === S.CANCELLED) return [...list.map((x) => ({ ...x, tone: undefined })), { title: t('ecom.inbound.step.cancelled'), time: '', tone: 'danger' }]
  list.push({ title: t(gone ? 'ecom.inbound.step.shipped' : 'ecom.inbound.step.planShip'), time: d.shipDate || '', tone: gone ? 'success' : undefined })
  if (d.status !== S.RECEIVED) {
    list.push({ title: t('ecom.inbound.step.transit'), time: d.etaDate || '', tone: gone ? (etaOf(d)?.overdue ? 'danger' : 'primary') : undefined })
  }
  list.push({ title: t(d.status === S.RECEIVED ? 'ecom.inbound.step.received' : 'ecom.inbound.step.toReceive'), time: d.receiveDate || '', tone: d.status === S.RECEIVED ? 'success' : undefined })
  return list
})

const stats = computed(() => {
  const d = doc.value
  return [
    { key: 'totalQty', value: qty(d.totalQty) },
    { key: 'boxCount', value: qty(d.boxCount) },
    { key: 'weight', value: qty(d.weight) },
    { key: 'volume', value: qty(d.volume) }
  ].map((s) => ({ ...s, label: t('ecom.inbound.' + s.key) }))
})

const cost = computed(() => inboundCost(doc.value))
/** 单件头程成本：总费用 ÷ 总数量；发运前费用还会变化，标为预估 */
const unitCost = computed(() => {
  const n = Number(doc.value.totalQty)
  return { value: n > 0 ? cost.value / n : 0, est: doc.value.status === S.DRAFT || doc.value.status === S.APPROVING }
})

const items = computed(() => {
  const received = doc.value.status === S.RECEIVED
  const list = doc.value.items || []
  return (allItems.value ? list : list.slice(0, ITEM_LIMIT)).map((it) => ({
    ...it,
    sub: [it.sellerSku, it.materialSpec].filter(Boolean).join(' · '),
    unitText: isBlank(it.unitLanded) ? '' : t('ecom.inbound.unitLanded', { price: price(it.unitLanded) }),
    receivedText: received && !isBlank(it.receivedQty) ? t('ecom.inbound.receivedQty', { n: qty(it.receivedQty) }) : '',
    short: Number(it.receivedQty) < Number(it.qty)
  }))
})

const receivable = computed(() => canReceiveInbound(doc.value) && hasPerm('ecom:inbound:receive'))
const receiveTip = computed(() => t('ecom.inbound.receiveTip', { qty: qty(doc.value.totalQty), warehouse: doc.value.toWarehouseName || '-' }))

async function receive(date) {
  await runAction(() => receiveInbound(id, date), {
    success: t('ecom.inbound.received'),
    then: () => {
      sheet.value = false
      notifyChanged('inbound')
      return load()
    }
  })
}
</script>

<style lang="scss">
.id {
  &__retry {
    padding: 0 60rpx;
  }
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
  }
  &__headline {
    flex: 1;
    min-width: 0;
    font-size: 44rpx;
    font-weight: 700;
    line-height: 1.3;
    &--overdue {
      color: $l-danger;
    }
  }
  &__sub {
    margin-top: 4rpx;
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__route {
    display: flex;
    align-items: center;
    gap: 12rpx;
    margin-top: 24rpx;
    padding: 20rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__place {
    flex: 1;
    min-width: 0;
    font-size: 26rpx;
    line-height: 36rpx;
    &--to {
      font-weight: 600;
    }
  }
  &__steps {
    margin: 28rpx 0 -32rpx;
  }
  &__fees {
    margin-top: 16rpx;
    padding-top: 8rpx;
    border-top: 1rpx solid $l-border;
  }
  &__item {
    display: flex;
    justify-content: space-between;
    gap: 20rpx;
    padding: 18rpx 0;
    border-bottom: 1rpx solid $l-border;
    &:last-child {
      border-bottom: none;
    }
  }
  &__item-main {
    flex: 1;
    min-width: 0;
  }
  &__item-name {
    font-size: 28rpx;
    line-height: 40rpx;
  }
  &__item-sub {
    margin-top: 2rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__item-right {
    flex-shrink: 0;
    text-align: right;
  }
  &__item-qty {
    font-size: 32rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__item-unit {
    margin-left: 4rpx;
    font-size: 22rpx;
    font-weight: 400;
    color: $l-text-3;
  }
  &__short {
    color: $l-danger;
  }
  &__more {
    height: 60rpx;
    font-size: 26rpx;
    line-height: 60rpx;
    text-align: center;
    color: $l-primary;
  }
  &__tracking {
    display: flex;
    align-items: center;
    min-height: 72rpx;
    margin-bottom: 12rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__tracking-no {
    flex: 1;
    min-width: 0;
    margin: 0 16rpx;
    font-size: 26rpx;
    word-break: break-word;
  }
}
</style>
