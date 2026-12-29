<template>
  <div>
    <div class="items-head">
      <span class="section-title">
        {{ $t('scm.trade.itemsSummary', { rows: form.items.length, qty: formatQty(totalQty), amount: moneyText(totalAmount) }) }}
      </span>
      <a-space>
        <a-button v-if="inbound" size="small" :disabled="!form.warehouseId || !form.items.length" @click="putaway">{{ $t('scm.trade.suggestLocation') }}</a-button>
        <a-button v-if="direct" size="small" type="primary" ghost @click="addRow()">
          <template #icon><PlusOutlined /></template>{{ $t('scm.trade.addLine') }}
        </a-button>
      </a-space>
    </div>

    <LineItemsTable
      class="items-table"
      :items="form.items"
      :columns="columns"
      :empty-text="direct ? $t('scm.trade.emptyDirect') : form.orderId ? $t('scm.trade.noItems', { action: conf.action }) : $t('scm.trade.selectOrderFirst')"
    >
      <template #header="{ column }">
        <TaxRateTitle v-if="column.key === 'taxRate'" :title="column.title" @apply="applyAllTaxRate" />
      </template>
      <template #cell="{ column, record }">
        <template v-if="column.key === 'material'">
          <template v-if="record.gift">
            <div>{{ record.materialName }}</div>
            <div class="sub-text">{{ record.spec }}</div>
          </template>
          <a-form-item v-else-if="direct" :name="lines.itemName(record, 'materialId')" :rules="requiredRule($t('scm.trade.selectMaterial'))" class="cell-item">
            <MaterialSelect v-model:value="record.materialId" :label="record.materialLabel" @select="(m) => applyMaterial(record, m)" />
          </a-form-item>
          <template v-else>
            <div>{{ record.materialCode }} {{ record.materialName }}</div>
            <div class="sub-text">{{ record.spec }}</div>
          </template>
          <div class="row-tags">
            <a-tag v-if="record.gift" color="green" :bordered="false">{{ $t('scm.trade.giftTag') }}</a-tag>
            <a-tag v-if="record.batchEnabled === 1" color="blue" :bordered="false">{{ $t('scm.trade.batch') }}</a-tag>
            <a-tag v-if="record.serialEnabled === 1" color="purple" :bordered="false">{{ $t('scm.trade.serialNo') }}</a-tag>
          </div>
        </template>
        <template v-else-if="column.key === 'limit'">
          <div>{{ formatQty(record.limit) }} {{ record.unit }}</div>
          <div class="sub-text">{{ moneyText(rowPrices.get(toRaw(record))) }} / {{ record.unit || $t('common.field.unit') }}</div>
        </template>
        <template v-else-if="column.key === 'warehouse'">
          <WarehouseSelect
            :value="record.warehouseId"
            :placeholder="$t('scm.trade.sameAsHeader')"
            @update:value="(v) => changeRowWarehouse(record, v)"
          />
        </template>
        <template v-else-if="column.key === 'slot'">
          <a-form-item :name="lines.itemName(record, 'slot')" :rules="requiredRule($t('scm.trade.selectSlot'))" class="cell-item">
            <StockSlotSelect
              v-model:value="record.slot"
              :label="record.slotLabel"
              :warehouse-id="rowWarehouse(record)"
              :material-id="record.materialId"
              :include-frozen="kind === 'purchaseReturn'"
              @select="(s) => applySlot(record, s)"
            />
          </a-form-item>
          <div v-if="record.available != null" class="sub-text">{{ $t('scm.trade.availableN', { qty: formatQty(record.available) }) }}</div>
        </template>
        <template v-else-if="column.key === 'location'">
          <LocationSelect v-model:value="record.locationId" :warehouse-id="form.warehouseId" />
        </template>
        <template v-else-if="column.key === 'batchNo'">
          <a-form-item
            :name="lines.itemName(record, 'batchNo')"
            :rules="record.batchEnabled === 1 ? requiredRule($t('scm.trade.inputBatchNo')) : []"
            class="cell-item"
          >
            <a-input v-model:value="record.batchNo" :maxlength="64" :disabled="record.batchEnabled !== 1" :placeholder="$t('scm.trade.batchNo')" />
          </a-form-item>
          <template v-if="kind === 'purchaseIn' && record.batchEnabled === 1">
            <a-date-picker v-model:value="record.productionDate" value-format="YYYY-MM-DD" :placeholder="$t('scm.trade.productionDate')" class="full date-row" />
            <a-date-picker v-model:value="record.expiryDate" value-format="YYYY-MM-DD" :placeholder="$t('scm.trade.expiryDate')" class="full date-row" />
          </template>
        </template>
        <template v-else-if="column.key === 'qty'">
          <a-form-item :name="lines.itemName(record, 'qty')" :rules="[...requiredRule($t('scm.trade.inputQty')), returnQtyRule(record)]" class="cell-item">
            <a-input-number
              v-model:value="record.qty"
              :min="0"
              :precision="record.serialEnabled === 1 ? 0 : 4"
              :addon-after="record.unit || undefined"
              class="full"
              @change="direct && !record.gift && fillPrices([record])"
            />
          </a-form-item>
          <div v-if="exceededBy(record) != null" class="error-text">{{ $t('scm.trade.returnQtyExceeds', { qty: formatQty(exceededBy(record)) }) }}</div>
        </template>
        <template v-else-if="column.key === 'price' && record.gift">
          <div class="promo-text">{{ $t('scm.trade.giftPrice') }}<span v-if="record.promotionName">（{{ record.promotionName }}）</span></div>
        </template>
        <template v-else-if="column.key === 'price'">
          <a-form-item :name="lines.itemName(record, 'price')" :rules="requiredRule($t('scm.trade.inputPrice'))" class="cell-item">
            <a-input-number v-model:value="record.price" :min="0" :precision="4" prefix="¥" class="full" @change="record.priceAuto = false" />
          </a-form-item>
          <div class="sub-text price-links">
            <span v-if="record.priceSource && record.priceAuto">{{ priceSourceText(record.priceSource) }}</span>
            <a v-if="record.materialId" @click="openReference(record)">{{ $t('scm.trade.priceReference') }}</a>
          </div>
        </template>
        <template v-else-if="column.key === 'taxRate'">
          <a-input-number v-model:value="record.taxRate" :min="0" :max="100" :precision="2" addon-after="%" class="full" :disabled="record.gift" />
        </template>
        <template v-else-if="column.key === 'amount'">
          <div class="amount">{{ symMoney(lineAmount(record.qty, record.price)) }}</div>
          <div class="sub-text">{{ $t('scm.trade.taxRateN', { rate: Number(record.taxRate || 0) }) }}</div>
        </template>
        <template v-else-if="column.key === 'serialNos'">
          <SerialInput
            v-if="record.serialEnabled === 1"
            v-model:value="record.serialNos"
            :expected="record.qty ?? 0"
            :source="conf.fromStock ? serialSource(record) : undefined"
            :placeholder="conf.fromStock ? $t('scm.trade.selectOrScan') : $t('scm.trade.scanOrInputSerial')"
          />
          <span v-else class="sub-text">-</span>
        </template>
      </template>
      <template #action="{ record }">
        <a-tooltip :title="$t('scm.trade.splitTip')">
          <a-button type="link" size="small" @click="splitRow(record)">
            <template #icon><SplitCellsOutlined /></template>
          </a-button>
        </a-tooltip>
        <a-button type="link" danger size="small" @click="lines.removeRow(record)">
          <template #icon><DeleteOutlined /></template>
        </a-button>
      </template>
    </LineItemsTable>
    <WholeDiscountBar v-if="direct && form.items.length" v-model:value="form.wholeDiscount" :total="totalAmount" />
    <!-- 引用订单按后台试算的本次成交金额和优惠显示。采购入库可修改订单原币优惠。 -->
    <div v-if="!direct && totalQty > 0" class="ref-discount">
      <span>{{ $t('scm.wholeDiscount.total') }} <b>{{ moneyText(totalAmount) }}</b></span>
      <span v-if="discountEditable || refDiscount > 0" class="discount-cell">
        <a-tooltip :title="discountHint">
          <span class="dashed">{{ conf.returns ? $t('scm.wholeDiscount.returnShare') : $t('scm.wholeDiscount.orderShare') }}</span>
        </a-tooltip>
        <template v-if="discountEditable">
          <a-input-number
            :value="docDiscount"
            placeholder="—"
            :min="0"
            :max="estimate ? totalAmount : undefined"
            :precision="2"
            :prefix="`−${symbol}`"
            size="small"
            class="discount-input"
            @update:value="(v) => (form.orderDiscount = v ?? 0)"
          />
          <a v-if="form.orderDiscount != null" class="reset-link" @click="form.orderDiscount = undefined">{{ $t('scm.wholeDiscount.orderDiscountReset') }}</a>
        </template>
        <b v-else>−{{ moneyText(refDiscount) }}</b>
      </span>
      <span>{{ conf.returns ? $t('scm.wholeDiscount.refundAfter') : $t('scm.wholeDiscount.after') }} <b class="after">{{ moneyText(afterAmount) }}</b></span>
      <a v-if="estimateFailed" @click="refreshEstimate">{{ $t('scm.wholeDiscount.retryEstimate') }}</a>
    </div>
    <div v-if="discountChanged" class="discount-warn">{{ $t('scm.wholeDiscount.orderDiscountChanged', { amount: moneyText(refDiscount) }) }}</div>
    <PriceReference ref="referenceRef" pickable @pick="pickPrice" />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, toRaw, watch } from 'vue'
