<template>
  <view>
    <l-empty v-if="disabled" icon="lock" :text="t('trade.purchase.disabled')" />
    <block v-else>
      <!-- 供应商、仓库；其余不常改的字段在「更多信息」中，这里显示摘要 -->
      <view class="td-head">
        <view class="td-head__row">
          <view class="td-head__cell td-head__cell--main" @click="sheet.open('supplier')">
            <view class="td-head__label"><text>{{ t('trade.purchase.supplier') }}</text><l-icon name="chevron-down" :size="26" color="#8893a5" /></view>
            <view class="td-head__value" :class="{ 'td-head__value--empty': !supplier }">{{ supplier ? supplier.name : t('trade.purchase.sheet.supplier') }}</view>
          </view>
          <picker class="td-head__cell" :range="warehouses" range-key="name" :value="warehouseIndex" @change="changeWarehouse">
            <view class="td-head__label"><text>{{ t('wms.common.warehouse') }}</text><l-icon name="chevron-down" :size="26" color="#8893a5" /></view>
            <view class="td-head__value" :class="{ 'td-head__value--empty': !warehouseName }">{{ warehouseName || t('trade.form.pickWarehouse') }}</view>
          </picker>
        </view>
        <view class="td-head__more" @click="moreOpen = true">
          <text>{{ t('trade.form.more') }}</text>
          <text class="td-head__summary">{{ moreSummary }}</text>
          <l-icon name="chevron-right" :size="30" color="#b6bfcc" />
        </view>
      </view>

      <!-- 商品：扫码（物料条码、包装条码、库位条码、序列号）、输入或从列表选择 -->
      <view class="td-scan">
        <view class="td-scan__row">
          <view class="td-scan__input"><l-scan-input :placeholder="t('trade.form.scanLocationPh')" @scan="onScan" /></view>
          <view class="td-scan__pick" @click="sheet.open('material')">
            <l-icon name="package-search" :size="38" color="#1677ff" />
            <text>{{ t('trade.form.pick') }}</text>
          </view>
        </view>
        <view v-if="currentLocation" class="pur__location">
          <l-icon name="map-pin" :size="30" color="#1677ff" />
          <text class="pur__location-text">{{ t('wms.common.currentLocationN', { code: currentLocation.code }) }}</text>
          <view class="pur__location-clear" @click="currentLocation = null"><l-icon name="x" :size="30" color="#8893a5" /></view>
        </view>
        <view v-if="tip.text" class="td-scan__tip" :class="{ 'td-scan__tip--fail': !tip.ok }">
          <l-icon :name="tip.ok ? 'circle-check' : 'circle-alert'" :size="32" :color="tip.ok ? '#0b7d4f' : '#c62f34'" />
          <text class="td-scan__text">{{ tip.text }}</text>
        </view>
      </view>

      <l-empty v-if="!rows.length" icon="scan-barcode" :text="t('trade.purchase.emptyRows')">
        <button class="l-btn l-btn--ghost td-pick" @click="sheet.open('material')">{{ t('trade.purchase.sheet.material') }}</button>
      </l-empty>
      <view v-else class="td-card">
        <view class="td-card__head">
          <text>{{ t('trade.form.goods') }}</text>
          <text class="td-card__count">{{ countText }}</text>
        </view>
        <PurchaseRow
          v-for="row in rows"
          :key="row.key"
          :row="row"
          :active="row === activeRow"
          :locations="locRange"
          @activate="activeRow = row"
          @remove="removeRow(row)"
          @remove-serial="(s) => removeSerial(row, s)"
          @changed="fillPrices([row])"
        />
      </view>

      <view class="l-footer-space" :class="{ 'td-footer-space--stack': modes.length > 1 }" />
      <view class="l-footer" :class="{ 'td-footer--stack': modes.length > 1 }">
        <view class="td-total">
          <view class="td-total__line">
            <text>{{ t('trade.purchase.payable') }}</text>
            <text class="td-total__amount">¥{{ money(totalAmount) }}</text>
          </view>
          <view v-if="rows.length" class="td-total__sub">{{ countText }}</view>
        </view>
        <!-- 保存方式：保存即审核，或存草稿 / 保存并审核（业务参数「进销存单据先存草稿」） -->
        <button
          v-for="m in modes"
          :key="m.mode"
          class="l-btn"
          :class="{ 'l-btn--ghost': m.ghost }"
          :loading="saving === m.mode"
          :disabled="!!saving || !rows.length"
          @click="submit(m.mode)"
        >
          {{ m.mode === 'post' && modes.length === 1 ? t('trade.purchase.submit') : m.label }}
        </button>
      </view>
    </block>

    <MorePopup
      v-model:show="moreOpen"
      v-model:remark="remark"
      :biz-date="bizDate"
      :date-label="t('trade.purchase.bizDate')"
      :kinds="invoiceKindChoices"
      :kind-index="invoiceKindIndex"
      @date="changeDate"
      @kind="changeInvoiceKind"
    />
    <SearchSheet
      :open="!!sheet.type"
      :title="sheet.type ? t(`trade.purchase.sheet.${sheet.type}`) : ''"
      :items="sheet.items"
      :loading="sheet.loading"
      :has-more="sheet.hasMore"
      :initial="sheet.initial"
      :selected-id="supplier ? supplier.id : null"
      :thumb="sheet.type === 'material'"
      :multiple="sheet.type === 'material'"
      :counts="pickedCounts"
      @search="(k) => sheet.search(k)"
      @more="sheet.more()"
      @select="selectSheet"
      @close="sheet.close()"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OPTION_PAGE_SIZE, defaultPrices, locationOptions, materialOptions, warehouseOptions } from '@/api/wms'
