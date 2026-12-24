<template>
  <view>
    <l-skeleton v-if="!loaded" />
    <block v-else-if="draft">
      <view class="dd-hero">
        <view class="dd-hero__tags">
          <l-tag :text="t(`trade.kind.${kind}`)" :color="isIn ? 'purple' : 'primary'" />
          <l-tag :text="docId ? t('trade.save.posted') : t('trade.draft.reviewing')" :color="docId ? 'success' : 'warning'" />
        </view>
        <view class="dd-hero__partner">{{ draft.partnerName }}</view>
        <view class="dd-hero__amount">¥{{ money(draft.totalAmount) }}</view>
        <view class="dd-hero__label">{{ docId ? t('trade.draft.postedTip', { kind: t(`trade.kind.${kind}`) }) : t('trade.draft.totalAmount') }}</view>
      </view>

      <view class="dd-card">
        <view class="dd-card__title">{{ t('trade.draft.items', { n: (draft.items || []).length }) }}</view>
        <view v-for="(r, i) in draft.items" :key="r.id || i" class="dd-line">
          <view class="dd-line__head">
            <view class="dd-line__name"><text v-if="r.gift === 1" class="dd-line__gift">{{ t('wms.sale.gift') }}</text>{{ r.materialName }}</view>
            <text class="dd-line__amount">{{ money(lineAmount(r)) }}</text>
          </view>
          <view class="dd-line__row">
            <text class="dd-line__sub">{{ itemSub(r) }}</text>
            <text class="dd-line__qty">{{ t('trade.draft.qtyPrice', { qty: qty(r.qty), unit: r.unit || '', price: r.price == null ? '-' : price(r.price) }) }}{{ r.unitName ? ` (${r.unitName})` : '' }}</text>
          </view>
          <view v-if="itemStock(r)" class="dd-line__sub">{{ itemStock(r) }}</view>
        </view>
      </view>

      <view class="dd-card">
        <l-cell :label="t('trade.draft.docNo')" :value="draft.docNo" />
        <l-cell :label="t('wms.common.warehouse')" :value="draft.warehouseName" />
        <l-cell :label="t('trade.draft.bizDate')" :value="draft.bizDate" />
        <l-cell v-if="draft.orderNo" :label="t('trade.draft.orderNo')" :value="draft.orderNo" />
        <l-cell v-if="draft.invoiceKind" :label="t('wms.sale.invoiceKind')" :value="dictText(dict.scm_invoice_kind, draft.invoiceKind)" />
        <l-cell v-if="Number(draft.wholeDiscount)" :label="t('wms.sale.wholeDiscount')" :value="money(draft.wholeDiscount)" />
        <l-cell v-if="Number(draft.freight)" :label="t('wms.sale.freight')" :value="money(draft.freight)" />
        <l-cell :label="t('trade.draft.createBy')" :value="draft.createByName" />
        <l-cell v-if="draft.remark" :label="t('common.remark')" :value="draft.remark" />
      </view>

      <view class="l-footer-space" />
      <view v-if="docId" class="l-footer">
        <button class="l-btn l-btn--default" @click="back">{{ t('trade.draft.back') }}</button>
        <button class="l-btn" @click="print">{{ t('trade.print.print') }}</button>
      </view>
      <view v-else-if="canDelete || canPost" class="l-footer">
        <button v-if="canDelete" class="l-btn l-btn--danger" :class="{ 'dd-delete': canPost }" @click="remove">{{ t('common.delete') }}</button>
        <button v-if="canPost" class="l-btn" @click="post">{{ t('trade.draft.post') }}</button>
      </view>
    </block>
    <l-empty v-else icon="files" :text="t('trade.draft.gone')">
      <button class="l-btn l-btn--ghost dd-back" @click="back">{{ t('trade.draft.back') }}</button>
    </l-empty>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { deleteTradeDraft, getTradeDraft, postTradeDraft } from '@/api/trade'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { hasPerm } from '@/store/user'
import { money, price, qty } from '@/utils/format'
import { canPrint, printTradeDoc } from '../print'

/**
 * 草稿详情：表头和明细（单价为含税、基本单位，审核后以出入库单为准）；
 * 审核记账（scm:{kind}:post）：出入库、生成应收应付，成功后停在本页，可打印 / 分享 PDF；删除（scm:{kind}:add）
 */
