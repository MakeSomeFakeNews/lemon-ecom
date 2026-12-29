<template>
  <view>
    <l-empty v-if="disabled" icon="lock" :text="t('wms.sale.disabled')" />
    <block v-else>
      <!-- 客户、仓库；其余不常改的字段在「更多信息」中，这里显示摘要 -->
      <view class="td-head">
        <view class="td-head__row">
          <view class="td-head__cell td-head__cell--main" @click="sheet.open('customer')">
            <view class="td-head__label"><text>{{ t('wms.sale.customer') }}</text><l-icon name="chevron-down" :size="26" color="#8893a5" /></view>
            <view class="td-head__value" :class="{ 'td-head__value--empty': !customer }">{{ customer ? customer.name : t('wms.sale.sheet.customer') }}</view>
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

      <!-- 商品：扫码、输入或从列表选择 -->
      <view class="td-scan">
        <view class="td-scan__row">
          <view class="td-scan__input"><l-scan-input :placeholder="t('trade.form.scanPh')" @scan="onScan" /></view>
          <view class="td-scan__pick" @click="sheet.open('material')">
            <l-icon name="package-search" :size="38" color="#1677ff" />
            <text>{{ t('trade.form.pick') }}</text>
          </view>
        </view>
        <view v-if="tip.text" class="td-scan__tip" :class="{ 'td-scan__tip--fail': !tip.ok }">
          <l-icon :name="tip.ok ? 'circle-check' : 'circle-alert'" :size="32" :color="tip.ok ? '#0b7d4f' : '#c62f34'" />
          <text class="td-scan__text">{{ tip.text }}</text>
        </view>
      </view>

      <l-empty v-if="!rows.length" icon="scan-barcode" :text="t('wms.sale.emptyRows')">
        <button class="l-btn l-btn--ghost td-pick" @click="sheet.open('material')">{{ t('wms.sale.sheet.material') }}</button>
      </l-empty>
      <view v-else class="td-card">
        <view class="td-card__head">
          <text>{{ t('trade.form.goods') }}</text>
          <text class="td-card__count">{{ countText }}</text>
        </view>
        <SaleRow
          v-for="row in rows"
          :key="row.key"
          :row="row"
          :active="row === activeRow"
          :line-warehouse="lineWarehouse"
          :warehouses="warehouses"
          :warehouse-id="rowWarehouse(row)"
          :promo-line="promoLine(row)"
          @activate="activeRow = row"
          @remove="removeRow(row)"
          @remove-serial="(s) => removeSerial(row, s)"
          @reference="openReference(row)"
          @changed="fillPrices([row])"
          @warehouse="reloadSlots(row)"
        />
        <!-- 买赠赠品：按促销预览自动带出，可选仓库、库位批次；明细可选仓库时可拆成多行从不同仓库出（数量合计等于赠品数量） -->
        <SaleRow
          v-for="row in giftRows"
          :key="row.key"
          :row="row"
          :active="row === activeRow"
          :line-warehouse="lineWarehouse"
          :warehouses="warehouses"
          :warehouse-id="rowWarehouse(row)"
          :gift-split="giftGroup(row).length > 1"
          :gift-first="giftGroup(row)[0] === row"
          @activate="activeRow = row"
          @remove="removeGiftSplit(row)"
          @remove-serial="(s) => removeSerial(row, s)"
          @split="splitGift(row)"
          @gift-qty="(v) => changeGiftQty(row, v)"
          @warehouse="reloadSlots(row)"
        />
      </view>

      <!-- 合计、整单优惠 / 抹零 -->
      <view v-if="rows.length" class="td-card td-card--pad">
        <view class="td-cell">
          <text class="td-cell__label">{{ t('trade.form.goodsTotal') }}</text>
          <text class="td-cell__value td-cell__value--strong">{{ money(totalAmount) }}</text>
        </view>
        <view v-if="promoDiscount > 0" class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.promoTotal') }}</text>
          <text class="td-cell__value td-cell__value--strong td-cell__value--good">-{{ money(promoDiscount) }}</text>
        </view>
        <view class="td-cell">
          <text class="td-cell__label">{{ t('wms.sale.wholeDiscount') }}</text>
          <input class="td-cell__input" :value="wholeDiscount" type="digit" :placeholder="t('wms.sale.wholeDiscountPh')" placeholder-class="l-placeholder" @blur="onDiscount" />
        </view>
        <view class="td-rounds">
          <text v-if="wholeDiscount" class="td-rounds__item td-rounds__item--clear" @click="wholeDiscount = null">{{ t('wms.common.clear') }}</text>
          <text class="td-rounds__item" @click="roundDown(0.1)">{{ t('wms.sale.roundFen') }}</text>
          <text class="td-rounds__item" @click="roundDown(1)">{{ t('wms.sale.roundJiao') }}</text>
          <text class="td-rounds__item" @click="roundDown(10)">{{ t('wms.sale.roundYuan') }}</text>
        </view>
      </view>

      <view class="l-footer-space" :class="{ 'td-footer-space--stack': modes.length > 1 }" />
      <view class="l-footer" :class="{ 'td-footer--stack': modes.length > 1 }">
        <view class="td-total">
          <view class="td-total__line">
            <text>{{ t('wms.sale.payable') }}</text>
            <text class="td-total__amount">¥{{ money(payable) }}</text>
          </view>
          <view v-if="rows.length" class="td-total__sub">{{ footerSub }}</view>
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
          {{ m.mode === 'post' && modes.length === 1 ? t('wms.sale.submit') : m.label }}
        </button>
      </view>
    </block>

    <MorePopup
      v-model:show="moreOpen"
      v-model:remark="remark"
      :biz-date="bizDate"
      :date-label="t('wms.sale.bizDate')"
      :kinds="invoiceKindChoices"
      :kind-index="invoiceKindIndex"
      @date="changeDate"
      @kind="changeInvoiceKind"
    >
      <view class="td-cell" @click="sheet.open('salesman')">
        <text class="td-cell__label">{{ t('wms.sale.salesman') }}</text>
        <text class="td-cell__value" :class="{ 'td-cell__value--muted': !salesman }">{{ salesman ? salesman.title : t('wms.sale.salesmanDefault') }}</text>
        <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
      </view>
      <template #after>
        <SaleFreight :freight="freight" @carrier="sheet.open('carrier')" />
      </template>
    </MorePopup>
    <SearchSheet
      :open="!!sheet.type"
      :title="sheetTitle"
      :items="sheet.items"
      :loading="sheet.loading"
      :has-more="sheet.hasMore"
      :initial="sheet.initial"
      :empty-option="sheetEmptyOption"
      :selected-id="sheetSelectedId"
      :thumb="sheet.type === 'material'"
      :multiple="sheet.type === 'material'"
      :counts="pickedCounts"
      @search="(k) => sheet.search(k)"
      @more="sheet.more()"
      @select="selectSheet"
      @close="sheet.close()"
    />
    <PriceRefSheet ref="refSheet" @pick="pickPrice" />
  </view>