import { supplierOptions } from '@/api/trade'
import { useTitle } from '@/composables/useTitle'
import { bizRule, loadBizRules } from '@/store/bizRules'
import { ensureLogin } from '@/utils/session'
import { money, qty, today } from '@/utils/format'
import { fillPutaway, locationRange, qty4, resolveScan, rowKey, useScanQueue, useScanTip } from '../mobile'
import { addBaseQty, basePrice, baseQty, lineAmount, ratioOf, useUnits } from '../sale/lines'
import { loadMaterials, partnerItems, useSheet } from '../components/useSheet'
import { useInvoiceKind } from '../components/useInvoiceKind'
import { saveModes, saveTrade } from '../tradeSave'
import PurchaseRow from './PurchaseRow.vue'
import MorePopup from '../components/MorePopup.vue'
import SearchSheet from '../components/SearchSheet.vue'

/**
 * 快速入库：采购入库直接开单（不引用采购订单，与 Web 端采购入库「直接开单」相同的接口 POST /scm/purchaseIn）。
 * 选供应商、仓库，扫码或搜索商品，含税单价按 /scm/pricing/default（合同价 → 供货价 → 最近进价 → 参考成本价）带出；
 * 物料有辅助单位时可选录入单位（扫包装条码默认该单位），提交时折算为基本单位；批次物料必须填批次号，序列号物料扫描序列号；
 * 库位可选（扫库位条码设为当前库位），不选的按上架策略推荐。业务参数 scm.directDoc.enabled 关闭时不可用
 */
const { t } = useI18n()
useTitle('trade.entry.purchase')
const tip = useScanTip()
const WAREHOUSE_KEY = 'lemon_mp_purchase_warehouse'
const KIND = 'purchaseIn'

const disabled = ref(false)
const modes = ref(saveModes(KIND))
const supplier = ref(null)
const warehouses = ref([])
const warehouseId = ref(null)
const locations = ref([])
const currentLocation = ref(null)
const bizDate = ref(today())
const remark = ref('')
const rows = ref([])
const activeRow = ref(null)
const units = useUnits()
const saving = ref('')
/** 「更多信息」弹层：日期、发票类型、备注 */
const moreOpen = ref(false)
const { invoiceKind, invoiceKindChoices, invoiceKindIndex, newRowTaxRate, changeInvoiceKind } = useInvoiceKind(rows)

