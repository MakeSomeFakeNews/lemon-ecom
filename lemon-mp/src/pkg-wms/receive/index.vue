<template>
  <view>
    <!-- 选择采购订单 -->
    <block v-if="!order">
      <view class="m-head">
        <l-scan-input :placeholder="t('wms.receive.scanOrder')" @scan="searchOrders" />
      </view>
      <view v-if="orderNo" class="m-bar">
        <text class="m-bar__text">{{ t('wms.common.listFor', { text: orderNo }) }}</text>
        <view class="m-bar__act" @click="searchOrders('')">{{ t('wms.common.showAll') }}</view>
      </view>
      <l-skeleton v-if="!loaded" />
      <view v-for="o in orders" :key="o.id" class="l-item" @click="selectOrder(o.id)">
        <view class="l-item__head">
          <text class="l-item__title">{{ o.partnerName }}</text>
          <l-tag :text="dictText(dict.scm_order_status, o.status)" :color="dictColor(dict.scm_order_status, o.status)" />
        </view>
        <view class="m-row rc-line">
          <text class="m-grow">{{ o.orderNo }}</text>
          <text v-if="o.deliveryDate" class="m-nowrap" :class="{ 'rc-overdue': o.deliveryDate < todayStr }">{{ t(o.deliveryDate < todayStr ? 'wms.receive.overdue' : 'wms.receive.due', { date: o.deliveryDate.slice(5) }) }}</text>
        </view>
        <view class="m-progress rc-order-progress">
          <view class="m-progress__track"><view class="m-progress__bar" :style="{ width: percentOf(o.doneQty, o.totalQty) }" /></view>
        </view>
        <view class="m-row rc-line">
          <text class="m-grow">{{ t('wms.receive.received', { n: qty(o.doneQty || 0), total: qty(o.totalQty) }) }}</text>
          <text v-if="o.warehouseName" class="m-nowrap rc-wh">{{ o.warehouseName }}</text>
        </view>
      </view>
      <l-empty v-if="loaded && !orders.length" icon="truck" :text="orderNo ? t('wms.receive.orderNotFound', { no: orderNo }) : t('wms.receive.noOrders')" />
    </block>

    <!-- 扫码收货 -->
    <block v-else>
      <view class="m-card">
        <view class="m-row">
          <text class="m-title">{{ order.partnerName }}</text>
          <view class="m-bar__act" @click="changeOrder">{{ t('wms.receive.changeOrder') }}</view>
        </view>
        <view class="rc-no">{{ order.orderNo }}</view>
        <view class="m-progress">
          <view class="m-progress__nums">
            <text class="m-progress__label">{{ t('wms.receive.linesDone', { n: doneLines, total: rows.length }) }}</text>
            <text class="m-progress__value">{{ qty(totalQty) }}</text>
            <text class="m-progress__total">/ {{ qty(limitQty) }}</text>
          </view>
          <view class="m-progress__track"><view class="m-progress__bar" :class="{ 'm-progress__bar--done': totalQty >= limitQty }" :style="{ width: percentOf(totalQty, limitQty) }" /></view>
        </view>
        <picker :range="warehouses" range-key="name" :value="warehouseIndex" @change="changeWarehouse">
          <view class="m-pick">
            <text class="m-pick__label">{{ t('wms.receive.warehouse') }}</text>
            <text class="m-pick__value" :class="{ 'm-pick__value--empty': !warehouseId }">{{ warehouseName || t('common.pleaseSelect') }}</text>
            <l-icon name="chevron-down" :size="30" color="#b6bfcc" />
          </view>
        </picker>
      </view>

      <view class="m-head">
        <l-scan-input :placeholder="t('wms.receive.scanTip')" @scan="onScan" />
        <view v-if="tip.text" class="m-result" :class="tip.cls">
          <l-icon :name="tip.ok ? 'circle-check' : 'circle-x'" :size="36" color="#ffffff" />
          <text class="m-result__text">{{ tip.text }}</text>
        </view>
        <view v-if="currentLocation" class="m-bar">
          <l-icon name="map-pin" :size="32" color="#1677ff" />
          <text class="m-bar__text">{{ t('wms.common.currentLocation') }} <text class="m-bar__strong">{{ currentLocation.code }}</text></text>
          <view class="m-bar__act" @click="currentLocation = null">{{ t('wms.common.clear') }}</view>
        </view>
      </view>

      <view v-for="(row, i) in rows" :id="'row-' + i" :key="row.orderItemId" class="m-card m-work" :class="{ 'm-card--active': row === activeRow }" @click="activeRow = row">
        <view class="m-row rc-top">
          <view class="m-grow">
            <view class="m-work__name">{{ row.materialName }}</view>
            <view class="m-sub">{{ subOf(row) }}</view>
          </view>
          <view class="m-work__count">
            <text class="m-work__done" :class="{ 'm-work__done--ok': Number(row.qty) >= row.limit, 'm-work__done--zero': !Number(row.qty) }">{{ qty(row.qty || 0) }}</text>
            <text> / {{ qty(row.limit) }} {{ row.unit }}</text>
          </view>
        </view>
        <view class="m-work__act">
          <view class="m-work__meta">
            <l-tag v-if="Number(row.qty) >= row.limit" :text="t('wms.receive.done')" color="success" />
            <l-tag v-if="row.locationId" :text="locationCode(row.locationId)" color="primary" />
            <l-tag v-if="row.batchEnabled === 1 && row.batchNo" :text="row.batchNo" />
            <l-tag v-else-if="row.batchEnabled === 1 && Number(row.qty) > 0" :text="t('wms.receive.batchMissing')" color="warning" />
          </view>
          <text v-if="row.serialEnabled === 1" class="m-sub">{{ t('wms.receive.serialNeed') }}</text>
          <block v-else>
            <view v-if="Number(row.qty) < row.limit" class="m-mini" @click="setQty(row, row.limit)">{{ t('wms.receive.fill') }}</view>
            <view class="m-stepper">
              <view class="m-stepper__btn" @click="setQty(row, Number(row.qty) - 1)"><l-icon name="minus" :size="34" /></view>
              <input class="m-stepper__input" :value="row.qty" type="digit" @input="row.qty = $event.detail.value" @blur="setQty(row, $event.detail.value)" />
              <view class="m-stepper__btn" @click="setQty(row, Number(row.qty) + 1)"><l-icon name="plus" :size="34" /></view>
            </view>
          </block>
        </view>
        <!-- 选中的行展开库位、批次、序列号 -->
        <block v-if="row === activeRow">
          <picker v-if="locations.length" :range="locRange" range-key="label" :value="locationIndex(locRange, row.locationId)" @change="changeLocation(row, $event)">
            <view class="m-pick">
              <text class="m-pick__label">{{ t('wms.common.location') }}</text>
              <text class="m-pick__value" :class="{ 'm-pick__value--empty': !row.locationId }">{{ locRange[locationIndex(locRange, row.locationId)].label }}</text>
              <l-icon name="chevron-down" :size="30" color="#b6bfcc" />
            </view>
          </picker>
          <view v-if="row.batchEnabled === 1" class="m-input">
            <text class="m-input__label">{{ t('wms.common.batch') }}</text>
            <input v-model="row.batchNo" maxlength="64" :placeholder="t('common.pleaseInput')" placeholder-class="l-placeholder" />
          </view>
          <view v-if="row.serials.length" class="m-serials">
            <view v-for="s in row.serials" :key="s" class="m-sn" @click.stop="removeSerial(row, s)">
              <text>{{ s }}</text>
              <l-icon name="x" :size="24" color="#8893a5" />
            </view>
          </view>
        </block>
      </view>
      <view class="l-footer-space" />
      <view class="l-footer">
        <view class="m-foot-stat">
          <text>{{ t('wms.receive.thisTime') }}</text>
          <view><text class="m-foot-stat__value">{{ qty(totalQty) }}</text> / {{ qty(limitQty) }}</view>
        </view>
        <button
          v-for="m in modes"
          :key="m.mode"
          class="l-btn"
          :class="{ 'l-btn--ghost': m.ghost }"
          :loading="saving === m.mode"
          :disabled="!!saving || !totalQty"
          @click="submit(m.mode)"
        >
          {{ m.mode === 'post' && modes.length === 1 ? t('wms.receive.submit') : m.label }}
        </button>
      </view>
    </block>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OrderStatus } from '@web/constants/enums'
