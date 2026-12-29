<template>
  <view>
    <view class="m-head">
      <l-scan-input :placeholder="t('wms.stock.scanTip')" @scan="onScan" />
      <l-chips v-model="view" class="stock__chips" :options="views" @change="reload" />
      <view v-if="filterText" class="m-bar">
        <text class="m-bar__text">{{ t('wms.common.listFor', { text: filterText }) }}</text>
        <view class="m-bar__act" @click="clearFilter">{{ t('wms.common.clear') }}</view>
      </view>
    </view>
    <l-skeleton v-if="!paged.loaded" />
    <view v-for="s in paged.list" :key="s.materialId" class="m-card" @click="toggle(s)">
      <view class="stock__head">
        <!-- 商品主图，点击查看大图 -->
        <view @click.stop="preview(s)"><l-thumb :src="s.imageUrl" :size="104" /></view>
        <view class="stock__text">
          <view class="stock__name">{{ s.materialName }}</view>
          <view class="m-sub">{{ subOf(s) }}</view>
        </view>
        <view class="stock__avail">
          <view class="stock__avail-value" :class="{ 'stock__avail-value--low': isLow(s) || available(s) <= 0 }">{{ qty(available(s)) }}</view>
          <view class="stock__avail-label">{{ t('wms.stock.available') }} {{ s.unit }}</view>
        </view>
      </view>
      <view v-if="isLow(s)" class="stock__low">
        <l-icon name="triangle-alert" :size="30" color="#c62f34" />
        <text class="stock__low-text">{{ t('wms.stock.lowBy', { n: qty(s.safetyStock - s.qty) }) }}</text>
      </view>
      <view class="stock__meta">
        <view class="stock__facts">
          <text class="stock__fact">{{ t('wms.stock.qtyN', { n: qty(s.qty) }) }}</text>
          <text v-if="Number(s.frozenQty) > 0" class="stock__fact stock__fact--warn">{{ t('wms.stock.frozenN', { n: qty(s.frozenQty) }) }}</text>
          <text v-if="Number(s.safetyStock) > 0" class="stock__fact">{{ t('wms.stock.safetyN', { n: qty(s.safetyStock) }) }}</text>
        </view>
        <view class="stock__arrow" :class="{ 'stock__arrow--up': expanded[s.materialId] }"><l-icon name="chevron-down" :size="32" color="#b6bfcc" /></view>
      </view>

      <!-- 展开：成本、各仓库 / 库位 / 批次的库存、经营历史 -->
      <view v-if="expanded[s.materialId]" class="stock__details" @click.stop>
        <!-- 均价、库存金额：有「查看成本金额」权限时后端才返回 -->
        <view v-if="s.unitCost != null || s.amount != null" class="stock__cost">
          <view class="stock__cost-item"><text class="stock__cost-label">{{ t('wms.stock.unitCost') }}</text><text class="stock__cost-value">{{ price(s.unitCost) }}</text></view>
          <view class="stock__cost-item"><text class="stock__cost-label">{{ t('wms.stock.amount') }}</text><text class="stock__cost-value">{{ money(s.amount) }}</text></view>
        </view>
        <view v-if="expanded[s.materialId].loading" class="stock__tip">{{ t('common.loading') }}</view>
        <view v-else-if="!expanded[s.materialId].groups.length" class="stock__tip">{{ t('wms.stock.noDetail') }}</view>
        <view v-for="g in expanded[s.materialId].groups" :key="g.id" class="stock__wh">
          <view class="m-row">
            <text class="stock__wh-name">{{ g.name }}</text>
            <text class="stock__wh-qty">{{ qty(g.qty) }}</text>
          </view>
          <view class="stock__share"><view class="stock__share-bar" :style="{ width: percentOf(g.qty, s.qty) }" /></view>
          <view v-for="d in g.lines" :key="d.id" class="stock__line">
            <view class="m-row">
              <text class="m-grow">{{ locationText(d.locationCode) }}{{ d.batchNo ? t('wms.common.batchN', { no: d.batchNo }) : '' }}</text>
              <text class="stock__line-qty">{{ qty(d.qty) }}</text>
            </view>
            <view v-if="d.productionDate || d.expiryDate || Number(d.frozenQty) > 0" class="stock__line-sub">
              <l-tag v-if="d.expiryDate && d.expiryDate < todayStr" :text="t('wms.stock.expired')" color="danger" />
              <text v-if="d.expiryDate" :class="{ stock__expired: d.expiryDate < todayStr }">{{ t('wms.stock.expiry', { date: d.expiryDate }) }}</text>
              <text v-if="d.productionDate">{{ t('wms.stock.produced', { date: d.productionDate }) }}</text>
              <text v-if="Number(d.frozenQty) > 0" class="stock__fact--warn">{{ t('wms.stock.frozen', { n: qty(d.frozenQty) }) }}</text>
            </view>
          </view>
        </view>
        <view class="stock__history" @click="openHistory(s)">
          <l-icon name="history" :size="34" color="#1677ff" />
          <text class="stock__history-text">{{ t('wms.history.open') }}</text>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
      </view>
    </view>
    <l-empty :failed="paged.failed" v-if="paged.loaded && !paged.list.length && paged.status !== 'loading'" :icon="filterText ? 'package-search' : 'boxes'" :text="emptyText">
      <view v-if="filterText" class="m-mini" @click="clearFilter">{{ t('wms.common.showAll') }}</view>
    </l-empty>
    <l-load-more v-else-if="paged.list.length" :status="paged.status" />
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { materialByBarcode, pageStock, pageStockSummary } from '@/api/wms'
import { useTitle } from '@/composables/useTitle'
import { useLatest } from '@web/composables/useLatest'
import { usePaged } from '@/composables/usePaged'
import { vibrate } from '@/composables/useAction'
import { money, price, qty, today } from '@/utils/format'
import { availableQty, locationText, percentOf, qty4 } from '../mobile'
import { fileUrl } from '@/utils/request'

