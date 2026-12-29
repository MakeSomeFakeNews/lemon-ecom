<template>
  <view>
    <!-- 仓库、来源库位 -->
    <view class="m-card pa-setup">
      <picker :range="warehouses" range-key="name" :value="warehouseIndex" @change="changeWarehouse">
        <view class="m-pick pa-first">
          <text class="m-pick__label">{{ t('wms.common.warehouse') }}</text>
          <text class="m-pick__value" :class="{ 'm-pick__value--empty': !warehouseId }">{{ warehouseName || t('common.pleaseSelect') }}</text>
          <l-icon name="chevron-down" :size="30" color="#b6bfcc" />
        </view>
      </picker>
      <picker v-if="locations.length" :range="sourceRange" range-key="label" :value="sourceIndex" @change="changeSource">
        <view class="m-pick">
          <text class="m-pick__label">{{ t('wms.putaway.source') }}</text>
          <text class="m-pick__value" :class="{ 'm-pick__value--empty': !source }">{{ source ? source.code : t('wms.putaway.sourcePh') }}</text>
          <l-icon name="chevron-down" :size="30" color="#b6bfcc" />
        </view>
      </picker>
      <view v-if="rows.length" class="m-progress">
        <view class="m-progress__nums">
          <text class="m-progress__label">{{ t('wms.putaway.progress') }}</text>
          <text class="m-progress__value">{{ moves.length }}</text>
          <text class="m-progress__total">/ {{ rows.length }} {{ t('wms.putaway.row') }}</text>
        </view>
        <view class="m-progress__track"><view class="m-progress__bar" :class="{ 'm-progress__bar--done': moves.length === rows.length }" :style="{ width: percentOf(moves.length, rows.length) }" /></view>
      </view>
    </view>

    <view class="m-head">
      <l-scan-input :placeholder="source ? t('wms.putaway.scanItem') : t('wms.putaway.scanSource')" @scan="onScan" />
      <view v-if="tip.text" class="m-result" :class="tip.cls">
        <l-icon :name="tip.ok ? 'circle-check' : 'circle-x'" :size="36" color="#ffffff" />
        <text class="m-result__text">{{ tip.text }}</text>
      </view>
    </view>

    <l-skeleton v-if="source && !loaded" :rows="3" />
    <view v-for="(row, i) in rows" :id="'row-' + i" :key="row.key" class="m-card m-work" :class="{ 'm-card--active': row === activeRow }" @click="activeRow = row">
      <view class="m-row pa-top">
        <view class="m-grow">
          <view class="m-work__name">{{ row.materialName }}</view>
          <view class="m-sub">{{ subOf(row) }}</view>
        </view>
        <view class="m-work__count">
          <view class="m-work__done" :class="{ 'm-work__done--zero': !Number(row.qty) }">{{ qty(row.qty || 0) }}</view>
          <view>{{ t('wms.putaway.available', { n: qty(row.available) }) }} {{ row.unit }}</view>
        </view>
      </view>
      <view class="m-work__act">
        <picker class="pa-target-pick" :range="locRange" range-key="label" :value="locationIndex(locRange, row.toLocationId)" @change="changeTarget(row, $event)">
          <view class="pa-target" :class="{ 'pa-target--set': row.toLocationId }">
            <l-icon name="map-pin" :size="32" :color="row.toLocationId ? '#0b7d4f' : '#8893a5'" />
            <text class="pa-target__text">{{ row.toLocationId ? locationCode(row.toLocationId) : t('wms.putaway.target') }}</text>
          </view>
        </picker>
        <text v-if="row.serialEnabled === 1" class="m-sub pa-serial">{{ t('wms.receive.serialNeed') }}</text>
        <view v-else class="m-stepper">
          <view class="m-stepper__btn" @click="setQty(row, Number(row.qty) - 1)"><l-icon name="minus" :size="34" /></view>
          <input class="m-stepper__input" :value="row.qty" type="digit" @input="row.qty = $event.detail.value" @blur="setQty(row, $event.detail.value)" />
          <view class="m-stepper__btn" @click="setQty(row, Number(row.qty) + 1)"><l-icon name="plus" :size="34" /></view>
        </view>
      </view>
      <view v-if="row.serials.length" class="m-serials">
        <view v-for="s in row.serials" :key="s" class="m-sn" @click.stop="removeSerial(row, s)">
          <text>{{ s }}</text>
          <l-icon name="x" :size="24" color="#8893a5" />
        </view>
      </view>
    </view>
    <l-empty v-if="emptyText" :icon="warehouseId ? 'map-pin' : 'warehouse'" :text="emptyText" />
    <block v-if="rows.length">
      <view class="l-footer-space" />
      <view class="l-footer">
        <button class="l-btn l-btn--ghost" :disabled="saving" @click="suggest">{{ t('wms.putaway.suggest') }}</button>
        <button class="l-btn" :loading="saving" :disabled="saving || !moves.length" @click="submit">{{ t('wms.putaway.submit', { n: moves.length }) }}</button>
      </view>
    </block>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { addDoc, availableSerials, confirmDoc, locationOptions, pageStock, warehouseOptions } from '@/api/wms'