import { getPurchaseOrder, locationOptions, pagePurchaseOrder, warehouseOptions } from '@/api/wms'
import { loadBizRules } from '@/store/bizRules'
import { useTitle } from '@/composables/useTitle'
import { useLatest } from '@web/composables/useLatest'
import { dictColor, dictText, useDict } from '@/store/dict'
import { qty, today } from '@/utils/format'
import { saveModes, saveTrade } from '../tradeSave'
import { confirmDiscard, fillPutaway, locateRow, locationIndex, locationRange, openQty, percentOf, qty4, resolveScan, toNumber, useScanQueue, useScanTip } from '../mobile'

/**
 * 扫码收货：选择采购订单后逐个扫描物料条码累计数量（包装条码按换算比例），
 * 序列号物料选中后扫描序列号；没有指定库位的按上架策略推荐，生成采购入库单。
 * 扫码框和扫码结果吸顶，扫到的行自动滚动到可见位置并高亮，展开库位、批次、序列号
 */
const { t } = useI18n()
useTitle('wms.entry.receive')
const dict = useDict('scm_order_status')
const tip = useScanTip()
const todayStr = today()
const loaded = ref(false)
/** 当前按订单号筛选的内容，空为全部待入库订单 */
const orderNo = ref('')
const orders = ref([])
const order = ref(null)
const warehouses = ref([])
const warehouseId = ref(null)
const locations = ref([])
const currentLocation = ref(null)
const rows = ref([])
const activeRow = ref(null)
/** 正在保存的方式（draft / post），保存按钮见 tradeSave.js */
const saving = ref('')
const modes = ref(saveModes('purchaseIn'))