</template>

<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { OPTION_PAGE_SIZE, carrierOptions, customerOptions, defaultPrices, materialOptions, warehouseOptions } from '@/api/wms'
import { pageIdentityUsers } from '@/api/workflow'
import { useTitle } from '@/composables/useTitle'
import { bizRule, loadBizRules } from '@/store/bizRules'
import { ensureLogin } from '@/utils/session'
import { money, qty, today } from '@/utils/format'
import { qty4, resolveScan, rowKey, useScanQueue, useScanTip } from '../mobile'
import { addBaseQty, basePrice, baseQty, lineAmount, loadSlots, overStock, ratioOf, useUnits } from './lines'
import { useGiftRows } from './gifts'
import { useFreight } from './freight'
import SaleRow from './SaleRow.vue'
import SaleFreight from './SaleFreight.vue'
import MorePopup from '../components/MorePopup.vue'
import SearchSheet from '../components/SearchSheet.vue'
import PriceRefSheet from '../components/PriceRefSheet.vue'
import { FreightSettle } from '@web/constants/enums'
import { loadMaterials, partnerItems, useSheet } from '../components/useSheet'
import { useInvoiceKind } from '../components/useInvoiceKind'
import { saveModes, saveTrade } from '../tradeSave'

/**
 * 快速开单：销售出库直接开单（不引用订单，与 Web 端销售出库「直接开单」相同的接口 POST /scm/salesOut）。
 * 选客户、仓库、业务员（默认客户负责人，没有时为本人），扫码或搜索商品，单价按 /scm/pricing/default 带出（可查看价格参考），
 * 每行按先到期先出自动选择库位 / 批次，序列号物料扫描序列号；可录入整单优惠或抹零。
 * 物料有辅助单位时每行可选录入单位（扫包装条码时默认该包装单位），提交时折算为基本单位；
 * 业务参数 scm.salesOut.lineWarehouse 开启时每行可另选仓库（为空取表头仓库）；
 * 买赠促销的赠品按促销预览自动带出（单价 0，数量不能改，可选仓库、库位批次）。业务参数 scm.directDoc.enabled 关闭时不可用
 */