import { useTitle } from '@/composables/useTitle'
import { useLatest } from '@web/composables/useLatest'
import { runAction } from '@/composables/useAction'
import { hasPerm } from '@/store/user'
import { qty, today } from '@/utils/format'
import { availableQty, confirmDiscard, fillPutaway, locateRow, locationIndex, locationRange, percentOf, resolveScan, toNumber, useScanQueue, useScanTip } from '../mobile'

/**
 * 上架：扫描（或选择）来源库位（收货区等）列出库存，扫描物料选中后扫描目标库位，或按上架策略推荐；
 * 生成同仓库的调拨单并确认（没有调拨确认权限时保存为草稿）
 */
const { t } = useI18n()
useTitle('wms.entry.putaway')
const tip = useScanTip()
const warehouses = ref([])
const warehouseId = ref(null)
const locations = ref([])
const source = ref(null)
const rows = ref([])
const activeRow = ref(null)
const loaded = ref(false)
const saving = ref(false)
/** 仓库的库位是否已读取（区分「还在读取」和「没有库位」） */
const locationsLoaded = ref(false)

const warehouseIndex = computed(() => Math.max(0, warehouses.value.findIndex((w) => w.id === warehouseId.value)))
const warehouseName = computed(() => warehouses.value.find((w) => w.id === warehouseId.value)?.name)
const locRange = computed(() => locationRange(locations.value, t('common.pleaseSelect')))
const sourceRange = computed(() => locationRange(locations.value, t('common.pleaseSelect')).slice(1))
const sourceIndex = computed(() => locationIndex(sourceRange.value, source.value?.id))
const subOf = (r) => [r.materialCode, r.spec, r.batchNo && t('wms.common.batchN', { no: r.batchNo }).trim()].filter(Boolean).join(' · ')
const locationCode = (id) => locations.value.find((l) => l.id === id)?.code || ''
/** 空状态说明现在该做什么 */
const emptyText = computed(() => {
  if (!warehouseId.value) return t('wms.putaway.pickWarehouse')
  if (!source.value) return locationsLoaded.value ? t(locations.value.length ? 'wms.putaway.pickSource' : 'wms.putaway.noLocations') : ''
  return loaded.value && !rows.value.length ? t('wms.putaway.noStock') : ''
})
const moves = computed(() => rows.value.filter((r) => Number(r.qty) > 0 && r.toLocationId))

onLoad(() => {
  warehouseOptions().then((list) => (warehouses.value = list || [])).catch(() => {})
})

/** 已扫描目标库位但没有提交时，换仓库 / 来源库位先确认 */
const canLeave = async () => !moves.value.length || confirmDiscard(t('wms.common.discard'))

async function changeWarehouse(e) {
  const id = warehouses.value[e.detail.value]?.id || null
  if (id === warehouseId.value || !(await canLeave())) return
  warehouseId.value = id
  clearSource()
  tip.text = ''
  locations.value = []
  locationsLoaded.value = false
  const list = id ? (await locationOptions(id).catch(() => [])) || [] : []
  if (id !== warehouseId.value) return
  locations.value = list
  locationsLoaded.value = true
}

async function changeSource(e) {
  const location = locations.value[e.detail.value]
  if (!location || location.id === source.value?.id || !(await canLeave())) return
  openSource(location)
}

async function openSource(location) {
  clearSource()
  source.value = location
  if (!(await loadStock())) return
  tip.show(t('wms.putaway.sourceN', { code: location.code, n: rows.value.length }))
}

const latestStock = useLatest()
function clearSource() {
  latestStock.cancel()
  source.value = null
  rows.value = []
  activeRow.value = null
  loaded.value = false
}

/** 读取来源库位的库存；期间换了仓库或来源库位时不采用，返回是否已采用 */
async function loadStock() {
  if (!source.value) return false
  const isCurrent = latestStock.begin()
  // 重新读取后行对象都换了，之前选中的行不能再接收目标库位
  activeRow.value = null
  try {
    const res = await pageStock({ warehouseId: warehouseId.value, locationId: source.value.id, current: 1, size: 500 })
    if (!isCurrent()) return false
    rows.value = (res.records || [])
      .filter((s) => availableQty(s) > 0)
      .map((s) => ({
        key: s.id, materialId: s.materialId, materialCode: s.materialCode, materialName: s.materialName, spec: s.spec, unit: s.unit,
        serialEnabled: s.serialEnabled, batchNo: s.batchNo, available: availableQty(s), qty: s.serialEnabled === 1 ? 0 : availableQty(s),
        toLocationId: null, serials: [], serialPool: null
      }))
  } catch {
    // 错误已提示
    if (!isCurrent()) return false
    rows.value = []
  }
  loaded.value = true
  return true
}

function setQty(row, v) {
  row.qty = toNumber(v, 0, row.available) || 0
}

function changeTarget(row, e) {
  const id = locRange.value[e.detail.value].id
  if (id && id === source.value.id) return tip.show(t('wms.putaway.sameLocation'), false)
  row.toLocationId = id
}

