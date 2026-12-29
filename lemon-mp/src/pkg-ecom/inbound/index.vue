<template>
  <view>
    <view class="l-sticky">
      <l-search v-model="keyword" :placeholder="t('ecom.inbound.searchPh')" scan @search="reload">
        <StoreFilter v-model="storeId" @change="reload" />
      </l-search>
      <l-chips v-model="status" :options="tabs" @change="paged.refresh()" />
    </view>

    <l-skeleton v-if="!paged.loaded" />
    <view v-for="r in rows" :key="r.id" class="l-item" @click="open(r.id)">
      <view class="l-item__head">
        <text class="l-item__title">{{ r.toWarehouseName || r.storeName }}</text>
        <l-tag :text="dictText(dict.ecom_inbound_status, r.status)" :color="tagTone(dict.ecom_inbound_status, r.status)" />
      </view>
      <view class="il__sub">{{ r.sub }}</view>

      <view v-if="r.when" class="il__when" :class="{ 'il__when--overdue': r.overdue }">
        <l-icon :name="r.overdue ? 'triangle-alert' : r.received ? 'package-check' : 'ship'" :size="34" :color="r.overdue ? '#c62f34' : r.received ? '#12a86b' : '#1677ff'" />
        <text class="il__when-text">{{ r.when }}</text>
        <text v-if="r.left" class="il__left">{{ r.left }}</text>
      </view>

      <view class="l-stats il__stats">
        <view class="l-stats__item">
          <view class="l-stats__value">{{ qty(r.totalQty) }}</view>
          <view class="l-stats__label">{{ t('ecom.inbound.totalQty') }}</view>
        </view>
        <view class="l-stats__item">
          <view class="l-stats__value">{{ qty(r.boxCount) }}</view>
          <view class="l-stats__label">{{ t('ecom.inbound.boxCount') }}</view>
        </view>
        <view v-if="r.cost" class="l-stats__item il__cost">
          <view class="l-stats__value">{{ r.cost }}</view>
          <view class="l-stats__label">{{ t('ecom.inbound.totalCost') }}</view>
        </view>
      </view>
    </view>

    <l-empty :failed="paged.failed" v-if="paged.loaded && !rows.length" icon="ship" :text="t(filtered ? 'ecom.inbound.emptyFiltered' : 'ecom.inbound.empty')">
      <button v-if="filtered" class="l-btn l-btn--ghost il__reset" @click="reset">{{ t('ecom.common.clearFilter') }}</button>
    </l-empty>
    <l-load-more v-else-if="rows.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from '@/locales'
import { InboundStatus } from '@web/constants/enums'
import { inboundStatusCounts, pageInbounds } from '@/api/ecom'
import { useTitle } from '@/composables/useTitle'
import { dictText, useDict } from '@/store/dict'
import { qty } from '@/utils/format'
import StoreFilter from '../components/StoreFilter.vue'
import { baseMoney, etaOf, inboundCost, tagTone } from '../ecom'
import { useStatusList } from '../useStatusList'

/** 头程货件列表：在途的突出预计到达与逾期 */
const { t } = useI18n()
useTitle('ecom.entry.inbound')
const dict = useDict('ecom_inbound_status')

const { status, keyword, storeId, tabs, filtered, paged, reload, reset, open } = useStatusList({
  kind: 'inbound',
  page: pageInbounds,
  countBy: inboundStatusCounts,
  statuses: () => dict.ecom_inbound_status,
  detailUrl: '/pkg-ecom/inbound/detail'
})

function whenOf(r) {
  if (r.status === InboundStatus.RECEIVED) return r.receiveDate ? t('ecom.inbound.receivedOn', { date: r.receiveDate }) : ''
  if (r.status === InboundStatus.SHIPPED) return r.etaDate ? t('ecom.inbound.eta', { date: r.etaDate }) : r.shipDate ? t('ecom.inbound.shippedOn', { date: r.shipDate }) : ''
  return ''
}
const rows = computed(() =>
  paged.list.map((r) => {
    const eta = etaOf(r)
    return {
      ...r,
      sub: [r.shipmentId || r.docNo, r.storeName, r.carrier].filter(Boolean).join(' · '),
      when: whenOf(r),
      left: eta?.text || '',
      overdue: !!eta?.overdue,
      received: r.status === InboundStatus.RECEIVED,
      cost: baseMoney(inboundCost(r), true)
    }
  })
)
</script>

<style lang="scss">
.il {
  &__sub {
    margin-top: 6rpx;
    font-size: 24rpx;
    color: $l-text-3;
    word-break: break-word;
  }
  &__when {
    display: flex;
    align-items: center;
    margin-top: 20rpx;
    padding: 16rpx 20rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    color: $l-text-2;
    background: $l-fill;
    &--overdue {
      color: #c62f34;
      background: $l-danger-soft;
    }
  }
  &__when-text {
    flex: 1;
    min-width: 0;
    margin: 0 14rpx;
  }
  &__left {
    flex-shrink: 0;
    font-weight: 600;
  }
  &__stats {
    margin-top: 24rpx;
  }
  &__cost {
    flex: 1.4;
  }
  &__reset {
    padding: 0 60rpx;
  }
}
</style>