const warehouseIndex = computed(() => Math.max(0, warehouses.value.findIndex((w) => w.id === warehouseId.value)))
const warehouseName = computed(() => warehouses.value.find((w) => w.id === warehouseId.value)?.name)
const locRange = computed(() => locationRange(locations.value, t('wms.receive.locationPh')))
const totalAmount = computed(() => Math.round(rows.value.reduce((s, r) => s + lineAmount(r), 0) * 100) / 100)
/** 种数、件数（基本单位） */
const countText = computed(() => t('trade.form.count', { n: rows.value.length, qty: qty(rows.value.reduce((s, r) => s + baseQty(r), 0)) }))
/** 「更多信息」的摘要：日期和已填写的字段 */
const moreSummary = computed(() =>
  [bizDate.value, invoiceKind.value && invoiceKindChoices.value[invoiceKindIndex.value].label, remark.value].filter(Boolean).join(' · ')
)

onLoad(async () => {
  if (!(await ensureLogin())) return
  await loadBizRules(['scm.directDoc.enabled', 'scm.tradeDoc.draft', 'scm.defaultTaxRate'])
  disabled.value = bizRule('scm.directDoc.enabled', true) === false
  modes.value = saveModes(KIND)
  if (disabled.value) return
  warehouses.value = (await warehouseOptions().catch(() => [])) || []
  const saved = uni.getStorageSync(WAREHOUSE_KEY)
  warehouseId.value = warehouses.value.find((w) => w.id === saved)?.id || (warehouses.value.length === 1 ? warehouses.value[0].id : null)
  loadLocations()
})

async function loadLocations() {
  const id = warehouseId.value
  locations.value = []
  currentLocation.value = null
  rows.value.forEach((r) => (r.locationId = null))
  const list = id ? (await locationOptions(id).catch(() => [])) || [] : []
  // 连续切换仓库时只采用当前仓库的库位
  if (id === warehouseId.value) locations.value = list
}

function changeWarehouse(e) {
  const id = warehouses.value[e.detail.value]?.id || null
  if (id === warehouseId.value) return
  warehouseId.value = id
  uni.setStorageSync(WAREHOUSE_KEY, id)
  loadLocations()
}

function changeDate(date) {
  bizDate.value = date
  refreshPrices()
}

// ---------------------------------------------------------------- 供应商 / 商品搜索弹层（分页）
const sheet = useSheet({
  async supplier(keyword, page) {
    const list = (await supplierOptions(keyword, page).catch(() => [])) || []
    return { items: partnerItems(list), hasMore: list.length >= OPTION_PAGE_SIZE }
  },
  material: loadMaterials
})
/** 选择商品时显示已加入的数量 */
const pickedCounts = computed(() => Object.fromEntries(rows.value.map((r) => [r.materialId, `${qty(r.qty)} ${r.unitName || r.unit || ''}`])))

/** 选择商品后弹层不关闭，可连续添加（序列号物料关闭，接着扫描序列号） */
function selectSheet(item) {
  if (sheet.type === 'material') {
    addMaterial(item.raw, 1)
    if (item.raw.serialEnabled === 1) sheet.close()
    return
  }
  sheet.close()
  supplier.value = item?.raw || null
  refreshPrices()
}