const { t } = useI18n()
useTitle('wms.entry.quickSale')
const tip = useScanTip()
const WAREHOUSE_KEY = 'lemon_mp_sale_warehouse'

const disabled = ref(false)
/** 保存按钮（saveModes） */
const modes = ref(saveModes('salesOut'))
const customer = ref(null)
const salesman = ref(null)
const warehouses = ref([])
const warehouseId = ref(null)
const bizDate = ref(today())
const remark = ref('')
const rows = ref([])
const activeRow = ref(null)
const units = useUnits()
const wholeDiscount = ref(null)
/** 正在保存的方式（draft / post），空为没有在保存 */
const saving = ref('')
/** 「更多信息」弹层：业务员、日期、发票类型、备注、运费 */
const moreOpen = ref(false)
const { freight, check: checkFreight, payload: freightPayload, reset: resetFreight } = useFreight()
const { invoiceKind, invoiceKindChoices, invoiceKindIndex, newRowTaxRate, changeInvoiceKind } = useInvoiceKind(rows)

const warehouseIndex = computed(() => Math.max(0, warehouses.value.findIndex((w) => w.id === warehouseId.value)))
const warehouseName = computed(() => warehouses.value.find((w) => w.id === warehouseId.value)?.name)
/** 业务参数：销售出库明细可选仓库（默认开启，与后端一致） */
const lineWarehouse = computed(() => bizRule('scm.salesOut.lineWarehouse', true) === true)
onLoad(async () => {
  if (!(await ensureLogin())) return
  await loadBizRules(['scm.directDoc.enabled', 'scm.salesOut.lineWarehouse', 'scm.tradeDoc.draft', 'scm.defaultTaxRate'])
  disabled.value = bizRule('scm.directDoc.enabled', true) === false
  modes.value = saveModes('salesOut')
  if (disabled.value) return
  warehouses.value = (await warehouseOptions().catch(() => [])) || []
  const saved = uni.getStorageSync(WAREHOUSE_KEY)
  warehouseId.value = warehouses.value.find((w) => w.id === saved)?.id || (warehouses.value.length === 1 ? warehouses.value[0].id : null)
})

/** 买赠的赠品行（由促销预览生成，可拆分）；newRow、reloadSlots 是函数声明，可以先引用 */
const { giftRows, applyGifts, giftGroup, splitGift, changeGiftQty, removeGiftSplit, mismatchRow } = useGiftRows({ newRow, reloadSlots, activeRow })

// ---------------------------------------------------------------- 表头
/** 本行实际出库的仓库：明细仓库，为空（或参数关闭）取表头仓库 */
const rowWarehouse = (row) => (lineWarehouse.value && row.warehouseId) || warehouseId.value

/** 重新加载库位批次；仓库变了时清空已扫的序列号 */
function reloadSlots(row) {
  loadSlots(row, rowWarehouse(row))
}

function changeWarehouse(e) {
  const id = warehouses.value[e.detail.value]?.id || null
  if (id === warehouseId.value) return
  warehouseId.value = id
  uni.setStorageSync(WAREHOUSE_KEY, id)
  // 沿用表头仓库的行：库位批次、序列号跟着换
  allRows().filter((r) => !(lineWarehouse.value && r.warehouseId)).forEach((r) => {
    clearSerials(r)
    reloadSlots(r)
  })
}