const { t } = useI18n()
useTitle('trade.draft.title')
const dict = useDict('scm_invoice_kind')
const kind = ref('salesOut')
const id = ref(null)
const draft = ref(null)
const loaded = ref(false)
/** 审核后生成的出入库单 ID：草稿已删除，页面改为显示已审核和打印 */
const docId = ref(null)
const isIn = computed(() => kind.value === 'purchaseIn')

const canPost = computed(() => hasPerm(`scm:${kind.value}:post`))
const canDelete = computed(() => hasPerm(`scm:${kind.value}:add`))
const itemSub = (r) => [r.materialCode, r.spec].filter(Boolean).join(' · ')
const itemStock = (r) => [r.locationCode, r.batchNo, r.serialNos].filter(Boolean).join(' · ')
const lineAmount = (r) => (r.gift === 1 ? 0 : Math.round((Number(r.qty) || 0) * (Number(r.price) || 0) * 100) / 100)

onLoad(async (q) => {
  kind.value = q.kind === 'purchaseIn' ? 'purchaseIn' : 'salesOut'
  id.value = Number(q.id)
  try {
    draft.value = await getTradeDraft(kind.value, id.value)
  } catch {
    // 错误已由 request 提示，页面显示空状态
  } finally {
    loaded.value = true
  }
})

const back = () => uni.navigateBack()
const print = () => printTradeDoc(kind.value, docId.value)

async function post() {
  let newId = null
  const ok = await runAction(
    async () => {
      newId = await postTradeDraft(kind.value, id.value)
    },
    { confirm: t('trade.draft.postConfirm', { no: draft.value.docNo }), success: t('trade.save.posted') }
  )
  if (!ok) return
  // 审核后草稿已删除：可以打印的停在本页，否则返回列表（列表 onShow 刷新）
  if (newId && canPrint(kind.value)) docId.value = newId
  else setTimeout(back, 800)
}

async function remove() {
  const ok = await runAction(() => deleteTradeDraft(kind.value, id.value), { confirm: t('trade.draft.deleteConfirm', { no: draft.value.docNo }) })
  if (ok) setTimeout(back, 800)
}
</script>

<style lang="scss">
.dd-hero {
  margin: 20rpx 24rpx;
  padding: 28rpx;
  background: #fff;
  border-radius: $l-radius;
  box-shadow: $l-shadow;
  &__tags {
    display: flex;
    gap: 12rpx;
  }
  &__partner {
    margin-top: 20rpx;
    font-size: 30rpx;
    font-weight: 600;
    word-break: break-word;
  }
  &__amount {
    margin-top: 8rpx;
    font-size: 60rpx;
    font-weight: 600;
    line-height: 72rpx;
    font-family: $l-num;
  }
  &__label {
    margin-top: 4rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
}
.dd-card {
  margin: 20rpx 24rpx;
  padding: 16rpx 28rpx;
  background: #fff;
  border-radius: $l-radius;
  box-shadow: $l-shadow;
  &__title {
    padding: 8rpx 0 16rpx;
    font-size: 28rpx;
    font-weight: 600;
  }
}
.dd-line {
  padding: 20rpx 0;
  border-top: 1rpx solid $l-border;
  &__head,
  &__row {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 20rpx;
  }
  &__name {
    flex: 1;
    min-width: 0;
    font-size: 28rpx;
    font-weight: 500;
    word-break: break-word;
  }
  &__gift {
    margin-right: 8rpx;
    padding: 2rpx 12rpx;
    border-radius: $l-radius-s;
    font-size: 22rpx;
    color: #0b7d4f;
    background: $l-success-soft;
  }
  &__amount {
    flex-shrink: 0;
    font-size: 30rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__sub {
    flex: 1;
    min-width: 0;
    margin-top: 4rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__qty {
    flex-shrink: 0;
    max-width: 60%;
    margin-top: 4rpx;
    font-size: 24rpx;
    text-align: right;
    color: $l-text-2;
  }
}
/* 删除是次要操作：比审核窄 */
.l-footer .dd-delete {
  flex: 0.45;
}
.dd-back {
  min-width: 280rpx;
}
</style>
