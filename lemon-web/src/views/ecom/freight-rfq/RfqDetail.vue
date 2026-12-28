<template>
  <SubPage :open="open" :title="detail ? $t('ecomRfq.rfq.detailTitle', { no: detail.rfqNo }) : $t('ecomRfq.rfq.title')" @close="open = false">
    <template v-if="detail" #title>
      <span class="title-no">{{ $t('ecomRfq.rfq.detailTitle', { no: detail.rfqNo }) }}</span>
      <DictTag type="ecom_freight_rfq_status" :value="detail.status" class="title-tag" />
    </template>
    <template v-if="detail" #extra>
      <a-space wrap>
        <a-button v-for="a in actions" :key="a.key" :type="a.primary ? 'primary' : 'default'" :danger="a.danger" @click="a.run"><template #icon><component :is="a.icon" /></template>{{ a.label }}</a-button>
      </a-space>
    </template>
    <a-spin :spinning="loading">
      <a-skeleton v-if="!detail" active :paragraph="{ rows: 8 }" />
      <template v-else>
        <div class="section-title">{{ $t('ecomRfq.rfq.cargo') }}</div>
        <a-descriptions :column="{ xs: 1, sm: 2, lg: 4 }" size="small" class="block">
          <a-descriptions-item :label="$t('ecomRfq.rfq.dest')">{{ [detail.destCountry, detail.destWarehouse, detail.destPostcode].filter(Boolean).join(' · ') }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.shipFrom')">{{ detail.shipFrom || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.boxCount')">{{ detail.boxCount }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.weight')">{{ qty(detail.weight, 3) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.volume')">{{ qty(detail.volume) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.volumeWeight')">{{ volumeWeight }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.cargoNature')">
            <DictTag v-for="n in (detail.cargoNature || '').split(',').filter(Boolean)" :key="n" type="ecom_cargo_nature" :value="n" />
          </a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.cargoDesc')">{{ detail.cargoDesc || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.expectDays')">{{ detail.expectDays ?? '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.readyDate')">{{ detail.readyDate || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.deadline')">
            {{ detail.deadline }}
            <a v-if="isInquiring(detail) && can('ecom:freightRfq:invite')" @click="openDeadline">{{ $t('common.action.modify') }}</a>
          </a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.sourceDoc')">{{ detail.inboundNo || detail.planNo || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.appliedTo')">{{ detail.appliedInboundNo ? `${detail.appliedInboundNo} (${detail.applyTime})` : '-' }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.note" :label="$t('ecomRfq.rfq.note')" :span="2">{{ detail.note }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.remark" :label="$t('ecomRfq.rfq.remark')" :span="2">{{ detail.remark }}</a-descriptions-item>
        </a-descriptions>

        <div class="items-head">
          <span class="section-title plain">{{ $t('ecomRfq.rfq.forwarders') }}</span>
          <a-button v-if="isInquiring(detail) && can('ecom:freightRfq:invite')" size="small" @click="adding.open = true"><template #icon><PlusOutlined /></template>{{ $t('ecomRfq.rfq.addSupplier') }}</a-button>
        </div>
        <a-table row-key="id" size="small" :columns="supplierColumns" :data-source="detail.suppliers" :pagination="false" :scroll="{ x: supplierWidth }" class="block">
          <template #bodyCell="{ column, record }">
            <DictTag v-if="column.key === 'status'" type="ecom_freight_rfq_supplier_status" :value="record.status" />
            <template v-else-if="column.key === 'link'">
              <a-tag v-if="record.linkActive" color="green">{{ $t('ecomRfq.link.active', { time: record.tokenExpireTime }) }}</a-tag>
              <span v-else class="sub-text">{{ $t('ecomRfq.link.inactive') }}</span>
            </template>
            <TableActions v-else-if="column.key === 'action'" :actions="supplierActions(record)" />
          </template>
        </a-table>

        <div class="section-title">{{ $t('ecomRfq.rfq.compare') }}<span class="hint">{{ $t('ecomRfq.rfq.compareHint') }}</span></div>
        <QuoteTable :quotes="detail.quotes" class="block">
          <template v-if="isInquiring(detail) && can('ecom:freightRfq:award')" #action="{ record }">
            <a-button type="link" size="small" :disabled="record.expired || record.rateMissing" @click="award(detail.id, record.id, record)">{{ $t('ecomRfq.quote.award') }}</a-button>
          </template>
        </QuoteTable>

        <div class="section-title">{{ $t('ecomRfq.history.recent', { country: detail.destCountry }) }}</div>
        <QuoteTable :quotes="history" show-rfq />
      </template>
    </a-spin>

    <LinksModal ref="linksRef" />
    <QuoteModal ref="quoteRef" @done="after" />
    <ApplyModal ref="applyRef" @done="after" />
    <a-modal v-model:open="adding.open" :title="$t('ecomRfq.rfq.addSupplier')" :confirm-loading="adding.saving" @ok="addSuppliers"><CarrierMultiSelect v-model:value="adding.ids" class="full" /></a-modal>
    <a-modal v-model:open="deadline.open" :title="$t('ecomRfq.rfq.deadline')" :confirm-loading="deadline.saving" @ok="saveDeadline">
      <a-date-picker v-model:value="deadline.value" show-time value-format="YYYY-MM-DD HH:mm:ss" :allow-clear="false" class="full" />
    </a-modal>
  </SubPage>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import { DeleteOutlined, EditOutlined, FormOutlined, ImportOutlined, LinkOutlined, PlusOutlined, RollbackOutlined, SendOutlined, StopOutlined } from '@ant-design/icons-vue'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import ApplyModal from './ApplyModal.vue'
import CarrierMultiSelect from './CarrierMultiSelect.vue'
import LinksModal from './LinksModal.vue'
import QuoteModal from './QuoteModal.vue'
import QuoteTable from './QuoteTable.vue'
import {
  addFreightRfqSuppliers, awardFreightQuote, cancelFreightRfq, changeFreightDeadline, deleteFreightRfq, freightQuoteHistory, getFreightRfq, inviteFreightRfq, renewFreightLink, revokeFreightLink,
  unawardFreightQuote
} from '@/api/ecom/freightRfq'
import { useAction } from '@/composables/useAction'
import { useLatest } from '@/composables/useLatest'
import { sumWidth } from '@/composables/useColumns'
import { useUserStore } from '@/store/user'
import { money, qty } from '@/utils/number'
import { canCancel, canDelete, canUnaward, isAwarded, isDraft, isInquiring } from './rfq'

/** 询价单详情子页：发出询价与报价链接、代录报价、比价选定、写回头程货件；下方列出同一目的国最近的历史报价。ref 调用 open(id)、reload() */
const emit = defineEmits(['changed', 'edit'])
const { t } = useI18n()
const userStore = useUserStore()
const can = (p) => userStore.hasPerm(p)
const HISTORY_SIZE = 10

const supplierColumns = [
  { title: t('ecomRfq.rfq.supplier'), dataIndex: 'supplierName', width: 200, ellipsis: true },
  { title: t('common.field.status'), key: 'status', width: 100 },
  { title: t('ecomRfq.link.link'), key: 'link', width: 240 },
  { title: t('ecomRfq.link.lastView'), dataIndex: 'lastViewTime', width: 170 },
  { title: t('ecomRfq.link.lastQuote'), dataIndex: 'lastQuoteTime', width: 170 },
  actionColumn(3)
]
const supplierWidth = sumWidth(supplierColumns)

const open = ref(false)
const loading = ref(false)
const detail = ref()
const history = ref([])
const linksRef = ref()
const quoteRef = ref()
const applyRef = ref()
const latest = useLatest()
let currentId

/** 体积重（kg）= 体积 × 1000000 ÷ 系数 */
const volumeWeight = computed(() => (detail.value.volume != null ? `${qty((Number(detail.value.volume) * 1e6) / detail.value.volumeDivisor, 3)} (÷${detail.value.volumeDivisor})` : '-'))

async function load(id) {
  const isCurrent = latest.begin()
  loading.value = true
  try {
    const d = await getFreightRfq(id)
    if (!isCurrent()) return
    detail.value = d
    const { records } = await freightQuoteHistory({ destCountry: d.destCountry, excludeRfqId: id, current: 1, size: HISTORY_SIZE })
    if (isCurrent()) history.value = records
  } finally {
    if (isCurrent()) loading.value = false
  }
}
function show(id) {
  currentId = id
  detail.value = undefined
  history.value = []
  open.value = true
  return load(id)
}
const reload = () => (open.value && currentId ? load(currentId) : undefined)
async function after() {
  await load(currentId)
  emit('changed')
}
/** 生成了链接的操作：先显示链接（只有这一次），再刷新 */
const showLinks = (links) => {
  linksRef.value.open(links)
  return after()
}

const invite = useAction(inviteFreightRfq, { confirm: () => ({ title: t('ecomRfq.rfq.inviteConfirm', { n: detail.value.suppliers.length }), content: t('ecomRfq.rfq.inviteContent') }), successKey: false, reload: showLinks })
const renew = useAction(renewFreightLink, { successKey: false, reload: showLinks })
const revoke = useAction(revokeFreightLink, { reload: after })
const award = useAction((id, quoteId) => awardFreightQuote(id, quoteId), {
  confirm: (_, __, q) => ({ title: t('ecomRfq.quote.awardConfirm', { name: q.supplierName, channel: q.channelName }), content: t('ecomRfq.quote.awardContent', { amount: money(q.totalBase) }) }),
  reload: after
})
const unaward = useAction(unawardFreightQuote, { confirm: () => t('ecomRfq.quote.unawardConfirm'), reload: after })
const cancel = useAction(cancelFreightRfq, { confirm: () => ({ title: t('ecomRfq.rfq.cancelConfirm', { no: detail.value.rfqNo }), okType: 'danger' }), reload: after })
const remove = useAction(deleteFreightRfq, {
  confirm: () => ({ title: t('ecomRfq.rfq.deleteConfirm', { no: detail.value.rfqNo }), okType: 'danger' }),
  successKey: 'common.msg.deleteSuccess',
  reload: () => {
    open.value = false
    emit('changed')
  }
})

const supplierActions = (s) => [
  { key: 'quote', label: t('ecomRfq.quote.enter'), icon: FormOutlined, perm: 'ecom:freightRfq:quote', show: isInquiring(detail.value), onClick: () => quoteRef.value.open(detail.value, s) },
  { key: 'link', label: t('ecomRfq.link.renew'), icon: LinkOutlined, perm: 'ecom:freightRfq:invite', show: isInquiring(detail.value),
    confirm: s.linkActive ? { title: t('ecomRfq.link.renewConfirm') } : undefined, onClick: () => renew(detail.value.id, s.id) },
  { key: 'revoke', label: t('ecomRfq.link.revoke'), icon: StopOutlined, danger: true, perm: 'ecom:freightRfq:invite', show: s.linkActive,
    confirm: { title: t('ecomRfq.link.revokeConfirm', { name: s.supplierName }), okType: 'danger' }, onClick: () => revoke(detail.value.id, s.id) }
]

const adding = reactive({ open: false, saving: false, ids: [] })
async function addSuppliers() {
  if (!adding.ids.length) return message.warning(t('ecomRfq.rfq.suppliersPh'))
  adding.saving = true
  try {
    const links = await addFreightRfqSuppliers(detail.value.id, adding.ids)
    Object.assign(adding, { open: false, ids: [] })
    await showLinks(links)
  } finally {
    adding.saving = false
  }
}
const deadline = reactive({ open: false, saving: false, id: undefined, value: undefined })
const openDeadline = () => Object.assign(deadline, { open: true, id: detail.value.id, value: detail.value.deadline })
async function saveDeadline() {
  deadline.saving = true
  try {
    await changeFreightDeadline(deadline.id, deadline.value)
    deadline.open = false
    message.success(t('common.msg.saveSuccess'))
    await after()
  } finally {
    deadline.saving = false
  }
}

const actions = computed(() => {
  const d = detail.value
  const id = d.id
  return [
    { key: 'delete', show: canDelete(d) && can('ecom:freightRfq:remove'), label: t('common.action.delete'), icon: DeleteOutlined, danger: true, run: () => remove(id) },
    { key: 'cancel', show: canCancel(d) && can('ecom:freightRfq:edit'), label: t('ecomRfq.rfq.cancel'), icon: StopOutlined, danger: true, run: () => cancel(id) },
    { key: 'edit', show: isDraft(d) && can('ecom:freightRfq:edit'), label: t('common.action.edit'), icon: EditOutlined, run: () => emit('edit', d) },
    { key: 'invite', show: isDraft(d) && can('ecom:freightRfq:invite'), label: t('ecomRfq.rfq.invite'), icon: SendOutlined, primary: true, run: () => invite(id) },
    { key: 'unaward', show: canUnaward(d) && can('ecom:freightRfq:award'), label: t('ecomRfq.quote.unaward'), icon: RollbackOutlined, run: () => unaward(id) },
    { key: 'apply', show: isAwarded(d) && can('ecom:freightRfq:apply'), label: t('ecomRfq.apply.title'), icon: ImportOutlined, primary: true, run: () => applyRef.value.open(d) }
  ].filter((a) => a.show)
})
defineExpose({ open: show, reload })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.full {
  width: 100%;
}
.title-no {
  font-weight: 600;
}
.title-tag {
  margin-left: 8px;
  vertical-align: 1px;
}
.section-title {
  margin: 4px 0 10px;
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
.section-title.plain {
  margin: 0;
}
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.hint {
  margin-left: 8px;
  font-weight: normal;
}
.hint,
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