function changeDate(date) {
  bizDate.value = date
  refreshPrices()
}

const allRows = () => [...rows.value, ...giftRows.value]

/** 「更多信息」的摘要：日期和已填写的字段 */
const moreSummary = computed(() =>
  [
    bizDate.value,
    salesman.value?.title,
    invoiceKind.value && invoiceKindChoices.value[invoiceKindIndex.value].label,
    freight.amount > 0 && t('trade.form.freightN', { amount: money(freight.amount) }),
    remark.value
  ]
    .filter(Boolean)
    .join(' · ')
)

// 客户 / 业务员 / 商品 / 承运商的搜索弹层
const sheet = useSheet({
  async customer(keyword, page) {
    const list = (await customerOptions(keyword, page).catch(() => [])) || []
    return { items: partnerItems(list), hasMore: list.length >= OPTION_PAGE_SIZE }
  },
  async salesman(keyword, page) {
    const res = await pageIdentityUsers({ current: page, size: OPTION_PAGE_SIZE, username: keyword || undefined }).catch(() => null)
    return {
      items: (res?.records || []).map((u) => ({ id: u.id, title: u.nickname || u.username, sub: [u.username, u.deptName].filter(Boolean).join(' · ') })),
      hasMore: page * OPTION_PAGE_SIZE < (res?.total || 0)
    }
  },
  async carrier(keyword, page) {
    const list = (await carrierOptions(keyword, page).catch(() => null))?.options || []
    return { items: partnerItems(list), hasMore: list.length >= OPTION_PAGE_SIZE }
  },
  material: loadMaterials
})
const sheetTitle = computed(() => {
  if (!sheet.type) return ''
  return sheet.type === 'carrier' ? t('wms.sale.freightCarrier') : t(`wms.sale.sheet.${sheet.type}`)
})
/** 可以不选的：业务员取默认，运费现付时承运商可不填 */
const sheetEmptyOption = computed(() => {
  if (sheet.type === 'salesman') return t('wms.sale.salesmanDefault')
  return sheet.type === 'carrier' && freight.settle === FreightSettle.CASH ? t('wms.sale.freightNoCarrier') : ''
})
const sheetSelectedId = computed(() => ({ customer: customer.value?.id, salesman: salesman.value?.id, carrier: freight.carrier?.id })[sheet.type] ?? null)
/** 选择商品时显示已加入的数量 */
const pickedCounts = computed(() => Object.fromEntries(rows.value.map((r) => [r.materialId, `${qty(r.qty)} ${r.unitName || r.unit || ''}`])))

/** 选择商品后弹层不关闭，可连续添加（序列号物料关闭，接着扫描序列号） */
function selectSheet(item) {
  const type = sheet.type
  if (type === 'material') {
    addMaterial(item.raw, 1)
    if (item.raw.serialEnabled === 1) sheet.close()
    return
  }
  sheet.close()
  if (type === 'customer') {
    customer.value = item?.raw || null
    refreshPrices()
  } else if (type === 'salesman') {
    salesman.value = item
  } else if (type === 'carrier') {
    freight.carrier = item
  }
}

// ---------------------------------------------------------------- 明细
/** 扫码：物料条码 / 包装条码（按换算比例累加）；序列号物料选中后扫描序列号；都不是时按编码、名称搜索 */
const onScan = useScanQueue(async (code) => {
  const scanRow = activeRow.value
  const hit = await resolveScan(code)
  if (hit.type === 'material') return addMaterial(hit.material, hit.ratio, hit.unit)
  // 查询条码失败（断网等）时不能当作序列号录入
  if (hit.failed) return tip.show(t('wms.common.scanNetwork', { code }), false)
  // 查询期间选中了其他行：序列号仍属于扫码时的行
  const row = scanRow && allRows().includes(scanRow) ? scanRow : activeRow.value
  if (row?.serialEnabled === 1) {
    if (allRows().some((r) => r.serials.includes(code))) return tip.show(t('wms.common.serialScanned', { code }), false)
    // 赠品的数量由促销决定，序列号不能超过赠品数量
    if (row.gift && row.serials.length >= Number(row.qty)) return tip.show(t('wms.sale.giftSerialFull', { name: row.materialName }), false)
    row.serials.push(code)
    if (!row.gift) {
      row.qty = row.serials.length
      fillPrices([row])
    }
    return tip.show(t('wms.common.serialAdded', { name: row.materialName, code, n: row.serials.length }))
  }
  const list = (await materialOptions(code).catch(() => [])) || []
  const exact = list.find((m) => m.code === code)
  if (exact || list.length === 1) return addMaterial(exact || list[0], 1)
  if (!list.length) return tip.show(t('wms.common.unknownCode', { code }), false)
  // 多个候选：打开搜索弹层选择
  sheet.open('material', code)
})

