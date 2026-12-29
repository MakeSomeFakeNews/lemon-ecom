<template>
  <SubPage :open="open" :title="detail ? $t('ecomOwh.tr.detailTitle', { no: detail.transferNo }) : ''" @close="open = false">
    <template v-if="detail" #title>
      <span class="doc-title">{{ $t('ecomOwh.tr.detailTitle', { no: detail.transferNo }) }}</span>
      <DictTag type="ecom_owh_transfer_status" :value="detail.status" />
    </template>
    <template v-if="detail && actions.length" #extra>
      <OwhDocActions :actions="actions" />
    </template>
    <a-spin :spinning="loading">
      <template v-if="detail">
        <OwhFlowSteps :flow="transferFlow(detail)" />
        <a-alert v-if="missingOrigin" type="warning" show-icon class="block" :message="$t(timeOnly ? 'ecomOwh.tr.originTimeOnly' : 'ecomOwh.tr.originTip')">
          <template v-if="userStore.hasPerm('ecom:owhTransfer:cancel') && userStore.hasPerm('ecom:owhAccount:mapping')" #action>
            <a-button size="small" @click="openOrigin(detail)">{{ $t('ecomOwh.tr.restoreOrigin') }}</a-button>
          </template>
        </a-alert>
        <a-alert v-if="detail.lateOrderNo" type="warning" show-icon class="block" :message="$t('ecomOwh.tr.lateTip', { no: detail.lateOrderNo })">
          <template #description>
            <div v-for="entry in detail.lateOrigins" :key="entry.id">{{ $t('ecomOwh.tr.lateOrigin', entry) }}</div>
          </template>
        </a-alert>
        <a-alert v-else-if="detail.pendingPushId" type="warning" show-icon class="block" :message="$t('ecomOwh.tr.pendingTip', { no: detail.transferNo })" />
        <a-alert v-if="detail.errorMsg" type="warning" show-icon class="block" :message="$t('ecomOwh.common.errorMsg')" :description="detail.errorMsg" />
        <div class="section-title">{{ $t('ecomOwh.section.basic') }}</div>
        <a-descriptions :column="{ xs: 1, sm: 2, lg: 3 }" size="small" class="block">
          <a-descriptions-item :label="$t('ecomOwh.tr.from')">{{ whText(detail.fromWarehouseName, detail.fromOwhCode) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.to')">{{ whText(detail.toWarehouseName, detail.toOwhCode) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.product')">{{ detail.productCode || '-' }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.pushAccountId" :label="$t('ecomOwh.tr.originAccount')">{{ detail.pushAccountId }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.firstPushTime" :label="$t('ecomOwh.tr.firstPush')">{{ detail.firstPushTime }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.owhOutNo')">{{ detail.owhOutNo || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.owhStatus')">{{ detail.owhStatus || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.tracking')">{{ [detail.carrier, detail.trackingNo].filter(Boolean).join(' · ') || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.transferDoc')">{{ detail.transferDocNo || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.inbound')">
            <template v-if="detail.inboundId">
              <a @click="router.push({ path: '/ecom/owh-inbound', query: { id: detail.inboundId } })">{{ detail.inboundNo }}</a>
              <DictTag v-if="detail.inboundStatus" type="ecom_owh_inbound_status" :value="detail.inboundStatus" class="tag" />
            </template>
            <span v-else>-</span>
          </a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.shipTime')">{{ detail.shipTime || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomOwh.tr.receiveTime')">{{ detail.receiveTime || '-' }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.remark" :label="$t('common.field.remark')" :span="3">{{ detail.remark }}</a-descriptions-item>
        </a-descriptions>
        <div class="section-title">{{ $t('ecomOwh.tr.items') }}</div>
        <a-table row-key="id" size="small" :columns="itemColumns" :data-source="detail.items || []" :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'material'">
              <div>{{ record.materialCode }}</div>
              <div class="sub-text">{{ record.materialName }} {{ record.materialSpec || '' }}</div>
            </template>
            <template v-else-if="column.key === 'qty'">{{ qty(record.qty) }}</template>
          </template>
        </a-table>
        <OwhDiffList :source-type="OwhDiffSource.TRANSFER" :source-id="detail.id" :refresh-key="detail.updateTime" />
      </template>
    </a-spin>
    <a-modal
      v-model:open="originOpen"
      :title="$t('ecomOwh.tr.originTitle', { no: originRecord?.transferNo })"
      :confirm-loading="savingOrigin"
      :ok-button-props="{ disabled: !origin.accountId || !origin.owhCode?.trim() || !origin.firstPushTime || !origin.evidence?.trim() }"
      @ok="saveOrigin"
    >
      <a-alert
        class="block"
        type="warning"
        :message="originTarget === 'LATE' ? $t('ecomOwh.tr.originLate', { no: originLateNo }) : $t(timeOnly ? 'ecomOwh.tr.originTimeOnly' : 'ecomOwh.tr.originMain')"
        :description="$t('ecomOwh.tr.originAction')"
      />
      <a-form layout="vertical">
        <a-form-item :label="$t('ecomOwh.tr.originAccount')" required>
          <a-input v-if="timeOnly" :value="origin.accountId" disabled />
          <a-select v-else v-model:value="origin.accountId" :options="accounts" show-search option-filter-prop="label" />
        </a-form-item>
        <a-form-item :label="$t('ecomOwh.tr.originCode')" required>
          <a-input v-model:value="origin.owhCode" :maxlength="64" :disabled="timeOnly" />
        </a-form-item>
        <a-form-item :label="$t('ecomOwh.tr.firstPush')" required>
          <a-date-picker v-model:value="origin.firstPushTime" show-time value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" />
        </a-form-item>
        <a-form-item :label="$t('ecomOwh.tr.originEvidence')" required>
          <a-input v-model:value="origin.evidence" :maxlength="255" />
        </a-form-item>
      </a-form>
    </a-modal>
  </SubPage>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import OwhDocActions from '@/components/ecom/owh/OwhDocActions.vue'
import OwhFlowSteps from '@/components/ecom/owh/OwhFlowSteps.vue'
import { CloseCircleOutlined, EditOutlined, ImportOutlined, SendOutlined, SyncOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { getOwhTransfer, owhAccountOptions, restoreOwhTransferOrigin } from '@/api/ecom/owh'
import OwhDiffList from '@/components/ecom/owh/OwhDiffList.vue'
import { OwhDiffSource, OwhTransferStatus } from '@/constants/enums'
import { useUserStore } from '@/store/user'
import { qty } from '@/utils/number'
import { canCancelTransfer, canReceiveTransfer, canSyncTransfer, transferFlow } from '../owh-outbound/owh'
import { useLatest } from '@/composables/useLatest'

/** 海外仓调拨单详情：调出 / 调入仓、调出服务商出库单、ERP 在途调拨单、调入海外仓入库单。open(id)、reload()；操作交给页面（事件带调拨单） */
const emit = defineEmits(['edit', 'submit', 'sync', 'receive', 'cancel', 'confirmLate', 'confirmNotAccepted', 'originChanged'])
const { t } = useI18n()
const router = useRouter()
const userStore = useUserStore()

const open = ref(false)
const loading = ref(false)
const detail = ref(null)
let currentId = null
const itemColumns = [
  { title: t('ecomOwh.stock.material'), key: 'material', width: 300 },
  { title: t('ecomOwh.tr.qty'), key: 'qty', width: 120, align: 'right' }
]
const whText = (name, code) => (code ? `${name}（${code}）` : `${name || '-'}（${t('ecomOwh.tr.local')}）`)

const originOpen = ref(false)
const originRecord = ref(null)
const origin = ref({})
const savingOrigin = ref(false)
const accounts = ref([])
const originTarget = ref(null)
const originLateNo = ref(null)
function firstMissingLate(d) {
  const remaining = d?.lateOrderNo?.split(',') || []
  for (const entry of d?.lateOrigins || []) {
    const index = remaining.indexOf(entry.owhOutNo)
    if (index >= 0) remaining.splice(index, 1)
  }
  return remaining[0]
}
const missingOrigin = computed(() => {
  const d = detail.value
  if (firstMissingLate(d)) return 'LATE'
  if (!d?.fromMappingId || d.firstPushTime) return null
  if (d.pushAccountId && d.pushOwhCode?.trim() && d.owhOutNo?.trim() && d.status === OwhTransferStatus.OUT_PUSHED) return 'MAIN'
  if (d.pushAccountId == null && d.pushOwhCode == null && (d.pendingPushId || d.status === OwhTransferStatus.OUT_PUSHED)) return 'MAIN'
  return null
})
const timeOnly = computed(() => missingOrigin.value === 'MAIN' && !!detail.value.pushAccountId)
async function openOrigin(d) {
  if (savingOrigin.value) return
  const options = timeOnly.value ? [] : await owhAccountOptions()
  if (!open.value || detail.value !== d || originOpen.value) return
  accounts.value = options.map((a) => ({ value: a.id, label: `${a.name} (${a.code}) · ${a.provider}` }))
  originRecord.value = d
  originTarget.value = missingOrigin.value
  originLateNo.value = firstMissingLate(d)
  origin.value = timeOnly.value ? { accountId: d.pushAccountId, owhCode: d.pushOwhCode } : {}
  originOpen.value = true
}
async function saveOrigin() {
  const d = originRecord.value
  if (!d || savingOrigin.value || d !== detail.value) return
  savingOrigin.value = true
  try {
    await restoreOwhTransferOrigin(d.id, {
      ...origin.value,
      target: originTarget.value,
      expectedLateOriginIds: (d.lateOrigins || []).map((e) => e.id).join(','),
      expectedPendingPushId: d.pendingPushId,
      expectedLateOrderNo: d.lateOrderNo,
      expectedOwhOutNo: d.owhOutNo
    })
    message.success(t(originTarget.value === 'LATE' ? 'ecomOwh.tr.originLateDone' : 'ecomOwh.tr.originDone'))
  } finally {
    originOpen.value = false
    savingOrigin.value = false
    // 超时也可能已经恢复。即使详情已关闭或切换，列表确认时也需要最新的来源明细 ID。
    emit('originChanged')
    if (currentId === d.id) await reload()
  }
}

const latestLoad = useLatest()
async function load(id) {
  const isCurrent = latestLoad.begin()
  loading.value = true
  try {
    const res = await getOwhTransfer(id)
    if (!isCurrent()) return
    detail.value = res
  } finally {
    if (isCurrent()) loading.value = false
  }
}
function show(id) {
  originOpen.value = false
  currentId = id
  detail.value = null
  open.value = true
  load(id)
}
const reload = () => (open.value && currentId ? load(currentId) : undefined)

const actions = computed(() => {
  const d = detail.value
  const out = []
  const draft = d?.status === OwhTransferStatus.DRAFT && !d.lateOrderNo
  if (d?.lateOrderNo && userStore.hasPerm('ecom:owhTransfer:cancel')) out.push({ key: 'confirmLate', label: t('ecomOwh.tr.confirmLate'), icon: CloseCircleOutlined, danger: true, run: () => emit('confirmLate', d.id, d.lateOrderNo, d.lateOrigins) })
  if (draft && d.pendingPushId) {
    if (userStore.hasPerm('ecom:owhTransfer:push')) out.push({ key: 'lookup', label: t('ecomOwh.tr.lookup'), icon: SyncOutlined, primary: true, run: () => emit('submit', d) })
    if (userStore.hasPerm('ecom:owhTransfer:cancel')) out.push({ key: 'confirmNotAccepted', label: t('ecomOwh.tr.notAccepted'), icon: CloseCircleOutlined, danger: true, run: () => emit('confirmNotAccepted', d.id, d.pendingPushId, d.transferNo) })
    return out
  }
  if (!d?.lateOrderNo && canCancelTransfer(d) && userStore.hasPerm('ecom:owhTransfer:cancel')) out.push({ key: 'cancel', label: t('ecomOwh.tr.cancel'), icon: CloseCircleOutlined, danger: true, run: () => emit('cancel', d) })
  if (draft && userStore.hasPerm('ecom:owhTransfer:add')) out.push({ key: 'edit', label: t('ecomOwh.tr.edit'), icon: EditOutlined, run: () => emit('edit', d) })
  if (draft && userStore.hasPerm('ecom:owhTransfer:push')) out.push({ key: 'submit', label: t('ecomOwh.tr.submit'), icon: SendOutlined, primary: true, run: () => emit('submit', d) })
  if (canSyncTransfer(d) && userStore.hasPerm('ecom:owhTransfer:sync')) out.push({ key: 'sync', label: t('ecomOwh.tr.sync'), icon: SyncOutlined, primary: true, run: () => emit('sync', d) })
  if (canReceiveTransfer(d) && userStore.hasPerm('ecom:owhTransfer:receive')) out.push({ key: 'receive', label: t('ecomOwh.tr.receive'), icon: ImportOutlined, primary: true, run: () => emit('receive', d) })
  return out
})

defineExpose({ open: show, reload })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.section-title {
  margin: 8px 0 12px;
  font-weight: 600;
}
.doc-title {
  margin-right: 8px;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.tag {
  margin-left: 6px;
}
</style>
