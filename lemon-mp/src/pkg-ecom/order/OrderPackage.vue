<template>
  <view class="op">
    <view class="op__head">
      <text class="op__no">{{ pkg.packageNo }}</text>
      <l-tag :text="dictText(dict.ecom_package_status, pkg.status)" :color="tagTone(dict.ecom_package_status, pkg.status)" />
    </view>
    <view v-if="pkg.trackingNo" class="op__tracking" @click="copyText(pkg.trackingNo)">
      <l-icon name="truck" :size="34" color="#566173" />
      <text class="op__tracking-no">{{ carrierLine }}</text>
      <l-icon name="copy" :size="30" color="#8893a5" />
    </view>
    <view class="op__desc">{{ desc }}</view>
    <view v-if="pkg.errorMsg && !shipped" class="op__fail">{{ pkg.errorMsg }}</view>
    <view v-if="pkg.shipConfirm === 0" class="op__fail">{{ t('ecom.order.confirmFailed') }}{{ pkg.shipConfirmMsg ? t('ecom.common.colon') + pkg.shipConfirmMsg : '' }}</view>
    <view v-else-if="pkg.shipConfirm === 1" class="op__ok">{{ t('ecom.order.confirmed') }}</view>

    <template v-if="shipped">
      <view class="op__status">
        <l-tag :text="dictText(dict.ecom_track_status, trackStatus)" :color="tagTone(dict.ecom_track_status, trackStatus)" />
        <l-tag v-if="pkg.trackAlert" :text="dictText(dict.ecom_track_alert, pkg.trackAlert)" :color="tagTone(dict.ecom_track_alert, pkg.trackAlert)" />
      </view>
      <l-steps v-if="steps.length" :items="steps" />
      <view v-else class="op__desc">{{ t('ecom.order.noTrack') }}</view>
      <view v-if="events.length > LIMIT" class="op__more" @click="expanded = !expanded">{{ expanded ? t('common.collapse') : t('ecom.order.allTracks', { n: events.length }) }}</view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/locales'
import { EcomPackageStatus, EcomTrackStatus } from '@web/constants/enums'
import { dictText, useDict } from '@/store/dict'
import { qty, shortTime } from '@/utils/format'
import { copyText, tagTone } from '../ecom'

/** 订单的一个包裹：运单号（点击复制）、回传平台的结果、物流轨迹（新的在前，先显示最近几条） */
const props = defineProps({ pkg: { type: Object, required: true }, events: { type: Array, default: () => [] } })
const { t } = useI18n()
const dict = useDict('ecom_package_status', 'ecom_track_status', 'ecom_track_alert')
const LIMIT = 2
const expanded = ref(false)

const shipped = computed(() => props.pkg.status === EcomPackageStatus.SHIPPED)
const trackStatus = computed(() => props.pkg.trackStatus || EcomTrackStatus.NOT_FOUND)
const carrierLine = computed(() => [props.pkg.carrierName, props.pkg.trackingNo].filter(Boolean).join(' '))
const desc = computed(() => {
  const p = props.pkg
  return [
    p.warehouseName,
    p.channelName,
    p.totalQty != null ? t('ecom.order.pieces', { n: qty(p.totalQty) }) : '',
    p.weight != null ? `${qty(p.weight)} kg` : '',
    p.shipTime ? t('ecom.order.shippedAt', { time: shortTime(p.shipTime) }) : ''
  ]
    .filter(Boolean)
    .join(' · ')
})
const TONES = { [EcomTrackStatus.EXCEPTION]: 'danger', [EcomTrackStatus.RETURNED]: 'danger', [EcomTrackStatus.DELIVERED]: 'success' }
const steps = computed(() =>
  (expanded.value ? props.events : props.events.slice(0, LIMIT)).map((e, i) => ({
    title: dictText(dict.ecom_track_status, e.status) || '-',
    time: e.eventTime ? shortTime(e.eventTime) : e.timeText || '',
    desc: [e.location, e.description].filter(Boolean).join(' · '),
    tone: TONES[e.status] || (i === 0 ? 'primary' : undefined)
  }))
)
</script>

<style lang="scss">
.op {
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
  }
  &__no {
    font-size: 28rpx;
    font-weight: 600;
    color: $l-text;
  }
  &__tracking {
    display: flex;
    align-items: center;
    min-height: 72rpx;
    margin-top: 16rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__tracking-no {
    flex: 1;
    min-width: 0;
    margin: 0 16rpx;
    font-size: 26rpx;
    color: $l-text;
    word-break: break-word;
  }
  &__desc {
    margin-top: 12rpx;
    font-size: 24rpx;
    line-height: 36rpx;
    color: $l-text-3;
  }
  &__fail,
  &__ok {
    margin-top: 12rpx;
    font-size: 24rpx;
    line-height: 36rpx;
    color: #c62f34;
    word-break: break-word;
  }
  &__ok {
    color: #0b7d4f;
  }
  &__status {
    display: flex;
    gap: 12rpx;
    margin: 20rpx 0;
  }
  &__more {
    padding: 8rpx 0 12rpx;
    font-size: 26rpx;
    text-align: center;
    color: $l-primary;
  }
}
</style>
