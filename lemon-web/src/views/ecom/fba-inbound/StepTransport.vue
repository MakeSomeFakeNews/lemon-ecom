<template>
  <div>
    <template v-if="!isPacked(detail)">
      <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.transport.packFirst')" />
      <BoxGroups :detail="detail" :editable="submittable && active" :busy="busy" :run="run" />
      <a-button v-if="submittable && active" type="primary" :loading="busy" @click="exec(() => submitFbaPacking(detail.id))">
        <template #icon><SendOutlined /></template>{{ $t('ecomFbaInbound.packing.submit') }}
      </a-button>
    </template>
    <template v-else>
      <template v-if="active">
        <a-alert type="warning" show-icon class="block" :message="$t('ecomFbaInbound.transport.hint')" />
        <div class="block" v-if="submittable">
          <a-space wrap>
            <span>{{ $t('ecomFbaInbound.transport.readyDate') }}</span>
            <a-date-picker v-model:value="readyDate" value-format="YYYY-MM-DD" :allow-clear="false" :disabled-date="(d) => d.isBefore(dayjs().startOf('day'))" />
            <a-button :type="detail.transportOptions.length ? 'default' : 'primary'" :loading="busy" @click="exec(() => generateFbaTransport(detail.id, readyDate))">
              <template #icon><CarOutlined /></template>{{ $t(detail.transportOptions.length ? 'ecomFbaInbound.common.regenerate' : 'ecomFbaInbound.transport.generate') }}
            </a-button>
            <a-button v-if="detail.transportOptions.length" :disabled="busy" @click="exec(() => generateFbaWindows(detail.id))">
              <template #icon><CalendarOutlined /></template>{{ $t('ecomFbaInbound.transport.queryWindows') }}
            </a-button>
          </a-space>
        </div>
      </template>

      <a-card v-for="(s, i) in detail.shipments" :key="s.shipmentId" size="small" class="shipment">
        <template #title>
          {{ s.confirmationId || s.shipmentName || $t('ecomFbaInbound.common.shipmentN', { n: i + 1 }) }}
          <a-tag color="blue" :bordered="false">{{ s.destWarehouse || $t('ecomFbaInbound.placement.optimized') }}</a-tag>
          <span class="sub-text">{{ $t('ecomFbaInbound.transport.units', { n: qty(s.totalQty), b: boxCount(s) }) }}</span>
        </template>
        <template v-if="active">
          <a-table row-key="id" size="small" :columns="columns" :data-source="optionsOf(s)" :pagination="optionsOf(s).length > 8 ? { pageSize: 8, size: 'small' } : false"
                   :row-selection="{ type: 'radio', selectedRowKeys: selected[s.shipmentId] ? [selected[s.shipmentId]] : [], onChange: (k) => (selected[s.shipmentId] = k[0]) }"
                   :custom-row="(r) => ({ onClick: () => (selected[s.shipmentId] = r.id) })" :locale="{ emptyText: $t('ecomFbaInbound.transport.empty') }">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'solution'"><DictTag type="ecom_fba_shipping_solution" :value="record.shippingSolution" /></template>
              <template v-else-if="column.key === 'mode'"><DictTag type="ecom_fba_shipping_mode" :value="record.shippingMode" /></template>
              <template v-else-if="column.key === 'carrier'">{{ record.carrierName || record.carrierCode || '-' }}</template>
              <template v-else-if="column.key === 'quote'">
                <template v-if="record.quoteAmount != null">
                  <b>{{ feeText(record.quoteAmount, record.quoteCurrency) }}</b>
                  <div v-if="record.quoteExpiration" class="sub-text">{{ expireText(record.quoteExpiration) }}</div>
                </template>
                <span v-else class="sub-text">{{ $t('ecomFbaInbound.transport.ownPay') }}</span>
              </template>
              <template v-else-if="column.key === 'window'">{{ record.windowRequired ? $t('ecomFbaInbound.transport.windowRequired') : '-' }}</template>
            </template>
          </a-table>
          <div class="window">
            <span>{{ $t('ecomFbaInbound.transport.window') }}</span>
            <span v-if="s.windowStart">{{ windowText({ start: s.windowStart, end: s.windowEnd }) }} <CheckCircleFilled class="done" /></span>
            <template v-if="(detail.windows[s.shipmentId] || []).length">
              <a-select v-model:value="windows[s.shipmentId]" show-search option-filter-prop="label" :options="windowOptions(s)" :placeholder="$t('ecomFbaInbound.transport.selectWindow')" class="window-select" />
              <a-button size="small" :disabled="busy || !windows[s.shipmentId]" @click="confirmWindow(s)">{{ $t('ecomFbaInbound.transport.confirmWindow') }}</a-button>
            </template>
            <span v-else-if="!s.windowStart" class="sub-text">{{ $t(needWindow(s) ? 'ecomFbaInbound.transport.windowNeeded' : 'ecomFbaInbound.transport.windowOptional') }}</span>
          </div>
        </template>
        <a-descriptions v-else size="small" :column="{ xs: 1, sm: 2, lg: 4 }">
          <a-descriptions-item :label="$t('ecomFbaInbound.transport.solution')"><DictTag type="ecom_fba_shipping_solution" :value="s.shippingSolution" /></a-descriptions-item>
          <a-descriptions-item :label="$t('ecomFbaInbound.transport.mode')"><DictTag type="ecom_fba_shipping_mode" :value="s.shippingMode" /></a-descriptions-item>
          <a-descriptions-item :label="$t('ecomFbaInbound.transport.carrier')">{{ s.carrierName || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomFbaInbound.transport.quote')">{{ s.quoteAmount == null ? '-' : feeText(s.quoteAmount, s.quoteCurrency) }}</a-descriptions-item>
          <a-descriptions-item v-if="s.windowStart" :label="$t('ecomFbaInbound.transport.window')" :span="2">{{ windowText({ start: s.windowStart, end: s.windowEnd }) }}</a-descriptions-item>
          <a-descriptions-item v-if="s.voidableUntil" :label="$t('ecomFbaInbound.transport.voidableUntil')" :span="2">{{ s.voidableUntil }}</a-descriptions-item>
        </a-descriptions>
      </a-card>

      <div v-if="active && confirmable && detail.transportOptions.length" class="footer">
        <span>{{ $t('ecomFbaInbound.common.transportFee') }} <b>{{ allSelected ? feeText(total, currency) : '-' }}</b></span>
        <a-button type="primary" :loading="busy" :disabled="!allSelected" @click="confirm"><template #icon><CheckOutlined /></template>{{ $t('ecomFbaInbound.transport.confirm') }}</a-button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, h, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import dayjs from 'dayjs'
import { Modal } from 'ant-design-vue'
import { CalendarOutlined, CarOutlined, CheckCircleFilled, CheckOutlined, SendOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import BoxGroups from './BoxGroups.vue'
import { confirmFbaTransport, confirmFbaWindows, generateFbaTransport, generateFbaWindows, submitFbaPacking } from '@/api/ecom/fbaInbound'
import { useUserStore } from '@/store/user'
import { FbaShippingSolution } from '@/constants/enums'
import { qty, sumBy } from '@/utils/number'
import { expireText, feeText, isPacked } from './fbaPlan'

/**
 * 第 4 步 运输：跳过了装箱的先按货件装箱；生成运输方案后为每个货件选择承运方案（自选承运商排在前面，合作承运商显示报价），
 * 需要时确认送仓时间窗，最后一次确认全部货件（不可更改，二次确认显示运费）
 */
const props = defineProps({ detail: { type: Object, required: true }, active: Boolean, busy: Boolean, run: { type: Function, required: true } })
const { t } = useI18n()
const userStore = useUserStore()
const submittable = userStore.hasPerm('ecom:fbaInbound:submit')
const confirmable = userStore.hasPerm('ecom:fbaInbound:confirm')

const columns = [
  { title: t('ecomFbaInbound.transport.solution'), key: 'solution', width: 160 },
  { title: t('ecomFbaInbound.transport.mode'), key: 'mode', width: 140 },
  { title: t('ecomFbaInbound.transport.carrier'), key: 'carrier' },
  { title: t('ecomFbaInbound.transport.quote'), key: 'quote', width: 220 },
  { title: t('ecomFbaInbound.transport.window'), key: 'window', width: 130 }
]
const today = dayjs().format('YYYY-MM-DD')
const readyDate = ref(props.detail.readyDate && props.detail.readyDate >= today ? props.detail.readyDate : dayjs().add(1, 'day').format('YYYY-MM-DD'))
/** 每个货件选择的运输方案、送仓时间窗：{ 货件 ID: 方案 ID } */
const selected = reactive({})
const windows = reactive({})

const isOwn = (o) => o.shippingSolution === FbaShippingSolution.USE_YOUR_OWN_CARRIER
const byShipment = computed(() => {
  const map = {}
  for (const s of props.detail.shipments) {
    map[s.shipmentId] = props.detail.transportOptions
      .filter((o) => o.shipmentId === s.shipmentId)
      .sort((a, b) => Number(isOwn(b)) - Number(isOwn(a)) || Number(a.quoteAmount || 0) - Number(b.quoteAmount || 0))
  }
  return map
})
const optionsOf = (s) => byShipment.value[s.shipmentId] || []
const chosen = computed(() => props.detail.shipments.map((s) => optionsOf(s).find((o) => o.id === selected[s.shipmentId])))
const allSelected = computed(() => chosen.value.length > 0 && chosen.value.every(Boolean))
const total = computed(() => sumBy(chosen.value.filter(Boolean), 'quoteAmount'))
const currency = computed(() => chosen.value.find((o) => o?.quoteCurrency)?.quoteCurrency)
const needWindow = (s) => optionsOf(s).find((o) => o.id === selected[s.shipmentId])?.windowRequired
const boxCount = (s) => props.detail.boxGroups.find((g) => g.groupId === s.shipmentId)?.boxes.length || 0

// 重新生成后方案 ID 会变，去掉已不存在的选择；时间窗默认选中已确认的
watch(
  () => props.detail,
  (d) => {
    for (const s of d.shipments) {
      if (!d.transportOptions.some((o) => o.id === selected[s.shipmentId])) delete selected[s.shipmentId]
      if (!(d.windows[s.shipmentId] || []).some((w) => w.id === windows[s.shipmentId])) windows[s.shipmentId] = s.windowOptionId || undefined
    }
  },
  { immediate: true }
)

const windowText = (w) => `${String(w.start).slice(0, 10)} ~ ${String(w.end).slice(0, 10)}`
const windowOptions = (s) =>
  props.detail.windows[s.shipmentId].map((w) => ({
    value: w.id,
    label: `${windowText(w)}  ${t(`ecomFbaInbound.window.${w.availability}`)}`,
    disabled: w.availability === 'BLOCKED'
  }))
const exec = (fn) => props.run(fn).catch(() => {})
const confirmWindow = (s) => exec(() => confirmFbaWindows(props.detail.id, [{ shipmentId: s.shipmentId, optionId: windows[s.shipmentId] }]))

function confirm() {
  const selections = props.detail.shipments.map((s) => ({ shipmentId: s.shipmentId, optionId: selected[s.shipmentId] }))
  const amount = total.value
  Modal.confirm({
    title: t('ecomFbaInbound.transport.confirmTitle'),
    content: () =>
      h('div', [
        h('p', { class: 'fba-confirm-fee' }, `${t('ecomFbaInbound.common.transportFee')}：${feeText(amount, currency.value)}`),
        h('p', t(amount > 0 ? 'ecomFbaInbound.transport.confirmPartnered' : 'ecomFbaInbound.transport.confirmOwn'))
      ]),
    okType: 'danger',
    okText: t('ecomFbaInbound.transport.confirmOk'),
    onOk: () => props.run(() => confirmFbaTransport(props.detail.id, selections, amount))
  })
}
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.shipment {
  margin-bottom: 12px;
}
.window {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
}
.window-select {
  width: 320px;
}
.footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
}
.footer b {
  font-size: 18px;
}
.done {
  color: var(--ant-color-success, #52c41a);
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
  font-weight: normal;
}
</style>
