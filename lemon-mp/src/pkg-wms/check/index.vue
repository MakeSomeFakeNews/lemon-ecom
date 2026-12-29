<template>
  <view>
    <!-- 选择盘点单 -->
    <block v-if="!check">
      <l-skeleton v-if="!loaded" />
      <view v-if="checks.length" class="ck-hint">{{ t('wms.check.tip') }}</view>
      <view v-for="c in checks" :key="c.id" class="l-item" @click="selectCheck(c.id)">
        <view class="l-item__head">
          <text class="l-item__title">{{ c.warehouseName }}</text>
          <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
        </view>
        <view class="l-item__desc">{{ c.docNo }} · {{ c.bizDate }}</view>
        <view v-if="c.remark" class="l-item__desc">{{ c.remark }}</view>
      </view>
      <l-empty v-if="loaded && !checks.length" icon="clipboard-list" :text="t('wms.check.noChecks')" />
    </block>

    <!-- 按库位扫码盘点 -->
    <block v-else>
      <view class="m-card">
        <view class="m-row">
          <text class="m-title">{{ check.warehouseName }}</text>
          <view class="m-bar__act" @click="leave">{{ t('wms.putaway.change') }}</view>
        </view>
        <view class="ck-no">{{ check.docNo }}{{ check.remark ? ` · ${check.remark}` : '' }}</view>
        <view class="m-progress">
          <view class="m-progress__nums">
            <text class="m-progress__label">{{ t('wms.check.progress') }}</text>
            <text class="m-progress__value">{{ countedCount }}</text>
            <text class="m-progress__total">/ {{ items.length }} {{ t('wms.putaway.row') }}</text>
          </view>
          <view class="m-progress__track"><view class="m-progress__bar" :class="{ 'm-progress__bar--done': countedCount === items.length }" :style="{ width: percentOf(countedCount, items.length) }" /></view>
        </view>
      </view>

      <view class="m-head">
        <l-scan-input :placeholder="t('wms.common.scanLocThenItem')" @scan="onScan" />
        <view v-if="tip.text" class="m-result" :class="tip.cls">
          <l-icon :name="tip.ok ? 'circle-check' : 'circle-x'" :size="36" color="#ffffff" />
          <text class="m-result__text">{{ tip.text }}</text>
        </view>
        <view v-if="currentLocation" class="m-bar">
          <l-icon name="map-pin" :size="32" color="#1677ff" />
          <text class="m-bar__text">{{ t('wms.common.currentLocation') }} <text class="m-bar__strong">{{ currentLocation.code }}</text></text>
          <view class="m-bar__act" @click="onlyCurrent = !onlyCurrent">{{ onlyCurrent ? t('wms.check.allLocations') : t('wms.check.onlyCurrent') }}</view>
        </view>
      </view>
      <l-segmented v-model="filter" class="ck-filter" :options="filters" />

      <view v-for="(row, i) in shown" :id="'row-' + i" :key="row.key" class="m-card m-work" :class="{ 'm-card--active': row === activeRow }" @click="activeRow = row">
        <view class="m-row">
          <view class="m-work__meta">
            <l-tag :text="locationText(row.locationCode)" color="primary" />
            <l-tag v-if="row.batchNo && !row.added" :text="t('wms.common.batchN', { no: row.batchNo })" />
          </view>
          <l-tag :text="stateOf(row).text" :color="stateOf(row).color" />
        </view>
        <view class="ck-name m-work__name">{{ row.materialName }}</view>
        <view class="m-sub">{{ subOf(row) }}</view>
        <view v-if="row.added && row.batchEnabled === 1" class="m-input">
          <text class="m-input__label">{{ t('wms.common.batch') }}</text>
          <input v-model="row.batchNo" maxlength="64" :placeholder="t('common.pleaseInput')" placeholder-class="l-placeholder" />
        </view>
        <view class="m-work__act">
          <view class="ck-book">
            <text class="ck-book__label">{{ t('wms.check.bookLabel') }}</text>
            <text class="ck-book__value">{{ qty(row.bookQty) }}</text>
            <text class="ck-book__label">{{ row.unit }}</text>
          </view>
          <block v-if="row.serialEnabled !== 1">
            <view v-if="row.actualQty === null || row.actualQty === ''" class="m-mini" @click="row.actualQty = row.bookQty">{{ t('wms.check.same') }}</view>
            <view class="m-stepper">
              <view class="m-stepper__btn" @click="setQty(row, Number(row.actualQty) - 1)"><l-icon name="minus" :size="34" /></view>
              <input class="m-stepper__input" :value="row.actualQty" type="digit" placeholder="-" placeholder-class="l-placeholder" @input="row.actualQty = $event.detail.value" @blur="setQty(row, $event.detail.value)" />
              <view class="m-stepper__btn" @click="setQty(row, Number(row.actualQty) + 1)"><l-icon name="plus" :size="34" /></view>
            </view>
          </block>
          <block v-else>
            <view v-if="actualOf(row) === null" class="m-mini" @click="row.actualQty = 0">{{ t('wms.check.zero') }}</view>
            <text class="ck-serial-count">{{ t('wms.check.actual') }} {{ actualOf(row) === null ? '-' : row.serials.length }}</text>
          </block>
        </view>
        <view v-if="row.serialEnabled === 1" class="m-serials">
          <view v-for="s in row.serials" :key="s" class="m-sn" @click.stop="removeSerial(row, s)">
            <text>{{ s }}</text>
            <l-icon name="x" :size="24" color="#8893a5" />
          </view>
          <text v-if="!row.serials.length">{{ t('wms.check.serialNeed') }}</text>
        </view>
        <!-- 盘盈行的成本价：后端返回 costVisible（有成本权限或可编辑盘点单）时显示，为空按确认时的当前均价 -->
        <view v-if="check.costVisible && isGain(row)" class="m-input">
          <text class="m-input__label">{{ t('wms.check.costPrice') }}</text>
          <input
            :value="row.costPrice"
            type="digit"
            :placeholder="row.avgCost != null ? t('wms.check.costPricePh', { n: price(row.avgCost) }) : t('wms.check.costPriceDefault')"
            placeholder-class="l-placeholder"
            @blur="changeCost(row, $event.detail.value)"
          />
        </view>
      </view>
      <l-empty v-if="!shown.length" :icon="filter === 'all' ? 'map-pin' : 'circle-check'" :text="t(emptyKey)" />
      <view class="l-footer-space" />
      <view class="l-footer">
        <view class="m-foot-stat">
          <text>{{ t('wms.check.progress') }} · {{ t('wms.check.diff') }} {{ diffCount }}</text>
          <view><text class="m-foot-stat__value">{{ countedCount }}</text> / {{ items.length }}</view>
        </view>
        <button class="l-btn" :loading="saving" :disabled="saving" @click="save">{{ t('wms.check.save') }}</button>
      </view>
    </block>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { DocStatus } from '@web/constants/enums'
