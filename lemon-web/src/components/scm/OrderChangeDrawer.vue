<template>
  <SubPage
    :open="open"
    :title="order ? $t('scm.orderChange.title', { kind: conf.label, no: order.orderNo }) : $t('scm.orderChange.defaultTitle')"
    width="min(1200px, 100vw)"
    destroy-on-close
    @close="close"
  >
    <template v-if="order">
      <a-alert
        type="info"
        show-icon
        class="block"
        :message="$t('scm.orderChange.tip')"
      />
      <a-form layout="vertical">
        <a-form-item :label="$t('scm.orderChange.reason')" required>
          <a-textarea v-model:value="reason" :rows="2" :maxlength="255" show-count :placeholder="$t('scm.orderChange.reasonPlaceholder')" />
        </a-form-item>
        <a-form-item :label="$t('scm.orderChange.wholeDiscount')" :extra="$t('scm.orderChange.wholeDiscountHint')">
          <a-input-number v-model:value="wholeDiscount" :min="0" :precision="2" :prefix="symbol" class="discount-input" />
          <span v-if="Number(order.wholeDiscount)" class="sub-text discount-orig">{{ $t('scm.orderChange.orig', { value: symbol + formatMoney(order.wholeDiscount) }) }}</span>
        </a-form-item>
      </a-form>

      <div class="items-head">
        <span class="section-title">
          {{ $t('scm.orderChange.existing') }}
          <span class="sub-text">{{ $t('scm.orderChange.counts', { changed: changedCount, added: adds.length }) }}</span>
        </span>
        <span>
          {{ $t('scm.order.totalAmount') }} {{ symbol }}{{ formatMoney(order.totalAmount) }}
          <ArrowRightOutlined class="arrow" />
          <b :class="{ diff: newTotal !== Number(order.totalAmount) }">{{ symbol }}{{ formatMoney(newTotal) }}</b>
        </span>
      </div>
      <a-table row-key="key" size="small" class="items-table" :columns="lineColumns" :data-source="lines" :pagination="false" :scroll="{ x: 1100 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'material'">
            <div :class="{ removed: record.remove }">{{ record.materialCode }} {{ record.materialName }}</div>
            <div class="sub-text">{{ record.spec }}</div>
          </template>
          <template v-else-if="column.key === 'done'">
            <div>{{ formatQty(record.doneQty) }} {{ record.unit }}</div>
            <div v-if="Number(record.returnQty)" class="sub-text">{{ $t('scm.orderChange.returned', { qty: formatQty(record.returnQty) }) }}</div>
          </template>
          <template v-else-if="column.key === 'qty'">
            <a-input-number
              v-model:value="record.newQty"
              :min="minQty(record)"
              :precision="4"
              :disabled="record.remove"
              :addon-after="record.unit || undefined"
              class="full"
            />
            <div class="sub-text">
              {{ $t('scm.orderChange.orig', { value: formatQty(record.qty) }) }}<template v-if="minQty(record) > 0">{{ $t('scm.orderChange.notLess', { qty: formatQty(minQty(record)) }) }}</template>
            </div>
          </template>
          <template v-else-if="column.key === 'price'">
            <a-input-number v-model:value="record.newPrice" :min="0" :precision="4" :prefix="symbol" :disabled="record.remove" class="full" />
            <div class="sub-text">{{ $t('scm.orderChange.origPrice', { price: symbol + formatMoney(record.grossPrice), rate: Number(record.taxRate) }) }}</div>
          </template>
          <template v-else-if="column.key === 'deliveryDate'">
            <a-date-picker v-model:value="record.newDeliveryDate" value-format="YYYY-MM-DD" :placeholder="$t('scm.orderForm.sameAsOrder')" :disabled="record.remove" class="full" />
            <div class="sub-text">{{ $t('scm.orderChange.orig', { value: record.deliveryDate || $t('scm.orderForm.sameAsOrder') }) }}</div>
          </template>
          <template v-else-if="column.key === 'amount'">
            <div class="amount" :class="{ removed: record.remove }">{{ symbol }}{{ formatMoney(changedGross(record)) }}</div>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-tooltip :title="removable(record) ? '' : $t('scm.orderChange.cannotRemove')">
              <a-checkbox v-model:checked="record.remove" :disabled="!removable(record)">{{ $t('common.action.delete') }}</a-checkbox>
            </a-tooltip>
            <div><a-tag v-if="lineAction(record)" :color="lineAction(record) === OrderChangeAction.REMOVE ? 'red' : 'orange'" :bordered="false">{{ lineAction(record) === OrderChangeAction.REMOVE ? $t('common.action.delete') : $t('scm.orderChange.modified') }}</a-tag></div>
          </template>
        </template>
      </a-table>

      <div class="items-head">
        <span class="section-title">{{ $t('scm.orderChange.addLines') }}</span>
        <a-button type="primary" ghost size="small" @click="addRow">
          <template #icon><PlusOutlined /></template>{{ $t('scm.orderChange.addLines') }}
        </a-button>
      </div>
      <a-table
        v-if="adds.length"
        row-key="key"
        size="small"
        class="items-table"
        :columns="addColumns"
        :data-source="adds"
        :pagination="false"
        :scroll="{ x: addScrollX }"
      >
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'material'">
            <MaterialSelect v-model:value="record.materialId" :label="record.materialLabel" @select="(m) => applyMaterial(record, m)" />
          </template>
          <template v-else-if="column.key === 'qty'">
            <a-input-number v-model:value="record.qty" :min="0" :precision="4" :addon-after="record.unit || undefined" class="full" />
          </template>
          <template v-else-if="column.key === 'price'">
            <a-input-number v-model:value="record.price" :min="0" :precision="4" :prefix="symbol" class="full" />
          </template>
          <template v-else-if="column.key === 'taxRate'">
            <a-input-number v-model:value="record.taxRate" :min="0" :max="100" :precision="2" addon-after="%" class="full" />
          </template>
          <template v-else-if="column.key === 'deliveryDate'">
            <a-date-picker v-model:value="record.deliveryDate" value-format="YYYY-MM-DD" :placeholder="$t('scm.orderForm.sameAsOrder')" class="full" />
          </template>
          <template v-else-if="column.key === 'amount'">
            <div class="amount">{{ symbol }}{{ formatMoney(addedAmount(record)) }}</div>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-button type="link" danger size="small" @click="adds.splice(index, 1)">
              <template #icon><DeleteOutlined /></template>
            </a-button>
          </template>
        </template>
      </a-table>
    </template>

    <template #footer>
      <div class="drawer-footer">
        <a-button @click="close">{{ $t('common.action.cancel') }}</a-button>
        <a-button type="primary" :loading="saving" @click="submit">{{ $t('scm.orderChange.submit') }}</a-button>
      </div>
    </template>
  </SubPage>