import { message } from 'ant-design-vue'
import { useI18n } from 'vue-i18n'
import { DeleteOutlined, PlusOutlined, SplitCellsOutlined } from '@ant-design/icons-vue'
import LineItemsTable from '@/components/common/LineItemsTable.vue'
import LocationSelect from '@/components/wms/LocationSelect.vue'
import MaterialSelect from '@/components/wms/MaterialSelect.vue'
import SerialInput from '@/components/wms/SerialInput.vue'
import WarehouseSelect from '@/components/wms/WarehouseSelect.vue'
import StockSlotSelect from './StockSlotSelect.vue'
import PriceReference from './PriceReference.vue'
import WholeDiscountBar from './WholeDiscountBar.vue'
import TaxRateTitle from './TaxRateTitle.vue'
import { applyTaxRate, useTaxRates } from './taxRate'
import { defaultPrices } from '@/api/scm/pricing'
import { estimateExecution, estimateReturn } from '@/api/scm/trade'
import { currencySymbol } from '@/components/fin/currency'
import { useLatest } from '@/composables/useLatest'
import { useLineItems } from '@/composables/useLineItems'
import { fillPutaway, formatQty } from '@/components/wms/wms'
import { TRADE_KINDS, lineAmount, newTradeRow, qty4 } from './scm'
import { round2, symMoney } from '@/utils/number'

