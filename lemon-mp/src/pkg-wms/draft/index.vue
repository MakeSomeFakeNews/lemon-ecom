<template>
  <view>
    <view class="l-sticky">
      <l-segmented v-if="kinds.length > 1" v-model="kind" :options="kinds" @change="paged.refresh()" />
      <l-search v-model="keyword" :placeholder="t('trade.draft.searchPh')" @search="paged.refresh()" />
    </view>
    <l-skeleton v-if="!paged.loaded" />
    <view v-for="d in paged.list" :key="d.id" class="l-item draft" @click="open(d)">
      <view class="draft__icon" :class="{ 'draft__icon--in': kind === 'purchaseIn' }">
        <l-icon :name="kind === 'purchaseIn' ? 'package-check' : 'truck'" :size="40" :color="kind === 'purchaseIn' ? '#6e56cf' : '#1677ff'" />
      </view>
      <view class="draft__main">
        <view class="draft__head">
          <text class="draft__partner">{{ d.partnerName }}</text>
          <l-tag :text="t('trade.draft.reviewing')" color="warning" />
        </view>
        <view class="draft__desc">{{ d.docNo }}</view>
        <view class="draft__desc">{{ d.warehouseName }} · {{ t('wms.sale.refQty', { n: qty(d.totalQty) }) }}</view>
        <view class="draft__foot">
          <text class="draft__desc draft__by">{{ d.bizDate }} · {{ d.createByName }}</text>
          <text class="draft__amount">¥{{ money(d.totalAmount) }}</text>
        </view>
      </view>
    </view>
    <l-empty :failed="paged.failed" v-if="paged.loaded && !paged.list.length" icon="files" :text="emptyText" />
    <l-load-more v-else-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { pageTradeDraft } from '@/api/trade'
import { usePaged } from '@/composables/usePaged'
import { useTitle } from '@/composables/useTitle'
import { hasPerm } from '@/store/user'
import { money, qty } from '@/utils/format'

/**
 * 单据草稿：销售出库、采购入库的草稿（业务参数「进销存单据先存草稿」开启时手机开单、Web 端保存的草稿），
 * 按出入库单的数据权限只列出看得到的；点击进入详情审核记账或删除。分段按列表权限显示
 */
const { t } = useI18n()
useTitle('trade.entry.draft')
/** 各种类待审核的数量（不受搜索影响），显示在分段上 */
const counts = reactive({ salesOut: 0, purchaseIn: 0 })
const kinds = computed(() =>
  ['salesOut', 'purchaseIn'].filter((k) => hasPerm(`scm:${k}:list`)).map((k) => ({ label: t(`trade.kind.${k}`), value: k, badge: counts[k] }))
)
const kind = ref(kinds.value[0]?.value || 'salesOut')
const keyword = ref('')
const paged = usePaged((p) => pageTradeDraft(kind.value, { ...p, docNo: keyword.value.trim() || undefined }))
let shown = false

function refresh() {
  paged.refresh()
  kinds.value.forEach(({ value }) =>
    pageTradeDraft(value, { current: 1, size: 1 })
      .then((res) => (counts[value] = res?.total || 0))
      .catch(() => {})
  )
}

onLoad((q) => {
  if (q?.kind && kinds.value.some((k) => k.value === q.kind)) kind.value = q.kind
  refresh()
})
// 审核、删除后返回时刷新
onShow(() => {
  if (shown) refresh()
  shown = true
})
onPullDownRefresh(refresh)
onReachBottom(() => paged.more())

const emptyText = computed(() => (keyword.value.trim() ? t('trade.draft.notFound') : t('trade.draft.emptyTip')))

function open(d) {
  uni.navigateTo({ url: `/pkg-wms/draft/detail?kind=${kind.value}&id=${d.id}` })
}
</script>

<style lang="scss">
.draft {
  display: flex;
  align-items: flex-start;
  &__icon {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    width: 80rpx;
    height: 80rpx;
    margin-right: 20rpx;
    border-radius: $l-radius-m;
    background: $l-primary-soft;
    &--in {
      background: $l-purple-soft;
    }
  }
  &__main {
    flex: 1;
    min-width: 0;
  }
  &__head {
    display: flex;
    align-items: flex-start;
    gap: 16rpx;
  }
  &__partner {
    flex: 1;
    min-width: 0;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 40rpx;
    word-break: break-word;
  }
  &__desc {
    margin-top: 6rpx;
    font-size: 24rpx;
    line-height: 36rpx;
    color: $l-text-3;
  }
  &__foot {
    display: flex;
    align-items: flex-end;
    justify-content: space-between;
    gap: 16rpx;
  }
  &__by {
    flex: 1;
    min-width: 0;
  }
  &__amount {
    flex-shrink: 0;
    font-size: 36rpx;
    font-weight: 600;
    line-height: 44rpx;
    font-family: $l-num;
  }
}
</style>