/**
 * 库存查询：扫描物料条码 / 包装条码，或输入物料编码、名称，按物料汇总，最突出的是可用数量；
 * 点开查看均价与金额（有「查看成本金额」权限）、各仓库 / 库位 / 批次的数量，并可进入经营历史。低于安全库存的物料标红，可只看这些物料
 */
const { t } = useI18n()
useTitle('wms.entry.stock')
const todayStr = today()
const materialId = ref(null)
const keyword = ref('')
const filterText = ref('')
/** all | low（只看低于安全库存） */
const view = ref('all')
const views = computed(() => [
  { value: 'all', label: t('wms.stock.all') },
  { value: 'low', label: t('wms.stock.lowOnly') }
])
const expanded = reactive({})

const paged = usePaged((p) =>
  pageStockSummary({ ...p, materialId: materialId.value || undefined, keyword: keyword.value || undefined, lowStock: view.value === 'low' || undefined })
)

const available = (s) => availableQty(s)
const subOf = (s) => [s.materialCode, s.spec].filter(Boolean).join(' · ')
const emptyText = computed(() => {
  if (filterText.value) return t('wms.stock.notFound', { text: filterText.value })
  return t(view.value === 'low' ? 'wms.stock.noLow' : 'wms.stock.empty')
})
const isLow = (s) => Number(s.safetyStock) > 0 && Number(s.qty) < Number(s.safetyStock)

onLoad((q) => {
  // 首页待办「库存低于安全库存」带 lowStock=1（与 Web 端参数相同）
  if (q?.lowStock === '1') view.value = 'low'
  paged.refresh()
})
onPullDownRefresh(() => reload())
onReachBottom(() => paged.more())

function reload() {
  Object.keys(expanded).forEach((k) => delete expanded[k])
  return paged.refresh()
}

const latestScan = useLatest()
/** 先按条码 / 编码精确匹配物料，匹配不到时按编码、名称模糊查询；连续扫码、清除筛选时只采用最后一次 */
async function onScan(code) {
  const isCurrent = latestScan.begin()
  const hit = await materialByBarcode(code).catch(() => null)
  if (!isCurrent()) return
  if (hit?.material) {
    materialId.value = hit.material.id
    keyword.value = ''
    filterText.value = `${hit.material.code} ${hit.material.name}`
    vibrate(true)
  } else {
    materialId.value = null
    keyword.value = code
    filterText.value = code
  }
  await reload()
  // 只有一个物料时直接展开明细
  if (isCurrent() && paged.list.length === 1) toggle(paged.list[0])
}

function clearFilter() {
  latestScan.cancel()
  materialId.value = null
  keyword.value = ''
  filterText.value = ''
  reload()
}

/** 查看商品主图大图；没有图片时与点击卡片相同 */
function preview(s) {
  if (!s.imageUrl) return toggle(s)
  const url = fileUrl(s.imageUrl)
  uni.previewImage({ urls: [url], current: url })
}

/** 经营历史：期初、流水、结余（与 Web 端相同的接口） */
function openHistory(s) {
  const name = encodeURIComponent(`${s.materialCode} ${s.materialName}`)
  uni.navigateTo({ url: `/pkg-wms/stock/history?materialId=${s.materialId}&name=${name}` })
}