import { getCheck, locationOptions, pageCheck, updateCheck } from '@/api/wms'
import { useTitle } from '@/composables/useTitle'
import { useLatest } from '@web/composables/useLatest'
import { runAction } from '@/composables/useAction'
import { price, qty } from '@/utils/format'
import { confirmDiscard, locateRow, locationText, percentOf, qty4, resolveScan, rowKey, splitSerials, toNumber, useScanQueue, useScanTip } from '../mobile'

/**
 * 盘点：选择草稿盘点单，扫描库位后扫描物料累计实盘数量（包装条码按换算比例），序列号物料扫描序列号；
 * 账面没有的物料作为盘盈行添加；盘盈行可填成本价（默认确认时的当前均价）。保存实盘数量，盘点确认仍在后台进行。
 * 可按未盘、有差异筛选；保存后留在当前库位继续盘
 */
const { t } = useI18n()
useTitle('wms.entry.check')
const tip = useScanTip()
const loaded = ref(false)
const checks = ref([])
const check = ref(null)
const items = ref([])
const locations = ref([])
const currentLocation = ref(null)
const onlyCurrent = ref(true)
const activeRow = ref(null)
const saving = ref(false)

/** all | todo（未盘）| diff（有差异） */
const filter = ref('all')

onLoad(loadChecks)

async function loadChecks() {
  try {
    checks.value = (await pageCheck({ status: DocStatus.DRAFT, current: 1, size: 50 })).records || []
  } catch {
    // 错误已提示
  } finally {
    loaded.value = true
  }
}