/** 新的明细行（qty、price 为所选单位的数量、单价） */
function newRow(m, extra) {
  return {
    key: rowKey(), materialId: m.id, materialCode: m.code, materialName: m.name, spec: m.spec, unit: m.unit, imageUrl: m.imageUrl,
    batchEnabled: m.batchEnabled, serialEnabled: m.serialEnabled, qty: 0, price: null, taxRate: newRowTaxRate(),
    unitName: null, unitRatio: 1, units: [], warehouseId: null,
    priceSource: null, priceAuto: true, slots: [], slotIndex: 0, slotsLoading: false, serials: [], gift: false,
    ...extra
  }
}

/**
 * 加入商品：已有该商品时累加数量（换算到该行的录入单位）；
 * 扫包装条码新增的行默认按该包装单位录入（序列号物料只按基本单位）
 *
 * @param ratio    本次增加的基本单位数量（包装条码为换算率）
 * @param packUnit 包装单位
 */
function addMaterial(m, ratio = 1, packUnit) {
  let row = rows.value.find((r) => r.materialId === m.id)
  if (row) {
    // 序列号物料的数量 = 扫描的序列号个数
    if (m.serialEnabled !== 1) addBaseQty(row, ratio)
  } else {
    const pack = m.serialEnabled !== 1 && packUnit && packUnit !== m.unit && ratio !== 1
    rows.value.push(newRow(m, pack ? { qty: 1, unitName: packUnit, unitRatio: ratio } : { qty: m.serialEnabled === 1 ? 0 : ratio }))
    row = rows.value[rows.value.length - 1]
    reloadSlots(row)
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

function clearSerials(row) {
  row.serials = []
  if (row.serialEnabled === 1 && !row.gift) row.qty = 0
}

function removeSerial(row, s) {
  row.serials = row.serials.filter((x) => x !== s)
  if (!row.gift) row.qty = row.serials.length
}

// ---------------------------------------------------------------- 单价：默认价、价格参考（含税、基本单位，按行的录入单位折算）
/** 换往来单位、日期后，之前自动带出的单价、税率作废：没有新价格时须重新填写；手工改过的单价保留 */
function refreshPrices() {
  rows.value.filter((r) => r.priceAuto && !r.gift).forEach((r) => Object.assign(r, { price: null, priceSource: null, taxRate: newRowTaxRate() }))
  return fillPrices(rows.value)
}

/** 按客户、日期、数量带出默认价（只覆盖没有手工改过的单价）；按行返回，同一物料多行时各自按数量匹配起订量 */
async function fillPrices(list) {
  const targets = list.filter((r) => r.priceAuto && !r.gift)
  if (!targets.length || !customer.value) return
  // 连续点数量步进时只采用每行最后一次查询的结果
  const seqs = targets.map((r) => (r.priceSeq = (r.priceSeq || 0) + 1))
  const res = await defaultPrices({
    kind: 'SALES',
    partnerId: customer.value.id,
    materialIds: targets.map((r) => r.materialId),
    qtys: targets.map((r) => baseQty(r) || ratioOf(r)),
    date: bizDate.value
  }).catch(() => [])
  targets.forEach((r, i) => {
    const p = res?.[i]?.materialId === r.materialId ? res[i] : (res || []).find((x) => x.materialId === r.materialId)
    if (!p || !r.priceAuto || r.priceSeq !== seqs[i]) return
    r.price = p.price == null ? null : qty4(Number(p.price) * ratioOf(r))
    // 选了发票类型时税率按发票类型，否则按价格来源的税率
    if (invoiceKind.value) r.taxRate = newRowTaxRate()
    else if (p.taxRate != null) r.taxRate = Number(p.taxRate)
    r.priceSource = p.price == null ? null : p.source
  })
}

const refSheet = ref()
let refRow = null
function openReference(row) {
  refRow = row
  refSheet.value.open({ materialId: row.materialId, materialName: row.materialName, imageUrl: row.imageUrl, partnerId: customer.value?.id })
}
function pickPrice(p) {
  if (!refRow) return
  Object.assign(refRow, { price: qty4(p * ratioOf(refRow)), priceAuto: false, priceSource: null })
}

// ---------------------------------------------------------------- 促销预览（折扣、满减、买赠）、整单优惠
const promo = ref(null)
/** 明细变化后促销预览还没有返回（赠品可能未更新），此时不能保存 */
const promoPending = ref(false)
let promoTimer
let promoSeq = 0
watch(
  () => JSON.stringify([customer.value?.id, bizDate.value, rows.value.map((r) => [r.materialId, baseQty(r), basePrice(r)])]),
  () => {
    clearTimeout(promoTimer)
    const ready = customer.value && rows.value.length && rows.value.every((r) => baseQty(r) > 0 && r.price != null)
    if (!ready || !canPreview()) {
      promoSeq++
      promoPending.value = false
      return setPromo(null)
    }
    promoPending.value = true
    promoTimer = setTimeout(async () => {
      const seq = ++promoSeq
      const res = null
      if (seq !== promoSeq) return
      setPromo(res)
      promoPending.value = false
    }, 500)
  }
)
const promoLine = (row) => {
  const line = promo.value?.lines?.[rows.value.indexOf(row)]
  return line && line.origPrice != null ? line : null
}

/** 促销预览结果；赠品行按预览重建 */
function setPromo(res) {
  promo.value = res
  applyGifts(res?.gifts)
}

/** 本产品没有促销预览接口：录入时不显示赠品，买赠由后端保存时按促销规则计算并自动补上 */
const canPreview = () => false

const totalAmount = computed(() => Math.round(rows.value.reduce((s, r) => s + lineAmount(r), 0) * 100) / 100)
const promoDiscount = computed(() => Number(promo.value?.discountAmount) || 0)
/** 整单优惠的基数：扣除促销优惠后的合计（与 Web 端一致） */
const discountBase = computed(() => Math.round((totalAmount.value - promoDiscount.value) * 100) / 100)
const payable = computed(() => Math.round((discountBase.value - (Number(wholeDiscount.value) || 0)) * 100) / 100)

/** 整单优惠不超过合计；超出、负数时先清空再赋值，保证输入框显示实际采用的金额 */
async function onDiscount(e) {
  const n = Number(e.detail.value) || 0
  const value = n > 0 ? Math.min(Math.round(n * 100) / 100, Math.max(discountBase.value, 0)) : null
  if (value !== n) {
    wholeDiscount.value = null
    await nextTick()
  }
  wholeDiscount.value = value
}

/** 抹零：优惠后合计向下取整到 unit（0.1 / 1 / 10），差额累加到优惠（按分计算避免浮点误差） */
function roundDown(unit) {
  const cents = Math.round(payable.value * 100)
  if (cents <= 0) return
  const off = cents % Math.round(unit * 100)
  if (off) wholeDiscount.value = Math.round((Number(wholeDiscount.value) || 0) * 100 + off) / 100
}

/** 种数、件数（基本单位） */
const countText = computed(() => t('trade.form.count', { n: rows.value.length, qty: qty(rows.value.reduce((s, r) => s + baseQty(r), 0)) }))
const footerSub = computed(() => {
  const off = Math.round((totalAmount.value - payable.value) * 100) / 100
  return off > 0 ? `${countText.value} · ${t('trade.form.discounted', { amount: money(off) })}` : countText.value
})

// ---------------------------------------------------------------- 保存
function toast(title) {
  uni.showToast({ title, icon: 'none' })
}

/** 提交的明细：数量、单价折算为基本单位（unitName 为录入单位，仅显示）；明细仓库只在与表头不同时传 */
function toItem(r, slot = r.slots[r.slotIndex], qtyOverride) {
  const own = lineWarehouse.value && r.warehouseId && r.warehouseId !== warehouseId.value ? r.warehouseId : null
  return {
    materialId: r.materialId,
    qty: qtyOverride ?? baseQty(r),
    price: r.gift ? 0 : basePrice(r),
    taxRate: r.gift ? null : r.taxRate,
    unitName: r.gift ? null : r.unitName || null,
    gift: r.gift || null,
    locationId: slot?.locationId || null,
    batchNo: slot?.batchNo || null,
    warehouseId: own,
    serialNos: r.serialEnabled === 1 ? r.serials.join(',') : null
  }
}

/**
 * 赠品行：所选库位批次不够时按先到期先出从其他库位批次补足，拆成多行（后端按赠品物料合计校验数量）；
 * 序列号赠品不拆（序列号所在的库位批次由所选项决定）
 */
function giftItems(r) {
  if (r.serialEnabled === 1 || !overStock(r)) return [toItem(r)]
  const order = [r.slots[r.slotIndex], ...r.slots.filter((_, i) => i !== r.slotIndex)]
  const items = []
  let left = baseQty(r)
  for (const slot of order) {
    if (left <= 0) break
    const take = qty4(Math.min(left, slot.available))
    if (take > 0) items.push(toItem(r, slot, take))
    left = qty4(left - take)
  }
  return left > 0 ? null : items
}

/** mode：draft 存草稿 / post 保存并审核（见 tradeSave.js） */
async function submit(mode) {
  /** 提示并选中有问题的行 */
  const failRow = (r, title) => {
    activeRow.value = r
    toast(title)
  }
  if (!customer.value) {
    sheet.open('customer')
    return toast(t('wms.sale.selectCustomer'))
  }
  if (!warehouseId.value) return toast(t('wms.common.selectWarehouseFirst'))
  if (promoPending.value) return toast(t('wms.sale.promoLoading'))
  for (const r of rows.value) {
    if (!(baseQty(r) > 0)) return failRow(r, t('wms.sale.inputQty', { name: r.materialName }))
    if (r.price == null) return failRow(r, t('wms.sale.inputPrice', { name: r.materialName }))
  }
  for (const r of allRows()) {
    if (r.slotsLoading) return toast(t('common.loading'))
    if (!r.slots.length) return failRow(r, t('wms.sale.noStockOf', { name: r.materialName }))
    if (r.gift && !(Number(r.qty) > 0)) continue
    if (r.gift && !giftItems(r)) return failRow(r, t('wms.sale.giftStockShort', { name: r.materialName, n: qty(r.qty) }))
    if (r.gift && r.serialEnabled === 1 && r.serials.length !== Number(r.qty)) {
      return failRow(r, t('wms.sale.giftSerialCount', { name: r.materialName, n: qty(r.qty) }))
    }
  }
  const mismatch = mismatchRow()
  if (mismatch) return toast(t('wms.sale.giftQtyMismatch', { name: mismatch.materialName, n: qty(mismatch.giftTotal) }))
  if (payable.value < 0) return toast(t('wms.sale.discountTooLarge'))
  const freightError = checkFreight()
  if (freightError) {
    moreOpen.value = true
    return toast(freightError)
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
      'salesOut',
      mode,
      () => ({
        partnerId: customer.value.id,
        salesmanId: salesman.value?.id || null,
        warehouseId: warehouseId.value,
        bizDate: bizDate.value,
        remark: remark.value || null,
        wholeDiscount: wholeDiscount.value || null,
        invoiceKind: invoiceKind.value || null,
        ...freightPayload(),
        items: [...rows.value.map((r) => toItem(r)), ...giftRows.value.filter((r) => Number(r.qty) > 0).flatMap(giftItems)]
      }),
      { then: reset }
    )
  } finally {
    saving.value = ''
  }
}

/** 保存后清空明细，保留客户、仓库、业务员，便于连续开单 */
function reset() {
  rows.value = []
  giftRows.value = []
  activeRow.value = null
  wholeDiscount.value = null
  resetFreight()
  remark.value = ''
  promo.value = null
  tip.text = ''
}
</script>

<style lang="scss">
@import '../components/trade.scss';
</style>