/** 库存明细按仓库分组，数量多的在前；只有一行且没有库位、批次等信息时不重复列出明细 */
function groupByWarehouse(list) {
  const map = new Map()
  list.forEach((d) => {
    if (!map.has(d.warehouseId)) map.set(d.warehouseId, { id: d.warehouseId, name: d.warehouseName, qty: 0, lines: [] })
    const g = map.get(d.warehouseId)
    g.qty = qty4(g.qty + Number(d.qty || 0))
    g.lines.push(d)
  })
  const plain = (d) => !d.locationCode && !d.batchNo && !d.expiryDate && !(Number(d.frozenQty) > 0)
  return [...map.values()].map((g) => (g.lines.length === 1 && plain(g.lines[0]) ? { ...g, lines: [] } : g)).sort((a, b) => b.qty - a.qty)
}

async function toggle(s) {
  if (expanded[s.materialId]) {
    delete expanded[s.materialId]
    return
  }
  expanded[s.materialId] = { loading: true, groups: [] }
  try {
    const res = await pageStock({ materialId: s.materialId, current: 1, size: 500 })
    expanded[s.materialId] = { loading: false, groups: groupByWarehouse(res.records || []) }
  } catch {
    delete expanded[s.materialId]
  }
}
</script>

<style lang="scss">
@import '../mobile.scss';

.stock {
  &__head {
    display: flex;
    align-items: center;
    gap: 20rpx;
  }
  &__text {
    flex: 1;
    min-width: 0;
  }
  &__name {
    font-size: 30rpx;
    font-weight: 600;
    line-height: 1.4;
    word-break: break-word;
  }
  /* 可用数量：整张卡片最突出的信息 */
  &__avail {
    flex-shrink: 0;
    max-width: 240rpx;
    text-align: right;
  }
  &__avail-value {
    font-size: 52rpx;
    font-weight: 700;
    line-height: 1.1;
    font-family: $l-num;
    word-break: break-all;
    &--low {
      color: $l-danger;
    }
  }
  &__avail-label {
    margin-top: 4rpx;
    font-size: 22rpx;
    color: $l-text-3;
  }
  &__low {
    display: flex;
    align-items: center;
    gap: 10rpx;
    margin-top: 20rpx;
    padding: 12rpx 20rpx;
    border-radius: $l-radius-s;
    font-size: 26rpx;
    color: #c62f34;
    background: $l-danger-soft;
  }
  &__low-text {
    flex: 1;
    min-width: 0;
  }
  &__meta {
    display: flex;
    align-items: center;
    margin-top: 16rpx;
  }
  &__facts {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-wrap: wrap;
    gap: 4rpx 28rpx;
    font-size: 24rpx;
    color: $l-text-2;
  }
  &__fact--warn {
    color: #b56200;
  }
  &__arrow {
    transition: transform 0.2s;
    &--up {
      transform: rotate(180deg);
    }
  }
  &__details {
    margin-top: 20rpx;
    padding-top: 24rpx;
    border-top: 1rpx solid $l-border;
  }
  &__cost {
    display: flex;
    margin-bottom: 24rpx;
  }
  &__cost-item {
    flex: 1;
    display: flex;
    flex-direction: column;
  }
  &__cost-label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__cost-value {
    font-size: 32rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__tip {
    padding: 8rpx 0 16rpx;
    font-size: 26rpx;
    color: $l-text-3;
  }
  &__wh {
    margin-bottom: 24rpx;
  }
  &__wh-name {
    flex: 1;
    min-width: 0;
    font-size: 28rpx;
    font-weight: 500;
  }
  &__wh-qty {
    font-size: 32rpx;
    font-weight: 600;
    font-family: $l-num;
  }
  &__share {
    height: 8rpx;
    margin-top: 8rpx;
    border-radius: 4rpx;
    background: $l-fill;
    overflow: hidden;
  }
  &__share-bar {
    height: 100%;
    border-radius: 4rpx;
    background: $l-primary;
  }
  &__line {
    margin-top: 12rpx;
    padding-left: 20rpx;
    border-left: 4rpx solid $l-border;
    font-size: 26rpx;
    color: $l-text-2;
  }
  &__line-qty {
    font-family: $l-num;
    font-weight: 600;
  }
  &__line-sub {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 4rpx 20rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__expired {
    color: $l-danger;
  }
  &__history {
    display: flex;
    align-items: center;
    gap: 16rpx;
    height: 80rpx;
    padding: 0 20rpx;
    border-radius: $l-radius-m;
    font-size: 28rpx;
    background: $l-fill;
  }
  &__history-text {
    flex: 1;
  }
}
</style>