/** 选中并滚动到该行 */
function focusRow(row) {
  activeRow.value = row
  locateRow(`row-${rows.value.indexOf(row)}`)
}

const onScan = useScanQueue(async (code) => {
  if (!warehouseId.value) return tip.show(t('wms.common.selectWarehouseFirst'), false)
  const wh = warehouseId.value
  const from = source.value
  const hit = await resolveScan(code, locations.value)
  // 查询条码期间换了仓库或来源库位
  if (warehouseId.value !== wh || source.value !== from) return
  if (hit.type === 'location') {
    if (!source.value) return openSource(hit.location)
    if (!activeRow.value) return tip.show(t('wms.putaway.scanItemFirst'), false)
    if (hit.location.id === source.value.id) return tip.show(t('wms.putaway.sameLocation'), false)
    activeRow.value.toLocationId = hit.location.id
    return tip.show(`${activeRow.value.materialName} → ${hit.location.code}`)
  }
  if (hit.failed) return tip.show(t('wms.common.scanNetwork', { code }), false)
  if (!source.value) return tip.show(t('wms.putaway.scanSourceFirst'), false)
  if (hit.type === 'material') {
    const row = rows.value.find((r) => r.materialId === hit.material.id && !r.toLocationId) || rows.value.find((r) => r.materialId === hit.material.id)
    if (!row) return tip.show(t('wms.common.notInLocation', { code: hit.material.code }), false)
    focusRow(row)
    return tip.show(row.serialEnabled === 1 ? t('wms.common.scanSerial', { name: row.materialName }) : t('wms.putaway.selected', { name: row.materialName }))
  }
  const row = activeRow.value
  if (row?.serialEnabled !== 1) return tip.show(t('wms.common.unknownCode', { code }), false)
  if (!row.serialPool) {
    row.serialPool = await availableSerials({ warehouseId: warehouseId.value, locationId: source.value.id, materialId: row.materialId, batchNo: row.batchNo || undefined })
  }
  if (!row.serialPool.includes(code)) return tip.show(t('wms.putaway.serialNotHere', { code }), false)
  if (row.serials.includes(code)) return tip.show(t('wms.common.serialScanned', { code }), false)
  row.serials.push(code)
  row.qty = row.serials.length
  tip.show(t('wms.common.serialAdded', { name: row.materialName, code, n: row.qty }))
})

function removeSerial(row, s) {
  row.serials = row.serials.filter((x) => x !== s)
  row.qty = row.serials.length
}

async function suggest() {
  const targets = rows.value.filter((r) => Number(r.qty) > 0 && !r.toLocationId)
  try {
    await fillPutaway(warehouseId.value, targets, 'toLocationId')
  } catch {
    // 错误已提示
    return
  }
  // 推荐结果可能就是来源库位（如默认库位就是收货区），不上架
  targets.forEach((r) => r.toLocationId === source.value.id && (r.toLocationId = null))
  const filled = targets.filter((r) => r.toLocationId).length
  uni.showToast({ title: filled ? t('wms.putaway.suggested', { n: filled }) : t('wms.putaway.noSuggestion'), icon: 'none' })
}

async function submit() {
  // 输入框还没有失去焦点时，数量没有按可用数量截断
  rows.value.forEach((r) => setQty(r, r.qty))
  if (!moves.value.length) return uni.showToast({ title: t('wms.putaway.fillMoves'), icon: 'none' })
  const canConfirm = hasPerm('wms:transfer:confirm')
  let approving = false
  saving.value = true
  try {
    await runAction(
      async () => {
        const id = await addDoc('transfer', {
          warehouseId: warehouseId.value,
          toWarehouseId: warehouseId.value,
          bizDate: today(),
          remark: '移动上架', // i18n-ignore 存入单据备注（与 Web 端一致）
          items: moves.value.map((r) => ({
            materialId: r.materialId, locationId: source.value.id, toLocationId: r.toLocationId, batchNo: r.batchNo || null, qty: r.qty,
            serialNos: r.serialEnabled === 1 ? r.serials.join(',') : null
          }))
        })
        // 启用了出入库审批时返回 true：已提交审批，库存还没有变动
        if (canConfirm) approving = (await confirmDoc('transfer', id)) === true
      },
      { success: () => t(!canConfirm ? 'wms.putaway.pending' : approving ? 'wms.putaway.approving' : 'wms.putaway.done'), then: () => ((tip.text = ''), loadStock()) }
    )
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss">
@import '../mobile.scss';

.pa-first {
  margin-top: 0;
}
.pa-top {
  align-items: flex-start;
}
.pa-target-pick {
  flex: 1;
  min-width: 0;
}
.pa-target {
  display: flex;
  align-items: center;
  gap: 12rpx;
  height: 76rpx;
  padding: 0 20rpx;
  border-radius: $l-radius-m;
  font-size: 28rpx;
  color: $l-text-3;
  background: $l-fill;
  &--set {
    font-weight: 600;
    color: #0b7d4f;
    background: $l-success-soft;
  }
  &__text {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
}
.pa-serial {
  max-width: 50%;
  margin-top: 0;
  text-align: right;
}
</style>