const latest = useLatest()
/** 连续点选时只采用最后选择的盘点单 */
async function selectCheck(id) {
  const isCurrent = latest.begin()
  const c = await getCheck(id).catch(() => null)
  if (!c) return
  const list = (await locationOptions(c.warehouseId).catch(() => [])) || []
  if (!isCurrent()) return
  // 保存后重新读取同一张盘点单：保留当前库位和筛选，接着盘
  if (check.value?.id !== c.id) {
    currentLocation.value = null
    filter.value = 'all'
    tip.text = ''
    uni.pageScrollTo({ scrollTop: 0, duration: 0 })
  }
  items.value = (c.items || []).map((i) => ({
    ...i, key: `item-${i.id}`, bookQty: Number(i.bookQty), actualQty: i.actualQty == null ? null : Number(i.actualQty),
    serials: splitSerials(i.serialNos), added: false, costPrice: i.costPrice == null ? null : Number(i.costPrice)
  }))
  locations.value = list
  check.value = c
  activeRow.value = null
  savedItems = JSON.stringify(buildItems())
}

/** 上次保存（读取）时的明细，用于判断有没有未保存的录入 */
let savedItems = ''

async function leave() {
  if (JSON.stringify(buildItems()) !== savedItems && !(await confirmDiscard(t('wms.common.discard')))) return
  latest.cancel()
  check.value = null
  loadChecks()
}

/** 当前库位（可切换为全部库位）的行 */
const located = computed(() =>
  currentLocation.value && onlyCurrent.value ? items.value.filter((r) => r.locationId === currentLocation.value.id) : items.value
)
const actualOf = (r) => (r.serialEnabled === 1 ? (r.serials.length || r.actualQty != null ? r.serials.length : null) : toNumber(r.actualQty))
const countedCount = computed(() => items.value.filter((r) => actualOf(r) != null).length)
const diffCount = computed(() => items.value.filter((r) => isDiff(r)).length)
/** 盘盈：实盘大于账面 */
const isGain = (r) => actualOf(r) != null && qty4(actualOf(r)) > r.bookQty
const isDiff = (r) => actualOf(r) != null && qty4(actualOf(r)) !== r.bookQty
/** 正在录入的行不因筛选条件消失 */
const shown = computed(() => {
  if (filter.value === 'todo') return located.value.filter((r) => r === activeRow.value || actualOf(r) == null)
  if (filter.value === 'diff') return located.value.filter((r) => r === activeRow.value || isDiff(r))
  return located.value
})
const filters = computed(() => [
  { value: 'all', label: `${t('wms.check.all')} ${located.value.length}` },
  { value: 'todo', label: `${t('wms.check.todo')} ${located.value.filter((r) => actualOf(r) == null).length}` },
  { value: 'diff', label: `${t('wms.check.diffOnly')} ${located.value.filter(isDiff).length}` }
])
const emptyKey = computed(() => ({ all: 'wms.check.noRows', todo: 'wms.check.noTodo', diff: 'wms.check.noDiff' })[filter.value])
const subOf = (r) => [r.materialCode, r.spec].filter(Boolean).join(' · ')

/** 行的盘点状态：未盘、账实相符、盘盈 n、盘亏 n */
function stateOf(r) {
  const actual = actualOf(r)
  if (actual == null) return { text: t('wms.check.notCounted'), color: 'default' }
  const diff = qty4(actual - r.bookQty)
  if (!diff) return { text: t('wms.check.matched'), color: 'success' }
  return diff > 0 ? { text: t('wms.check.gainN', { n: qty(diff) }), color: 'warning' } : { text: t('wms.check.lossN', { n: qty(-diff) }), color: 'danger' }
}

/** 空为未盘 */
function setQty(row, v) {
  row.actualQty = toNumber(v, 0)
}

/** 选中并滚动到该行 */
function focusRow(row) {
  activeRow.value = row
  locateRow(`row-${shown.value.indexOf(row)}`)
}