/**
 * 出入库单的明细：引用订单时按订单明细录入数量（可拆分库位、批次），采购入库可修改本单的订单优惠（form.orderDiscount）；
 * 直接开单时选择商品、数量、单价、税率。草稿中已有的赠品行（gift）只读显示。
 * 销售出库在参数开启时每行可另选仓库（为空取表头仓库）。直接修改 form.items
 */
const props = defineProps({
  kind: { type: String, required: true },
  orderCurrency: String,
  /** 表单：partnerId、warehouseId、bizDate、items */
  form: { type: Object, required: true },
  /** 直接开单（不引用订单） */
  direct: Boolean,
  /** 明细可选仓库（仅销售出库） */
  lineWarehouse: Boolean
})
const { t } = useI18n()

const conf = computed(() => TRADE_KINDS[props.kind])
const priceKind = computed(() => (conf.value.orderKind === 'sales' ? 'SALES' : 'PURCHASE'))
/** 入库类单据（采购入库、销售退货）可按上架策略推荐库位 */
const inbound = computed(() => props.kind === 'purchaseIn' || props.kind === 'salesReturn')
const requiredRule = (msg) => [{ required: true, message: msg }]

// 新明细的税率：表头发票类型的税率，没有时为业务参数「默认税率」（issue #82）
const tax = useTaxRates()
const lines = useLineItems(() => props.form.items, { newRow: () => newTradeRow(tax.fallback(props.form.invoiceKind)) })
/** 列头「统一设置税率」：全部明细（赠品除外） */
function applyAllTaxRate(rate) {
  message.success(t('scm.taxRate.applied', { n: applyTaxRate(props.form.items, rate), rate }))
}
const addRow = (extra) => lines.addRow(extra)