// ---------------------------------------------------------------- 明细
/** 扫码：库位条码（设为当前库位）→ 物料条码 / 包装条码 → 当前序列号物料的序列号 → 按编码、名称搜索 */
const onScan = useScanQueue(async (code) => {
  const scanRow = activeRow.value
  const wh = warehouseId.value
  const hit = await resolveScan(code, locations.value)
  if (hit.type === 'location') {
    // 查询期间换了仓库
    if (warehouseId.value !== wh) return
    currentLocation.value = hit.location
    if (activeRow.value && !activeRow.value.locationId) activeRow.value.locationId = hit.location.id
    return tip.show(t('wms.common.currentLocationN', { code: hit.location.code }))
  }
  if (hit.type === 'material') return addMaterial(hit.material, hit.ratio, hit.unit)
  // 查询条码失败（断网等）时不能当作序列号录入
  if (hit.failed) return tip.show(t('wms.common.scanNetwork', { code }), false)
  // 查询期间选中了其他行：序列号仍属于扫码时的行
  const row = scanRow && rows.value.includes(scanRow) ? scanRow : activeRow.value
  if (row?.serialEnabled === 1) {
    if (rows.value.some((r) => r.serials.includes(code))) return tip.show(t('wms.common.serialScanned', { code }), false)
    row.serials.push(code)
    row.qty = row.serials.length
    fillPrices([row])
    return tip.show(t('wms.common.serialAdded', { name: row.materialName, code, n: row.serials.length }))
  }
  const list = (await materialOptions(code).catch(() => [])) || []
  const exact = list.find((m) => m.code === code)
  if (exact || list.length === 1) return addMaterial(exact || list[0], 1)
  if (!list.length) return tip.show(t('wms.common.unknownCode', { code }), false)
  sheet.open('material', code)
})

/** 加入商品：已有该商品（且未分批次）时累加数量；扫包装条码新增的行默认按该包装单位录入 */
function addMaterial(m, ratio = 1, packUnit) {
  let row = rows.value.find((r) => r.materialId === m.id)
  if (row) {
    if (m.serialEnabled !== 1) addBaseQty(row, ratio)
  } else {
    const pack = m.serialEnabled !== 1 && packUnit && packUnit !== m.unit && ratio !== 1
    row = {
      key: rowKey(), materialId: m.id, materialCode: m.code, materialName: m.name, spec: m.spec, unit: m.unit, imageUrl: m.imageUrl,
      batchEnabled: m.batchEnabled, serialEnabled: m.serialEnabled, qty: m.serialEnabled === 1 ? 0 : ratio, price: null,
      taxRate: newRowTaxRate(), unitName: null, unitRatio: 1, units: [], priceSource: null, priceAuto: true,
      locationId: currentLocation.value?.id || null, batchNo: '', expiryDate: null, serials: [],
      ...(pack ? { qty: 1, unitName: packUnit, unitRatio: ratio } : {})
    }
    rows.value.push(row)
    row = rows.value[rows.value.length - 1]
    units.attach(row)
  }
  activeRow.value = row
  fillPrices([row])
  if (m.serialEnabled === 1) return tip.show(t('wms.common.scanSerial', { name: m.name }))
  const added = `${qty(ratio)} ${m.unit || ''}${ratio !== 1 && packUnit ? ` (1 ${packUnit})` : ''}`
  tip.show(t('wms.sale.added', { name: row.materialName, qty: added, total: `${qty(row.qty)} ${row.unitName || row.unit || ''}` }))
}

function removeRow(row) {
  rows.value = rows.value.filter((r) => r !== row)
  if (activeRow.value === row) activeRow.value = null
}

function removeSerial(row, s) {
  row.serials = row.serials.filter((x) => x !== s)
  row.qty = row.serials.length
}

/** 换往来单位、日期后，之前自动带出的单价、税率作废：没有新价格时须重新填写；手工改过的单价保留 */
function refreshPrices() {
  rows.value.filter((r) => r.priceAuto && !r.gift).forEach((r) => Object.assign(r, { price: null, priceSource: null, taxRate: newRowTaxRate() }))
  return fillPrices(rows.value)
}