const onScan = useScanQueue(async (code) => {
  const id = check.value?.id
  const hit = await resolveScan(code, locations.value)
  // 查询条码期间换了盘点单
  if (!id || check.value?.id !== id) return
  if (hit.type === 'location') {
    currentLocation.value = hit.location
    activeRow.value = null
    return tip.show(t('wms.check.locationLines', { code: hit.location.code, n: located.value.length }))
  }
  if (hit.type === 'material') {
    const locationId = currentLocation.value?.id || null
    const list = items.value.filter((r) => r.materialId === hit.material.id && (r.locationId || null) === locationId)
    let row = list.find((r) => r === activeRow.value) || list[0]
    // 没有扫描库位、商品的账面库存都在具体库位上：多半是忘了先扫库位，不能记成「未指定库位」的盘盈
    if (!row && !locationId && locations.value.length && items.value.some((r) => r.materialId === hit.material.id)) {
      return tip.show(t('wms.check.scanLocation'), false)
    }
    if (!row) {
      // 账面没有：盘盈
      const m = hit.material
      row = {
        key: rowKey(), materialId: m.id, materialCode: m.code, materialName: m.name, spec: m.spec, unit: m.unit, batchEnabled: m.batchEnabled,
        serialEnabled: m.serialEnabled, locationId, locationCode: currentLocation.value?.code, batchNo: '', bookQty: 0, actualQty: null, serials: [], added: true
      }
      items.value.push(row)
      row = items.value[items.value.length - 1]
    }
    focusRow(row)
    if (row.serialEnabled === 1) return tip.show(t('wms.common.scanSerial', { name: row.materialName }))
    row.actualQty = qty4((Number(row.actualQty) || 0) + hit.ratio)
    return tip.show(t(row.added ? 'wms.check.addedGain' : 'wms.check.added', { name: row.batchNo ? row.materialName + t('wms.common.batchN', { no: row.batchNo }) : row.materialName, qty: qty(hit.ratio), actual: qty(row.actualQty) }))
  }
  if (hit.failed) return tip.show(t('wms.common.scanNetwork', { code }), false)
  const row = activeRow.value
  if (row?.serialEnabled !== 1) return tip.show(t('wms.common.unknownCode', { code }), false)
  if (items.value.some((r) => r.serials.includes(code))) return tip.show(t('wms.common.serialScanned', { code }), false)
  row.serials.push(code)
  focusRow(row)
  tip.show(t('wms.check.serialAdded', { name: row.materialName, code, n: row.serials.length }))
})

function changeCost(row, v) {
  const n = v === '' ? null : Number(v)
  row.costPrice = n != null && Number.isFinite(n) && n >= 0 ? Math.round(n * 1000000) / 1000000 : null
}

function removeSerial(row, s) {
  row.serials = row.serials.filter((x) => x !== s)
  // 撤销最后一个序列号后回到未盘点，盘零须点「盘点为 0」
  if (!row.serials.length) row.actualQty = null
}

/** 保存的明细：没有录入数量的盘盈行不保存 */
function buildItems() {
  return items.value
    .filter((r) => !r.added || actualOf(r) != null)
    .map((r) => ({
      materialId: r.materialId, locationId: r.locationId || null, batchNo: r.batchNo || null, actualQty: actualOf(r),
      serialNos: r.serialEnabled === 1 && r.serials.length ? r.serials.join(',') : null, remark: r.remark || null,
      // 原样带回已填写的成本价（在电脑端填写的也保留），只对盘盈生效
      costPrice: r.costPrice ?? null
    }))
}

async function save() {
  const noBatch = items.value.find((r) => r.added && actualOf(r) != null && r.batchEnabled === 1 && !r.batchNo)
  if (noBatch) {
    filter.value = 'all'
    onlyCurrent.value = false
    focusRow(noBatch)
    return uni.showToast({ title: t('wms.check.inputGainBatch', { name: noBatch.materialName }), icon: 'none' })
  }
  const c = check.value
  saving.value = true
  try {
    await runAction(
      () =>
        updateCheck(c.id, {
          warehouseId: c.warehouseId,
          bizDate: c.bizDate,
          remark: c.remark,
          freeze: c.freeze === true || c.freeze === 1,
          items: buildItems()
        }),
      { success: t('wms.check.saved'), then: () => selectCheck(c.id) }
    )
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss">
@import '../mobile.scss';

.ck-hint {
  padding: 24rpx 32rpx 0;
  font-size: 26rpx;
  color: $l-text-3;
}
.ck-no {
  margin-top: 4rpx;
  font-size: 26rpx;
  color: $l-text-3;
}
.ck-name {
  margin-top: 16rpx;
}
.ck-book {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  &__label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__value {
    margin: 0 8rpx;
    font-size: 36rpx;
    font-weight: 600;
    font-family: $l-num;
  }
}
.ck-serial-count {
  flex-shrink: 0;
  font-size: 30rpx;
  font-weight: 600;
  font-family: $l-num;
}
</style>