const columns = computed(() => {
  const c = conf.value
  return [
    { title: t('scm.trade.material'), key: 'material', width: 240 },
    ...(props.direct ? [] : [{ title: c.returns ? t('scm.trade.returnableQty') : t('scm.trade.openQty'), key: 'limit', width: 140 }]),
    ...(props.lineWarehouse ? [{ title: t('scm.trade.warehouse'), key: 'warehouse', width: 170 }] : []),
    ...(c.fromStock
      ? [{ title: t('scm.trade.locationBatch'), key: 'slot', width: 230 }]
      : [
          { title: t('scm.trade.location'), key: 'location', width: 180 },
          { title: t('scm.trade.batchNo'), key: 'batchNo', width: 160 }
        ]),
    { title: t('common.field.quantity'), key: 'qty', width: 150 },
    ...(props.direct
      ? [
          { title: t('scm.trade.taxPrice'), key: 'price', width: 160 },
          { title: t('scm.trade.taxRate'), key: 'taxRate', width: 110 },
          { title: t('scm.trade.totalAmount'), key: 'amount', width: 120, align: 'right' }
        ]
      : []),
    { title: t('scm.trade.serialNo'), key: 'serialNos', width: 240 },
    { title: '', key: 'action', width: 80, fixed: 'right' }
  ]
})

const totalQty = computed(() => props.form.items.reduce((sum, i) => sum + (Number(i.qty) || 0), 0))

/** 引用订单时按行序试算，退补、改价及尾差会使本次金额不同于数量乘现价。 */
const estimated = computed(() => !props.direct)
/** 超过可退数量的行 → 该行还能退的数量：同一订单行拆成多行时扣除前面各行，与保存时的校验一致 */
const exceeded = computed(() => {
  const result = new Map()
  if (!estimated.value || !conf.value.returns) return result
  const used = new Map()
  props.form.items.forEach((i) => {
    if (!i.orderItemId || i.limit == null) return
    const before = used.get(i.orderItemId) || 0
    const rest = Math.max(0, qty4(Number(i.limit) - before))
    if (Number(i.qty) > rest) result.set(toRaw(i), rest)
    used.set(i.orderItemId, qty4(before + (Number(i.qty) || 0)))
  })
  return result
})
const exceededBy = (record) => exceeded.value.get(toRaw(record))
/** 提交时拦截超过可退数量的行；提示显示在输入框下方，不重复显示 */
const returnQtyRule = (record) => ({ validator: () => (exceededBy(record) != null ? Promise.reject('') : Promise.resolve()) })
/** 试算结果 { amount, discount }，明细变化后重新取得之前为空，不显示过期的金额 */
const estimate = ref()
const estimateFailed = ref(false)
const latest = useLatest()
let estimateTimer
const estimateRows = computed(() => props.form.items.filter((i) => i.orderItemId && Number(i.qty) > 0))
const estimateLines = computed(() => estimateRows.value.map((i) => ({ orderItemId: i.orderItemId, qty: i.qty })))
const rowPrices = computed(() => new Map(estimateRows.value.map((i, index) => [toRaw(i), estimate.value?.grossPrices?.[index]])))
const estimateKey = computed(() =>
  estimated.value && props.form.orderId && !exceeded.value.size ? JSON.stringify([props.kind, props.form.orderId, !!props.form.replenish, estimateLines.value]) : null
)
function refreshEstimate() {
  clearTimeout(estimateTimer)
  const isCurrent = latest.begin()
  estimate.value = undefined
  estimateFailed.value = false
  if (!estimateKey.value || !estimateLines.value.length) return
  const data = { orderId: props.form.orderId, replenish: !!props.form.replenish, items: estimateLines.value }
  estimateTimer = setTimeout(async () => {
    const request = conf.value.returns ? estimateReturn : estimateExecution
    const res = await request(props.kind, data).catch(() => undefined)
    if (!isCurrent()) return
    estimate.value = res
    estimateFailed.value = !res
  }, 300)
}
watch(estimateKey, refreshEstimate, { immediate: true })
onBeforeUnmount(() => {
  clearTimeout(estimateTimer)
  latest.cancel()
})
/** 试算完成前显示为 — */
const symbol = computed(() => currencySymbol(estimate.value?.currency ?? (estimated.value && !conf.value.returns ? props.orderCurrency : undefined)))
// 未参与试算的退货行没有本位币单价，不能直接套用原币订单价格。
const moneyText = (v) => (v == null || (estimated.value && totalQty.value > 0 && !estimate.value) ? '—' : symMoney(v, symbol.value))

