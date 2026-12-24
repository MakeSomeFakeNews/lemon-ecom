<template>
  <view>
    <l-skeleton v-if="!doc && !failed" />
    <l-empty v-if="failed" icon="circle-alert" :text="t('ecom.common.loadFailed')">
      <button class="l-btn l-btn--ghost rd__retry" @click="load">{{ t('ecom.data.retry') }}</button>
    </l-empty>
    <template v-if="doc">
      <l-card>
        <view class="rd__head">
          <text class="rd__label">{{ t('ecom.return.refundAmount') }}</text>
          <l-tag :text="dictText(dict.ecom_return_status, doc.status)" :color="tagTone(dict.ecom_return_status, doc.status)" />
        </view>
        <view class="rd__amount">{{ amount }}</view>
        <view class="rd__tags">
          <l-tag :text="dictText(dict.ecom_return_type, doc.returnType)" :color="tagTone(dict.ecom_return_type, doc.returnType)" />
          <l-tag v-if="doc.reason" :text="dictText(dict.ecom_return_reason, doc.reason)" />
        </view>
        <view class="rd__steps"><l-steps :items="steps" /></view>
      </l-card>

      <l-card :title="t('ecom.return.items')">
        <view v-if="!(doc.items || []).length" class="rd__none">{{ t('ecom.return.noItems') }}</view>
        <view v-for="it in doc.items || []" :key="it.id" class="rd__item">
          <view class="rd__item-main">
            <view class="rd__item-name">{{ it.title || it.materialName || it.sellerSku }}</view>
            <view class="rd__item-sub">{{ [it.sellerSku, it.materialName].filter(Boolean).join(' · ') }}</view>
            <view v-if="it.packageNo" class="rd__item-sub">{{ it.packageNo }}</view>
          </view>
          <view class="rd__item-right">
            <view class="rd__item-qty">× {{ qty(it.qty) }}</view>
            <view class="rd__item-sub">{{ fcMoney(doc.currency, it.refundAmount) }}</view>
          </view>
        </view>
      </l-card>

      <l-card :title="t('ecom.return.info')">
        <l-cell :label="t('ecom.return.order')" :arrow="canOpenOrder" @click="openOrder">{{ doc.platformOrderNo || '-' }}</l-cell>
        <l-cell :label="t('ecom.common.store')" :value="doc.storeName" />
        <l-cell :label="t('ecom.return.buyer')" :value="doc.buyerName" />
        <l-cell v-if="isReturn" :label="t('ecom.return.warehouse')" :value="doc.warehouseName" />
        <l-cell v-if="isReturn" :label="t('ecom.return.tradeDoc')" :value="doc.tradeDocNos || doc.tradeDocNo" />
        <l-cell :label="t('ecom.inbound.docNo')" :value="doc.docNo" />
        <l-cell v-if="doc.remark" :label="t('common.remark')" :value="doc.remark" />
      </l-card>

      <template v-if="canReceive || canPay">
        <view class="l-footer-space" />
        <view class="l-footer">
          <button v-if="canReceive" class="l-btn" @click="sheet = true">{{ t('ecom.return.receive') }}</button>
          <button v-if="canPay" class="l-btn" @click="refund">{{ t('ecom.return.refund') }}</button>
        </view>
      </template>
      <DateSheet
        v-model:show="sheet"
        :title="t('ecom.return.receiveTitle')"
        :content="receiveTip"
        :label="t('ecom.return.receiveDate')"
        :confirm-text="t('ecom.return.receive')"
        @confirm="receive"
      />
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { EcomReturnStatus, ReturnType } from '@web/constants/enums'
import { getReturn, receiveReturn, refundReturn } from '@/api/ecom'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { hasPerm } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { qty, shortTime } from '@/utils/format'
import DateSheet from '../components/DateSheet.vue'
import { canReceiveReturn, canRefund, confirmBox, fcMoney, notifyChanged, sumQty, tagTone } from '../ecom'

/** 退货退款详情：退货退款为 登记 → 退货入库 → 退款，仅退款为 登记 → 退款。登记、关闭、删除在电脑端处理 */
const { t } = useI18n()
useTitle('ecom.return.detailTitle')
const dict = useDict('ecom_return_status', 'ecom_return_type', 'ecom_return_reason')
const S = EcomReturnStatus

let id = 0
const doc = ref(null)
const failed = ref(false)
const sheet = ref(false)

async function load() {
  failed.value = false
  try {
    doc.value = await getReturn(id)
  } catch {
    failed.value = !doc.value
  }
}
onLoad(async (q) => {
  id = Number(q.id)
  if (await ensureLogin()) load()
})
onPullDownRefresh(() => load().finally(() => uni.stopPullDownRefresh()))

const amount = computed(() => fcMoney(doc.value.currency, doc.value.refundAmount))
const isReturn = computed(() => doc.value.returnType === ReturnType.RETURN_REFUND)
const canReceive = computed(() => canReceiveReturn(doc.value) && hasPerm('ecom:return:receive'))
const canPay = computed(() => canRefund(doc.value) && hasPerm('ecom:return:refund'))
const canOpenOrder = computed(() => !!doc.value.orderId && hasPerm('ecom:order:list'))
const receiveTip = computed(() => t('ecom.return.receiveTip', { qty: sumQty(doc.value.items), warehouse: doc.value.warehouseName || '-' }))

const steps = computed(() => {
  const d = doc.value
  const list = [{ title: t('ecom.return.step.created'), time: shortTime(d.createTime), tone: 'success' }]
  if (d.status === S.CLOSED) return [...list, { title: t('ecom.return.step.closed'), time: '', tone: 'danger' }]
  const received = d.status === S.RECEIVED || d.status === S.REFUNDED
  if (isReturn.value) {
    list.push({ title: t(received ? 'ecom.return.step.received' : 'ecom.return.step.toReceive'), time: '', desc: d.tradeDocNo || '', tone: received ? 'success' : 'primary' })
  }
  const refunded = d.status === S.REFUNDED
  list.push({ title: t(refunded ? 'ecom.return.step.refunded' : 'ecom.return.step.toRefund'), time: shortTime(d.refundTime), tone: refunded ? 'success' : canRefund(d) ? 'primary' : undefined })
  return list
})

function openOrder() {
  if (canOpenOrder.value) uni.navigateTo({ url: `/pkg-ecom/order/detail?id=${doc.value.orderId}` })
}

function changed() {
  sheet.value = false
  notifyChanged('return')
  notifyChanged('order')
  return load()
}
async function receive(date) {
  await runAction(() => receiveReturn(id, date), { success: t('ecom.return.received'), then: changed })
}
async function refund() {
  if (!(await confirmBox(t('ecom.return.refundTitle'), t('ecom.return.refundTip', { amount: amount.value }), t('ecom.return.refundOk')))) return
  await runAction(() => refundReturn(id), { success: t('ecom.return.refunded'), then: changed })
}
</script>

<style lang="scss">
.rd {
  &__retry {
    padding: 0 60rpx;
  }
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
  }
  &__label {
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__amount {
    font-size: 56rpx;
    font-weight: 700;
    line-height: 1.3;
    font-family: $l-num;
  }
  &__tags {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx;
    margin-top: 12rpx;
  }
  &__steps {
    margin: 32rpx 0 -32rpx;
  }
  &__none {
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__item {
    display: flex;
    justify-content: space-between;
    gap: 20rpx;
    padding: 12rpx 0;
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
}
</style>