const warehouseIndex = computed(() => Math.max(0, warehouses.value.findIndex((w) => w.id === warehouseId.value)))
const warehouseName = computed(() => warehouses.value.find((w) => w.id === warehouseId.value)?.name)
const locRange = computed(() => locationRange(locations.value, t('wms.receive.locationPh')))
const totalQty = computed(() => qty4(rows.value.reduce((s, r) => s + (Number(r.qty) || 0), 0)))
const limitQty = computed(() => qty4(rows.value.reduce((s, r) => s + r.limit, 0)))
const doneLines = computed(() => rows.value.filter((r) => Number(r.qty) >= r.limit).length)
const subOf = (r) => [r.materialCode, r.spec].filter(Boolean).join(' · ')
const locationCode = (id) => locations.value.find((l) => l.id === id)?.code || ''

onLoad(() => {
  loadBizRules(['scm.tradeDoc.draft']).then(() => (modes.value = saveModes('purchaseIn')))
  warehouseOptions().then((list) => (warehouses.value = list || [])).catch(() => {})
  searchOrders()
})

const latestOrder = useLatest()
const latestSearch = useLatest()
/**
 * 待入库的采购订单：已审核、部分入库（接口只能按一个状态查询，分两次取）。
 * 查询和自动选单是同一次操作：之后又查询、点选了订单或已进入收货的，旧查询不再生效
 */
async function searchOrders(no) {
  const isCurrent = latestSearch.begin()
  latestOrder.cancel()
  orderNo.value = no || ''
  try {
    const pages = await Promise.all(
      [OrderStatus.APPROVED, OrderStatus.PARTIAL].map((status) => pagePurchaseOrder({ orderNo: no || undefined, status, current: 1, size: 50 }))
    )
    if (!isCurrent()) return
    orders.value = pages.flatMap((p) => p.records || []).sort((a, b) => b.id - a.id)
  } catch {
    // 错误已提示
    return
  } finally {
    if (isCurrent()) loaded.value = true
  }
  if (no && orders.value.length === 1) await selectOrder(orders.value[0].id)
}

const latestLocations = useLatest()
/** 连续点选时只采用最后选择的订单 */
async function selectOrder(id) {
  latestSearch.cancel()
  const isCurrent = latestOrder.begin()
  const o = await getPurchaseOrder(id).catch(() => null)
  if (!o || !isCurrent()) return
  const list = (o.items || [])
    .filter((i) => openQty(i) > 0)
    .map((i) => ({
      orderItemId: i.id, materialId: i.materialId, materialCode: i.materialCode, materialName: i.materialName, spec: i.spec, unit: i.unit,
      batchEnabled: i.batchEnabled, serialEnabled: i.serialEnabled, limit: openQty(i), qty: 0, locationId: null, batchNo: '', serials: []
    }))
  if (!list.length) return uni.showToast({ title: t('wms.receive.noOpenItems'), icon: 'none' })
  rows.value = list
  order.value = o
  warehouseId.value = o.warehouseId || null
  activeRow.value = null
  tip.text = ''
  uni.pageScrollTo({ scrollTop: 0, duration: 0 })
  loadLocations()
}

async function loadLocations() {
  const isCurrent = latestLocations.begin()
  locations.value = []
  currentLocation.value = null
  rows.value.forEach((r) => (r.locationId = null))
  if (!warehouseId.value) return
  const list = (await locationOptions(warehouseId.value).catch(() => [])) || []
  if (isCurrent()) locations.value = list
}

function changeWarehouse(e) {
  warehouseId.value = warehouses.value[e.detail.value]?.id || null
  loadLocations()
}

function reset() {
  latestOrder.cancel()
  order.value = null
  searchOrders()
}

/** 换订单：已扫描的数量还没有保存时先确认 */
async function changeOrder() {
  if (totalQty.value && !(await confirmDiscard(t('wms.common.discard')))) return
  reset()
}