/** 明细合计：直接开单按录入的单价；引用订单按优惠前单价（整单优惠在合计处扣减）；退货取试算结果 */
const totalAmount = computed(() =>
  estimated.value
    ? round2(Number(estimate.value?.amount || 0) + Number(estimate.value?.discount || 0))
    : round2(props.form.items.reduce((sum, i) => sum + lineAmount(i.qty, i.grossPrice ?? i.price), 0))
)
const refDiscount = computed(() => Number(estimate.value?.discount || 0))
/** 引用订单的采购入库可以修改本单的订单优惠（form.orderDiscount，为空按订单） */
const discountEditable = computed(() => props.kind === 'purchaseIn')
const docDiscount = computed(() => (discountEditable.value && props.form.orderDiscount != null ? Number(props.form.orderDiscount) : estimate.value?.discount))
const discountMissing = computed(() => discountEditable.value && props.form.orderId && totalQty.value > 0 && docDiscount.value == null)
const afterAmount = computed(() => round2(totalAmount.value - Number(docDiscount.value || 0)))
const discountChanged = computed(() => estimate.value && discountEditable.value && props.form.orderDiscount != null && round2(props.form.orderDiscount) !== refDiscount.value)
const discountHint = computed(() =>
  conf.value.returns
    ? t('scm.wholeDiscount.returnShareHint')
    : t(props.kind === 'purchaseIn' ? 'scm.wholeDiscount.orderSharePurchaseHint' : 'scm.wholeDiscount.orderShareHint')
)

async function putaway() {
  const n = await fillPutaway(props.form.warehouseId, props.form.items)
  message.info(n ? t('scm.trade.suggestedN', { n }) : t('scm.trade.noSuggestion'))
}

// ---------------------------------------------------------------- 仓库、库位
const rowWarehouse = (row) => (props.lineWarehouse && row.warehouseId) || props.form.warehouseId

function clearSlot(row) {
  Object.assign(row, { locationId: null, slot: undefined, slotLabel: undefined, available: undefined, serialNos: undefined })
}

function changeRowWarehouse(row, id) {
  if (id === row.warehouseId) return
  row.warehouseId = id
  clearSlot(row)
}

/** 表头仓库变化：沿用表头仓库的行清空库位（整个表单被替换时，如打开草稿，不处理） */
watch(
  () => [props.form, props.form.warehouseId],
  ([form], [oldForm]) => {
    if (form !== oldForm) return
    props.form.items.forEach((i) => !(props.lineWarehouse && i.warehouseId) && clearSlot(i))
  }
)

function applySlot(row, slot) {
  Object.assign(row, { locationId: slot.locationId, batchNo: slot.batchNo, slotLabel: slot.label, available: Number(slot.qty), serialNos: undefined })
}

const serialSource = (row) =>
  row.slot
    ? { warehouseId: rowWarehouse(row), locationId: row.locationId || undefined, materialId: row.materialId, batchNo: row.batchNo || undefined }
    : undefined

function splitRow(row) {
  const i = props.form.items.indexOf(row)
  lines.addRow({ ...row, key: undefined, qty: undefined, slot: undefined, slotLabel: undefined, locationId: null, batchNo: undefined, available: undefined, serialNos: undefined })
  // addRow 加在末尾，移到原行之后
  const added = props.form.items.pop()
  props.form.items.splice(i + 1, 0, added)
}