</template>

<script setup>
import SubPage from '@/components/SubPage.vue'
import { computed, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { useI18n } from 'vue-i18n'
import { ArrowRightOutlined, DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue'
import MaterialSelect from '@/components/wms/MaterialSelect.vue'
import { changeOrder, getOrder, orderChanges } from '@/api/scm/order'
import { useRecordWrites } from '@/composables/useRecordWrites'
import { formatQty, rowKey } from '@/components/wms/wms'
import { currencySymbol } from '@/components/fin/currency'
import { round2, round4 } from '@/utils/number'
import { ORDER_KINDS, formatMoney, qty4 } from './scm'

import { OrderChangeAction, OrderChangeStatus, OrderStatus } from '@/constants/enums'
import { useTaxRates } from './taxRate'
/**
 * 订单变更：已审核 / 部分完成的订单修改明细数量、单价、交货日期，删除未执行的明细，新增明细。
 * 只提交有变化的明细；数量、单价按基本单位。提交成功后触发 success
 */
const props = defineProps({
  open: Boolean,
  kind: { type: String, required: true },
  stale: Boolean,
  /** 订单详情（含 items） */
  order: Object
})
const emit = defineEmits(['update:open', 'success', 'stale'])

const { t } = useI18n()
/** 新增明细的税率：订单发票类型的税率，没有时为业务参数「默认税率」（issue #82） */
const tax = useTaxRates()
const conf = computed(() => ORDER_KINDS[props.kind])
const symbol = computed(() => currencySymbol(props.order?.currency))

/** 有整单优惠时单价、金额为优惠前的 */
const lineColumns = computed(() => [
  { title: t('scm.order.material'), key: 'material', width: 220 },
  { title: t('scm.orderChange.done'), key: 'done', width: 110, align: 'right' },
  { title: t('scm.orderChange.newQty'), key: 'qty', width: 180 },
  { title: t(discounted.value ? 'scm.orderChange.newGrossPrice' : 'scm.orderChange.newPrice'), key: 'price', width: 170 },
  { title: t('scm.orderChange.newDeliveryDate'), key: 'deliveryDate', width: 150 },
  { title: t(discounted.value ? 'scm.orderChange.grossAmount' : 'scm.order.totalAmount'), key: 'amount', width: 130, align: 'right' },
  { title: '', key: 'action', width: 90 }
])
const addColumns = [
  { title: t('scm.order.material'), key: 'material', width: 290 },
  { title: t('common.field.quantity'), key: 'qty', width: 150 },
  { title: t('scm.order.taxPrice'), key: 'price', width: 150 },
  { title: t('scm.order.taxRate'), key: 'taxRate', width: 130 },
  { title: t('scm.order.deliveryDate'), key: 'deliveryDate', width: 140 },
  { title: t('scm.order.totalAmount'), key: 'amount', width: 130, align: 'right' },
  { title: '', key: 'action', width: 50 }
]
const addScrollX = addColumns.reduce((sum, c) => sum + c.width, 0)

const reason = ref('')
const wholeDiscount = ref(0)
const lines = ref([])
const adds = ref([])
const writes = useRecordWrites()
const saving = computed(() => writes.saving(props.order?.id))
let openSeq = 0

watch(
  () => props.open && props.order,
  (o) => {
    openSeq++
    if (!o) return
    reason.value = ''
    wholeDiscount.value = Number(o.wholeDiscount) || 0
    adds.value = []
    lines.value = o.items.map((i) => ({
      ...i,
      key: `item-${i.id}`,
      grossPrice: grossPrice(i),
      newQty: Number(i.qty),
      newPrice: grossPrice(i),
      newDeliveryDate: i.deliveryDate || undefined,
      remove: false
    }))
  },
  { immediate: true }
)

/** 普通未执行数量按约定单价计价，最后一批的尾差不能当作新单价。 */
function grossPrice(i) {
  if (i.grossUnitPrice != null) return Number(i.grossUnitPrice)
  const share = Number(i.discountShare) || 0
  if (!share || !Number(i.qty)) return Number(i.price)
  return round4((Number(i.amount) + share) / Number(i.qty))
}

/** 数量下限：已完成 − 退货补发 */
const minQty = (i) => Math.max(qty4(Number(i.doneQty || 0) - Number(i.replenishQty || 0)), 0)
const removable = (i) => !Number(i.doneQty) && !Number(i.returnQty)

// 清空表示恢复订单交期。undefined 表示不变，null 表示订单也没有交期，需要明确清除。
function deliveryChange(i) {
  const fallback = props.order?.deliveryDate || null
  const next = i.newDeliveryDate || fallback
  return next === (i.deliveryDate || fallback) ? undefined : next
}

/** 明细的变更动作：REMOVE / MODIFY / 无变化 */
function lineAction(i) {
  if (i.remove) return OrderChangeAction.REMOVE
  if (
    Number(i.newQty) !== Number(i.qty) ||
    Number(i.newPrice) !== Number(i.grossPrice) ||
    deliveryChange(i) !== undefined
  ) return OrderChangeAction.MODIFY
  return null
}
const changedCount = computed(() => lines.value.filter(lineAction).length)

const discountChanged = computed(() => Math.round((Number(wholeDiscount.value) || 0) * 100) !== Math.round((Number(props.order?.wholeDiscount) || 0) * 100))
const discounted = computed(() => !!(Number(wholeDiscount.value) || Number(props.order?.wholeDiscount) || lines.value.some((i) => Number(i.discountShare))))

const pricingChanged = (i) => Number(i.newQty) !== Number(i.qty) || Number(i.newPrice) !== Number(i.grossPrice)
const affecting = computed(() => discountChanged.value || adds.value.length || lines.value.some((i) => i.remove || pricingChanged(i)))

// 金额按分、数量与单价按万分位计算。乘除在整数上完成，避免 2.01 / 2 被舍入为 1.00。
const scaled = (value, scale) => BigInt(Math.round(Number(value || 0) * scale))
const halfUp = (n, d) => (n + d / 2n) / d
const grossCents = (qty, price) => halfUp(scaled(qty, 10000) * scaled(price, 10000), 1000000n)
const addedAmount = (row) => Number(grossCents(row.qty, row.price)) / 100

/** 已执行和待补部分不改价，缩量时先取消普通未执行部分。与 OrderLineAmounts.openGross 一致。 */
function changedGross(i) {
  const open = Math.max(qty4(Number(i.newQty) - minQty(i)), 0)
  const pending = Number(i.pendingReplenishQty || 0)
  const regular = Math.max(qty4(open - pending), 0)
  if (!affecting.value || (!pricingChanged(i) && (!discounted.value || !regular))) {
    return Number(i.amount) + Number(i.discountShare || 0)
  }
  const kept = (v) => pending
    ? halfUp(scaled(v, 100) * scaled(Math.min(open, pending), 10000), scaled(pending, 10000))
    : 0n
  const done = scaled(i.doneAmount, 100) + scaled(i.doneShare, 100)
  const fixed = done + kept(i.pendingReplenishAmount) + kept(i.pendingReplenishShare)
  const discountedExcess = minQty(i) > Number(i.qty) && Number(i.price) !== Number(i.grossPrice)
  if (!regular || Number(i.newPrice) !== Number(i.grossPrice) || discountedExcess) {
    return Number(fixed + grossCents(regular, i.newPrice)) / 100
  }
  const segmentQty = qty4(Number(i.newQty) - Number(i.priceStartQty || 0))
  const total = scaled(i.priceStartAmount, 100) + grossCents(segmentQty, i.newPrice)
  return Number(total > fixed ? total : fixed) / 100
}

const newTotal = computed(() => {
  const value = lines.value.filter((i) => !i.remove).reduce((s, i) => s + changedGross(i), 0)
  const added = adds.value.reduce((s, i) => s + addedAmount(i), 0)
  return round2(value + added - Number(wholeDiscount.value || 0))
})

function addRow() {
  adds.value.push({ key: rowKey(), materialId: undefined, qty: undefined, price: undefined, taxRate: tax.fallback(props.order?.invoiceKind), deliveryDate: undefined })
}

function applyMaterial(row, m) {
  Object.assign(row, { materialLabel: m.label, materialCode: m.code, materialName: m.name, unit: m.unit })
}

function close() {
  openSeq++
  emit('update:open', false)
}

async function submit() {
  if (!props.open || !props.order || saving.value) return
  // 只在提交期间观察输入。核对版本时的新编辑不能随前一次点击发出，提交后的新编辑也不能被关闭。
  let edited = false
  const stop = watch([reason, wholeDiscount, lines, adds], () => { edited = true }, { deep: true, flush: 'sync', once: true })
  try {
    await submitCurrent(() => edited)
  } finally {
    stop()
  }
}

async function submitCurrent(wasEdited) {
  const { kind, order } = props
  const seq = openSeq
  const current = () => seq === openSeq && props.open && props.kind === kind && props.order === order
  const expectedVersion = order.version ?? 1
  if (!reason.value.trim()) {
    message.warning(t('scm.orderChange.inputReason'))
    return
  }
  const changed = []
  for (const i of lines.value) {
    const action = lineAction(i)
    if (!action) continue
    if (action === OrderChangeAction.MODIFY) {
      if (i.newQty == null || Number(i.newQty) <= 0) return message.warning(t('scm.orderChange.qtyPositive', { code: i.materialCode }))
      if (Number(i.newQty) < minQty(i)) return message.warning(t('scm.orderChange.qtyBelowDone', { code: i.materialCode, qty: formatQty(minQty(i)) }))
      if (i.newPrice == null) return message.warning(t('scm.orderChange.inputPrice', { code: i.materialCode }))
    }
    const deliveryDate = deliveryChange(i)
    changed.push(
      action === OrderChangeAction.REMOVE
        ? { action, orderItemId: i.id }
        : {
            action,
            orderItemId: i.id,
            materialId: i.materialId,
            qty: Number(i.newQty) === Number(i.qty) ? null : i.newQty,
            price: Number(i.newPrice) === Number(i.grossPrice) ? null : i.newPrice,
            taxRate: i.taxRate,
            deliveryDate: deliveryDate ?? null,
            ...(deliveryDate === null ? { clearDeliveryDate: true } : {})
          }
    )
  }
  for (const [n, a] of adds.value.entries()) {
    if (!a.materialId || !(Number(a.qty) > 0) || a.price == null) return message.warning(t('scm.orderChange.incompleteAdd', { n: n + 1 }))
    changed.push({
      action: OrderChangeAction.ADD,
      materialId: a.materialId,
      qty: a.qty,
      price: a.price,
      taxRate: a.taxRate ?? 0,
      deliveryDate: a.deliveryDate || null
    })
  }
  if (!changed.length && !discountChanged.value) {
    message.warning(t('scm.orderChange.noChange'))
    return
  }
  if (lines.value.every((i) => i.remove) && !adds.value.length) {
    message.warning(t('scm.orderChange.cannotRemoveAll'))
    return
  }
  // 只增行或调优惠时请求中没有原明细 ID。提交前复核原单，写入时仍按打开表单的版本校验。
  if (props.stale || changed.every((line) => line.action === OrderChangeAction.ADD)) {
    const latest = await writes.track(order.id, getOrder(kind, order.id))
    if (!current()) return
    const ids = new Set(Array.isArray(latest?.items) ? latest.items.map((i) => i?.id) : [])
    if (latest?.id !== order.id || (latest.version ?? 1) !== expectedVersion || latest.partnerId !== order.partnerId ||
        ![OrderStatus.APPROVED, OrderStatus.PARTIAL].includes(latest.status) ||
        ids.size !== lines.value.length || lines.value.some((i) => !ids.has(i.id))) {
      emit('stale', { kind, orderId: order.id })
      message.warning(t('scm.orderChange.versionChanged'))
      return
    }
    if (wasEdited()) {
      message.warning(t('scm.orderChange.checkEdits'))
      return
    }
  }
  const request = changeOrder(kind, order.id, {
    expectedVersion,
    reason: reason.value.trim(),
    lines: changed,
    wholeDiscount: discountChanged.value ? Number(wholeDiscount.value) || 0 : null
  }).then(async (id) => {
    if (!current()) return
    let list
    try {
      list = await orderChanges(kind, order.id)
    } catch {
      // 读取失败已经由请求拦截器提示，提交本身已保存，不能让用户重复提交。
      if (current()) message.success(t('common.msg.saveSuccess'))
      return
    }
    if (!current()) return
    const saved = Array.isArray(list) && id != null ? list.find((c) => c?.id === id) : undefined
    if (saved?.status === OrderChangeStatus.APPROVED) message.success(t('scm.orderChange.effective'))
    else if (saved?.status === OrderChangeStatus.APPROVING) message.success(t('scm.orderChange.submittedApproval'))
    else if (saved?.status === OrderChangeStatus.REJECTED) message.warning(t('scm.orderChange.rejected'))
    else message.warning(t('scm.orderChange.statusUnknown'))
  })
  try {
    await writes.track(order.id, request)
  } catch (error) {
    // 提交可能因版本冲突被拒。保留输入，让重试和下次打开都能重新核对。
    emit('stale', { kind, orderId: order.id })
    throw error
  }
  const refreshDetail = current() && !wasEdited()
  if (refreshDetail) close()
  emit('success', { kind, orderId: order.id, refreshDetail })
}
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin: 8px 0 12px;
}
.section-title {
  font-weight: 500;
}
.items-table {
  margin-bottom: 16px;
}
.items-table :deep(.ant-table-cell) {
  vertical-align: top;
}
.full {
  width: 100%;
}
.discount-input {
  width: 200px;
}
.discount-orig {
  margin-left: 8px;
}
.amount {
  line-height: 32px;
}
.removed {
  text-decoration: line-through;
  color: var(--app-text-3);
}
.diff {
  color: #fa8c16;
}
.arrow {
  color: var(--app-text-3);
  font-size: 12px;
  margin: 0 4px;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