/** 按供应商、日期、数量带出默认进价（只覆盖没有手工改过的单价） */
async function fillPrices(list) {
  const targets = list.filter((r) => r.priceAuto)
  if (!targets.length) return
  // 连续点数量步进时只采用每行最后一次查询的结果
  const seqs = targets.map((r) => (r.priceSeq = (r.priceSeq || 0) + 1))
  const res = await defaultPrices({
    kind: 'PURCHASE',
    partnerId: supplier.value?.id,
    materialIds: targets.map((r) => r.materialId),
    qtys: targets.map((r) => baseQty(r) || ratioOf(r)),
    date: bizDate.value
  }).catch(() => [])
  targets.forEach((r, i) => {
    const p = res?.[i]?.materialId === r.materialId ? res[i] : (res || []).find((x) => x.materialId === r.materialId)
    if (!r.priceAuto || r.priceSeq !== seqs[i]) return
    r.price = p?.price == null ? null : qty4(Number(p.price) * ratioOf(r))
    if (invoiceKind.value) r.taxRate = newRowTaxRate()
    else if (p?.taxRate != null) r.taxRate = Number(p.taxRate)
    r.priceSource = p?.price == null ? null : p.source
  })
}

// ---------------------------------------------------------------- 保存
function toast(title) {
  uni.showToast({ title, icon: 'none' })
}

/** mode：draft 存草稿 / post 保存并审核（见 tradeSave.js） */
async function submit(mode) {
  /** 提示并选中有问题的行 */
  const failRow = (r, title) => {
    activeRow.value = r
    toast(title)
  }
  if (!supplier.value) {
    sheet.open('supplier')
    return toast(t('trade.purchase.selectSupplier'))
  }
  if (!warehouseId.value) return toast(t('wms.common.selectWarehouseFirst'))
  for (const r of rows.value) {
    if (!(baseQty(r) > 0)) return failRow(r, t('wms.sale.inputQty', { name: r.materialName }))
    if (r.price == null) return failRow(r, t('wms.sale.inputPrice', { name: r.materialName }))
    if (r.batchEnabled === 1 && !r.batchNo) return failRow(r, t('wms.common.inputBatch', { name: r.materialName }))
  }
  saving.value = mode
  try {
    // 开单期间包装换算可能被修改：核对后再保存，变了的行弹窗列出，由用户核对数量后重新保存
    let changed
    try {
      changed = await units.changedRow(rows.value)
    } catch {
      return toast(t('wms.sale.unitCheckFailed'))
    }
    if (changed) {
      activeRow.value = changed
      return fillPrices(rows.value)
    }
    await saveTrade(
      KIND,
      mode,
      async () => {
        // 没有选库位的按上架策略推荐（默认库位 → 同批次 → 同物料 → 空库位）
        await fillPutaway(warehouseId.value, rows.value)
        return {
          partnerId: supplier.value.id,
          warehouseId: warehouseId.value,
          bizDate: bizDate.value,
          remark: remark.value || null,
          invoiceKind: invoiceKind.value || null,
          items: rows.value.map((r) => ({
            materialId: r.materialId,
            qty: baseQty(r),
            price: basePrice(r),
            taxRate: r.taxRate,
            unitName: r.unitName || null,
            locationId: r.locationId || null,
            batchNo: r.batchEnabled === 1 ? r.batchNo : null,
            expiryDate: r.batchEnabled === 1 ? r.expiryDate || null : null,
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

/** 保存后清空明细，保留供应商、仓库，便于连续开单 */
function reset() {
  rows.value = []
  activeRow.value = null
  remark.value = ''
  tip.text = ''
}
</script>

<style lang="scss">
@import '../components/trade.scss';

.pur {
  /* 当前库位：之后加入的商品放到这个库位 */
  &__location {
    display: flex;
    align-items: center;
    margin: 0 24rpx 16rpx;
    padding-left: 20rpx;
    border-radius: $l-radius-m;
    font-size: 26rpx;
    color: #0b5cd6;
    background: $l-primary-soft;
  }
  &__location-text {
    flex: 1;
    min-width: 0;
    margin-left: 12rpx;
  }
  &__location-clear {
    padding: 21rpx 24rpx;
  }
}
</style>