function setQty(row, v) {
  row.qty = toNumber(v, 0, row.limit) || 0
}

function changeLocation(row, e) {
  row.locationId = locRange.value[e.detail.value].id
}

/** 选中并滚动到该行 */
function focusRow(row) {
  activeRow.value = row
  locateRow(`row-${rows.value.indexOf(row)}`)
}

const onScan = useScanQueue(async (code) => {
  const id = order.value?.id
  const wh = warehouseId.value
  const hit = await resolveScan(code, locations.value)
  // 查询条码期间换了订单或仓库
  if (!id || order.value?.id !== id || warehouseId.value !== wh) return
  if (hit.type === 'location') {
    currentLocation.value = hit.location
    if (activeRow.value && !activeRow.value.locationId) activeRow.value.locationId = hit.location.id
    return tip.show(t('wms.common.currentLocationN', { code: hit.location.code }))
  }
  if (hit.type === 'material') {
    const candidates = rows.value.filter((r) => r.materialId === hit.material.id)
    if (!candidates.length) return tip.show(t('wms.receive.notInOrder', { code: hit.material.code }), false)
    const row = candidates.find((r) => Number(r.qty) < r.limit) || candidates[0]
    focusRow(row)
    if (currentLocation.value && !row.locationId) row.locationId = currentLocation.value.id
    if (row.serialEnabled === 1) return tip.show(t('wms.common.scanSerial', { name: row.materialName }))
    if (qty4(Number(row.qty) + hit.ratio) > row.limit) return tip.show(t('wms.receive.overQty', { name: row.materialName }), false)
    row.qty = qty4(Number(row.qty) + hit.ratio)
    const added = `${qty(hit.ratio)} ${row.unit || ''}${hit.ratio !== 1 ? ` (1 ${hit.unit || ''})` : ''}`
    return tip.show(t('wms.receive.added', { name: row.materialName, qty: added, total: qty(row.qty) }))
  }
  if (hit.failed) return tip.show(t('wms.common.scanNetwork', { code }), false)
  // 其他条码：作为当前序列号物料的序列号
  const row = activeRow.value
  if (row?.serialEnabled !== 1) return tip.show(t('wms.common.unknownCode', { code }), false)
  if (row.serials.includes(code)) return tip.show(t('wms.common.serialScanned', { code }), false)
  if (row.serials.length >= row.limit) return tip.show(t('wms.receive.overQty', { name: row.materialName }), false)
  row.serials.push(code)
  row.qty = row.serials.length
  focusRow(row)
  tip.show(t('wms.common.serialAdded', { name: row.materialName, code, n: row.qty }))
})

function removeSerial(row, s) {
  row.serials = row.serials.filter((x) => x !== s)
  row.qty = row.serials.length
}

async function submit(mode) {
  if (!warehouseId.value) return uni.showToast({ title: t('wms.receive.selectWarehouse'), icon: 'none' })
  // 输入框还没有失去焦点时，数量没有按待入库数量截断
  rows.value.forEach((r) => setQty(r, r.qty))
  const list = rows.value.filter((r) => Number(r.qty) > 0)
  const noBatch = list.find((r) => r.batchEnabled === 1 && !r.batchNo)
  if (noBatch) {
    focusRow(noBatch)
    return uni.showToast({ title: t('wms.common.inputBatch', { name: noBatch.materialName }), icon: 'none' })
  }
  saving.value = mode
  try {
    await saveTrade(
      'purchaseIn',
      mode,
      async () => {
        await fillPutaway(warehouseId.value, list)
        return {
          orderId: order.value.id,
          warehouseId: warehouseId.value,
          bizDate: today(),
          items: list.map((r) => ({
            orderItemId: r.orderItemId, locationId: r.locationId || null, batchNo: r.batchNo || null, qty: r.qty,
            serialNos: r.serialEnabled === 1 ? r.serials.join(',') : null
          }))
        }
      },
      { then: reset }
    )
  } finally {
    saving.value = ''
  }
}
</script>

<style lang="scss">
@import '../mobile.scss';

.rc-line {
  margin-top: 8rpx;
  font-size: 26rpx;
  color: $l-text-2;
}
.rc-overdue {
  color: $l-danger;
}
.rc-order-progress {
  margin-top: 16rpx;
}
.rc-wh {
  max-width: 50%;
  overflow: hidden;
  text-overflow: ellipsis;
  color: $l-text-3;
}
.rc-no {
  margin-top: 4rpx;
  font-size: 26rpx;
  color: $l-text-3;
}
.rc-top {
  align-items: flex-start;
}
</style>
