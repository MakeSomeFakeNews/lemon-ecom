<template>
  <view>
    <view class="l-sticky">
      <l-search v-model="keyword" :placeholder="t('ecom.return.searchPh')" scan @search="reload">
        <StoreFilter v-model="storeId" @change="reload" />
      </l-search>
      <l-chips v-model="status" :options="tabs" @change="paged.refresh()" />
    </view>

    <l-skeleton v-if="!paged.loaded" />
    <view v-for="r in rows" :key="r.id" class="l-item" @click="open(r.id)">
      <view class="l-item__head">
        <text class="rl__amount">{{ r.amount }}</text>
        <l-tag :text="dictText(dict.ecom_return_status, r.status)" :color="tagTone(dict.ecom_return_status, r.status)" />
      </view>
      <view class="rl__tags">
        <l-tag :text="dictText(dict.ecom_return_type, r.returnType)" :color="tagTone(dict.ecom_return_type, r.returnType)" />
        <l-tag v-if="r.reason" :text="dictText(dict.ecom_return_reason, r.reason)" />
      </view>
      <view class="l-item__desc">{{ r.order }}</view>
      <view v-if="r.next" class="rl__next"><l-icon name="circle-alert" :size="30" color="#b56200" /><text class="rl__next-text">{{ r.next }}</text></view>
      <view class="l-item__foot">
        <text class="rl__store">{{ r.storeName }}</text>
        <text>{{ shortTime(r.createTime) }}</text>
      </view>
    </view>

    <l-empty :failed="paged.failed" v-if="paged.loaded && !rows.length" icon="undo-2" :text="t(filtered ? 'ecom.return.emptyFiltered' : 'ecom.return.empty')">
      <button v-if="filtered" class="l-btn l-btn--ghost rl__reset" @click="reset">{{ t('ecom.common.clearFilter') }}</button>
    </l-empty>
    <l-load-more v-else-if="rows.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from '@/locales'
import { pageReturns, returnStatusCounts } from '@/api/ecom'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { shortTime } from '@/utils/format'
import StoreFilter from '../components/StoreFilter.vue'
import { canReceiveReturn, canRefund, fcMoney, tagTone } from '../ecom'
import { useStatusList } from '../useStatusList'

/** 退货退款列表：突出退款金额与下一步（等待收货 / 等待退款） */
const { t } = useI18n()
useTitle('ecom.entry.return')
const dict = useDict('ecom_return_status', 'ecom_return_type', 'ecom_return_reason')

const { status, keyword, storeId, tabs, filtered, paged, reload, reset, open } = useStatusList({
  kind: 'return',
  page: pageReturns,
  countBy: returnStatusCounts,
  statuses: () => dict.ecom_return_status,
  detailUrl: '/pkg-ecom/return/detail'
})

const rows = computed(() =>
  paged.list.map((r) => ({
    ...r,
    amount: fcMoney(r.currency, r.refundAmount),
    order: [r.platformOrderNo, r.buyerName].filter(Boolean).join(' · '),
    next: canReceiveReturn(r) ? t('ecom.return.waitReceive') : canRefund(r) ? t('ecom.return.waitRefund') : ''
  }))
)
</script>

<style lang="scss">
.rl {
  &__amount {
    font-size: 36rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__tags {
    display: flex;
    flex-wrap: wrap;
    gap: 12rpx;
    margin-top: 12rpx;
  }
  &__next {
    display: flex;
    align-items: center;
    margin-top: 12rpx;
    font-size: 26rpx;
    color: #b56200;
  }
  &__next-text {
    margin-left: 10rpx;
  }
  &__store {
    flex: 1;
    min-width: 0;
    margin-right: 16rpx;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__reset {
    padding: 0 60rpx;
  }
}
</style>
