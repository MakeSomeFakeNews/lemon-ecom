<template>
  <div>
    <a-alert :type="pending.length ? 'info' : 'success'" show-icon class="block" :message="$t(pending.length ? 'ecomFbaInbound.finish.hint' : 'ecomFbaInbound.finish.done')" />
    <div class="block">
      <a-space wrap>
        <a-button v-if="pending.length && can('generate') && active" type="primary" :loading="busy" @click="openGenerate">
          <template #icon><FileAddOutlined /></template>{{ $t('ecomFbaInbound.finish.generate') }}
        </a-button>
        <a-button v-if="can('track') && active" :disabled="busy" @click="exec(() => syncFbaReceipts(detail.id), 'ecomFbaInbound.finish.synced')">
          <template #icon><SyncOutlined /></template>{{ $t('ecomFbaInbound.finish.syncReceipts') }}
        </a-button>
      </a-space>
    </div>

    <a-card v-for="(s, i) in detail.shipments" :key="s.shipmentId" size="small" class="shipment">
      <template #title>
        {{ s.confirmationId || $t('ecomFbaInbound.common.shipmentN', { n: i + 1 }) }}
        <a-tag color="blue" :bordered="false">{{ s.destWarehouse || $t('ecomFbaInbound.placement.optimized') }}</a-tag>
        <DictTag type="ecom_fba_shipment_status" :value="s.amazonStatus" />
      </template>
      <template v-if="can('track')" #extra>
        <a-space>
          <a-dropdown :disabled="!s.confirmationId">
            <a-button size="small" :loading="labelLoading === s.shipmentId"><template #icon><PrinterOutlined /></template>{{ $t('ecomFbaInbound.label.download') }}</a-button>
            <template #overlay>
              <a-menu @click="({ key }) => downloadLabels(s, key)">
                <a-menu-item v-for="p in LABEL_PAGE_TYPES" :key="p.value">{{ p.label() }}</a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
          <a-button v-if="isOwn(s) && active" size="small" :disabled="busy" @click="openTracking(s)"><template #icon><CarOutlined /></template>{{ $t('ecomFbaInbound.tracking.title') }}</a-button>
        </a-space>
      </template>
      <a-descriptions size="small" :column="{ xs: 1, sm: 2, lg: 4 }">
        <a-descriptions-item :label="$t('ecomFbaInbound.finish.inbound')">
          <template v-if="linked(s)">
            <router-link v-if="userStore.hasPerm('ecom:inbound:list')" :to="{ path: '/ecom/inbound', query: { id: s.inboundId } }">{{ s.inboundNo }}</router-link>
            <span v-else>{{ s.inboundNo }}</span>
            <DictTag type="ecom_inbound_status" :value="s.inboundStatus" class="gap" />
          </template>
          <span v-else class="sub-text">{{ $t('ecomFbaInbound.finish.notGenerated') }}</span>
        </a-descriptions-item>
        <a-descriptions-item :label="$t('ecomFbaInbound.transport.carrier')">{{ s.carrierName || '-' }} <DictTag type="ecom_fba_shipping_mode" :value="s.shippingMode" /></a-descriptions-item>
        <a-descriptions-item :label="$t('ecomFbaInbound.common.trackingNo')">{{ s.trackingNo || '-' }}</a-descriptions-item>
        <a-descriptions-item :label="$t('ecomFbaInbound.finish.syncTime')">{{ s.receiptSyncTime || '-' }}</a-descriptions-item>
        <a-descriptions-item :label="$t('ecomFbaInbound.common.destination')" :span="4">{{ s.destAddress || '-' }}</a-descriptions-item>
      </a-descriptions>
      <a-table row-key="id" size="small" :columns="columns" :data-source="s.items" :pagination="false">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'qty'">{{ qty(record.qty) }}</template>
          <template v-else-if="column.key === 'receivedQty'">
            <span v-if="record.receivedQty != null" :class="{ warn: Number(record.receivedQty) < Number(record.qty) }">{{ qty(record.receivedQty) }}</span>
            <span v-else>-</span>
          </template>
        </template>
      </a-table>
    </a-card>

    <a-modal v-model:open="generateOpen" :title="$t('ecomFbaInbound.finish.generate')" width="min(760px, 100vw)" :confirm-loading="busy" @ok="generate">
      <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.finish.generateHint')" />
      <a-form layout="vertical">
        <a-form-item v-for="s in pending" :key="s.shipmentId" :label="`${s.confirmationId || s.shipmentId}（${s.destWarehouse || '-'}，${qty(s.totalQty)}）`">
          <a-select v-model:value="links[s.shipmentId]" allow-clear show-search :filter-option="false" :options="inboundOptions" :placeholder="$t('ecomFbaInbound.finish.createNew')"
                    @search="searchInbounds" />
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="trackingOpen" :title="$t('ecomFbaInbound.tracking.title')" width="min(640px, 100vw)" :confirm-loading="busy" @ok="saveTracking">
      <template v-if="tracking">
        <a-alert type="info" show-icon class="block" :message="$t(tracking.small ? 'ecomFbaInbound.tracking.spdHint' : 'ecomFbaInbound.tracking.ltlHint')" />
        <a-form layout="vertical">
          <a-form-item :label="$t(tracking.small ? 'ecomFbaInbound.tracking.common' : 'ecomFbaInbound.tracking.freightBill')">
            <a-input v-model:value="tracking.trackingNo" :maxlength="64" />
          </a-form-item>
          <a-form-item v-if="!tracking.small" :label="$t('ecomFbaInbound.tracking.billOfLading')"><a-input v-model:value="tracking.billOfLading" :maxlength="64" /></a-form-item>
        </a-form>
        <a-table v-if="tracking.small" row-key="boxNo" size="small" :columns="trackingColumns" :data-source="tracking.boxes" :pagination="false" :scroll="{ y: 320 }">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'box'">#{{ record.boxNo }} <span class="sub-text">{{ record.amazonBoxId }}</span></template>
            <a-input v-else-if="column.key === 'trackingNo'" v-model:value="record.trackingNo" size="small" :maxlength="64" :placeholder="tracking.trackingNo" />
          </template>
        </a-table>
      </template>
    </a-modal>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { CarOutlined, FileAddOutlined, PrinterOutlined, SyncOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import { fbaBoxLabels, generateFbaInbounds, syncFbaReceipts, updateFbaTracking } from '@/api/ecom/fbaInbound'
import { pageEcomInbound } from '@/api/ecom/inbound'
import { useUserStore } from '@/store/user'
import { FbaShippingSolution, InboundStatus } from '@/constants/enums'
import { qty } from '@/utils/number'
import { isSmallParcel, LABEL_PAGE_TYPES } from './fbaPlan'
import { useLatest } from '@/composables/useLatest'

/** 第 5 步 完成：为各亚马逊货件生成或关联头程货件（之后在「头程货件」中发运、签收），下载箱标、回传运单号、同步接收数量 */
const props = defineProps({ detail: { type: Object, required: true }, active: Boolean, busy: Boolean, run: { type: Function, required: true } })
const { t } = useI18n()
const userStore = useUserStore()
const can = (perm) => userStore.hasPerm(`ecom:fbaInbound:${perm}`)

const columns = [
  { title: t('ecom.common.sellerSku'), dataIndex: 'sellerSku' },
  { title: 'FNSKU', dataIndex: 'fnsku', width: 140 },
  { title: t('ecomFbaInbound.common.qty'), key: 'qty', width: 110, align: 'right' },
  { title: t('ecomFbaInbound.finish.receivedQty'), key: 'receivedQty', width: 130, align: 'right' }
]
const linked = (s) => s.inboundId && s.inboundStatus && s.inboundStatus !== InboundStatus.CANCELLED
const pending = computed(() => props.detail.shipments.filter((s) => !linked(s)))
const isOwn = (s) => s.shippingSolution === FbaShippingSolution.USE_YOUR_OWN_CARRIER
const exec = (fn, success) => props.run(fn, success).catch(() => {})

// ---------------------------------------------------------------- 生成 / 关联头程货件
const generateOpen = ref(false)
const links = reactive({})
const inboundOptions = ref([])
let timer = null
const latestLoadInbounds = useLatest()
async function loadInbounds(keyword) {
  const isCurrent = latestLoadInbounds.begin()
  const res = await pageEcomInbound({ storeId: props.detail.storeId, keyword: keyword || undefined, current: 1, size: 30 })
  if (!isCurrent()) return
  inboundOptions.value = res.records
    .filter((r) => r.status !== InboundStatus.CANCELLED)
    .map((r) => ({ value: r.id, label: `${r.docNo}  ${r.shipmentId || ''}  ${qty(r.totalQty)}` }))
}
function searchInbounds(kw) {
  clearTimeout(timer)
  timer = setTimeout(() => loadInbounds(kw), 300)
}
function openGenerate() {
  Object.keys(links).forEach((k) => delete links[k])
  loadInbounds()
  generateOpen.value = true
}
async function generate() {
  const list = Object.entries(links).filter(([, id]) => id).map(([shipmentId, inboundId]) => ({ shipmentId, inboundId }))
  await props.run(() => generateFbaInbounds(props.detail.id, list), 'ecomFbaInbound.finish.generated')
  generateOpen.value = false
}

// ---------------------------------------------------------------- 箱标
const labelLoading = ref()
/** 先打开空白页再跳转，避免请求返回后被浏览器拦截弹窗 */
async function downloadLabels(s, pageType) {
  const win = window.open('', '_blank')
  labelLoading.value = s.shipmentId
  try {
    const url = await fbaBoxLabels(props.detail.id, { shipmentId: s.shipmentId, pageType })
    if (win) {
      win.opener = null
      win.location.href = url
    } else window.location.href = url
  } catch {
    win?.close()
  } finally {
    labelLoading.value = undefined
  }
}

// ---------------------------------------------------------------- 运单号
const trackingOpen = ref(false)
const tracking = ref()
const trackingColumns = [
  { title: t('ecomFbaInbound.box.boxNo'), key: 'box', width: 260 },
  { title: t('ecomFbaInbound.common.trackingNo'), key: 'trackingNo' }
]
function openTracking(s) {
  const boxes = props.detail.boxGroups.find((g) => g.groupId === s.shipmentId)?.boxes || []
  tracking.value = {
    shipmentId: s.shipmentId,
    small: isSmallParcel(s.shippingMode),
    trackingNo: s.trackingNo || s.inboundTrackingNo || '',
    billOfLading: '',
    boxes: boxes.map((b) => ({ boxNo: b.boxNo, amazonBoxId: b.amazonBoxId, trackingNo: b.trackingNo || '' }))
  }
  trackingOpen.value = true
}
async function saveTracking() {
  const v = tracking.value
  await props.run(() =>
    updateFbaTracking(props.detail.id, {
      shipmentId: v.shipmentId,
      trackingNo: v.trackingNo || null,
      billOfLading: v.billOfLading || null,
      boxes: v.small ? v.boxes.map((b) => ({ boxNo: b.boxNo, trackingNo: b.trackingNo || null })) : null
    })
  )
  trackingOpen.value = false
}
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.shipment {
  margin-bottom: 12px;
}
.gap {
  margin-left: 6px;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.warn {
  color: var(--ant-color-warning, #faad14);
}
</style>