// ---------------------------------------------------------------- 直接开单：商品、默认价、价格参考
function applyMaterial(row, m) {
  Object.assign(row, {
    materialLabel: m.label,
    materialCode: m.code,
    materialName: m.name,
    spec: m.spec,
    unit: m.unit,
    batchEnabled: m.batchEnabled,
    serialEnabled: m.serialEnabled,
    priceAuto: true,
    batchNo: undefined,
    // 上一个商品的单价、税率不能沿用
    price: undefined,
    priceSource: undefined,
    taxRate: tax.fallback(props.form.invoiceKind)
  })
  clearSlot(row)
  fillPrices([row])
}

/** 正在取价的请求数：取价完成前不能提交，避免按旧单价保存 */
const pricing = ref(0)

/** 按往来单位、日期带出默认价（只覆盖没有手工改过的单价）；没有默认价时清空之前自动带出的单价，由用户填写 */
async function fillPrices(rows) {
  const targets = rows.filter((r) => r.materialId && r.priceAuto)
  if (!targets.length) return
  // 每行只采用最后一次查询的结果（连续换商品、改数量时）；没有往来单位时也作废之前的查询
  const seqs = targets.map((r) => (r.priceSeq = (r.priceSeq || 0) + 1))
  if (!props.form.partnerId) return
  pricing.value++
  const list = await defaultPrices({
    kind: priceKind.value,
    partnerId: props.form.partnerId,
    materialIds: targets.map((r) => r.materialId),
    qtys: targets.map((r) => r.qty),
    date: props.form.bizDate
  })
    .catch(() => [])
    .finally(() => pricing.value--)
  targets.forEach((r, i) => {
    // 默认价按行返回（与请求的物料一一对应，同一物料多行按各行数量匹配起订量）
    const p = list?.[i]?.materialId === r.materialId ? list[i] : undefined
    if (!r.priceAuto || r.priceSeq !== seqs[i]) return
    if (p?.price == null) {
      if (r.priceSource) Object.assign(r, { price: undefined, priceSource: undefined })
      return
    }
    r.price = Number(p.price)
    // 选了发票类型时税率按发票类型，否则按价格来源的税率（没有时保持原税率）
    const rate = tax.sourceRate(props.form.invoiceKind, p.taxRate)
    if (rate != null) r.taxRate = rate
    r.priceSource = p.source
  })
}

/** 往来单位或日期变化后重新带出默认价 */
watch(
  () => (props.direct ? `${props.form.partnerId}|${props.form.bizDate}` : null),
  (v, old) => v && v !== old && fillPrices(props.form.items)
)

const priceSourceText = (source) => t(`pricing.source.${source}`)

const referenceRef = ref()
let referenceRow
function openReference(row) {
  referenceRow = row
  referenceRef.value?.open({ materialId: row.materialId, materialName: row.materialLabel, partnerId: props.form.partnerId, kind: priceKind.value })
}
/** 价格参考中「使用此价格」 */
function pickPrice(price) {
  if (!referenceRow) return
  Object.assign(referenceRow, { price, priceAuto: false, priceSource: undefined })
}

defineExpose({ addRow, fillPrices, pricing, discountMissing })
</script>

<style scoped>
.full {
  width: 100%;
}
.date-row {
  margin-top: 4px;
}
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 8px 0 12px;
}
.section-title {
  font-weight: 500;
}
.items-table :deep(.ant-table-cell) {
  vertical-align: top;
}
.cell-item {
  margin-bottom: 0;
}
.row-tags {
  margin-top: 4px;
}
.row-tags:empty {
  display: none;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.error-text {
  color: var(--ant-color-error, #ff4d4f);
  font-size: 12px;
}
.price-links {
  display: flex;
  gap: 8px;
  margin-top: 2px;
}
.promo-text {
  color: var(--ant-color-success, #52c41a);
  font-size: 12px;
}
.amount {
  font-weight: 500;
}
.ref-discount {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px 24px;
  margin-top: 12px;
}
.ref-discount .dashed {
  border-bottom: 1px dashed var(--app-text-3);
  cursor: help;
}
.discount-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.discount-input {
  width: 140px;
}
.reset-link {
  font-size: 12px;
}
.discount-warn {
  margin-top: 4px;
  text-align: right;
  color: var(--ant-color-warning, #faad14);
  font-size: 12px;
}
.ref-discount .after {
  font-size: 16px;
  color: var(--ant-color-primary, #1677ff);
}
</style>
