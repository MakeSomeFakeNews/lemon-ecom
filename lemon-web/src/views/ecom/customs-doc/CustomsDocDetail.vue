<template>
  <SubPage :open="open" :title="detail ? $t('ecomCustoms.doc.detailTitle', { no: detail.docNo }) : $t('ecomCustoms.doc.title')" @close="open = false">
    <template v-if="detail" #title>
      <span class="title-no">{{ $t('ecomCustoms.doc.detailTitle', { no: detail.docNo }) }}</span>
      <DictTag type="ecom_customs_status" :value="detail.status" class="title-tag" />
    </template>
    <template v-if="detail" #extra>
      <a-space wrap>
        <a-button v-for="a in actions" :key="a.key" :type="a.primary ? 'primary' : 'default'" :danger="a.danger" @click="a.run">
          <template #icon><component :is="a.icon" /></template>{{ a.label }}
        </a-button>
        <a-button @click="exportCustoms(detail)"><template #icon><DownloadOutlined /></template>{{ $t('ecomCustoms.doc.exportExcel') }}</a-button>
        <a-dropdown trigger="click">
          <a-button><template #icon><PrinterOutlined /></template>{{ $t('common.action.print') }}</a-button>
          <template #overlay>
            <a-menu @click="({ key }) => printCustoms(detail, key)">
              <a-menu-item v-for="k in PRINT_KINDS" :key="k">{{ $t(`ecomCustoms.doc.print.${k}`) }}</a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </a-space>
    </template>
    <a-spin :spinning="loading">
      <a-skeleton v-if="!detail" active :paragraph="{ rows: 8 }" />
      <template v-else>
        <div class="section-title">{{ $t('ecomCustoms.doc.headerInfo') }}</div>
        <a-descriptions :column="{ xs: 1, sm: 2, lg: 4 }" size="small" class="block">
          <a-descriptions-item :label="$t('ecomCustoms.doc.destCountry')">{{ detail.destCountry }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomCustoms.doc.declarationNo')">{{ detail.declarationNo || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomCustoms.doc.declareDate')">{{ detail.declareDate || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomCustoms.doc.releaseDate')">{{ detail.releaseDate || '-' }}</a-descriptions-item>
          <a-descriptions-item v-for="k in HEADER_FIELDS" :key="k" :label="$t(`ecomCustoms.doc.${k}`)">
            <DictTag v-if="DICT_FIELDS[k] && detail[k]" :type="DICT_FIELDS[k]" :value="detail[k]" />
            <template v-else>{{ detail[k] || '-' }}</template>
          </a-descriptions-item>
          <a-descriptions-item :label="$t('ecomCustoms.doc.volume')">{{ qty(detail.volume) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomCustoms.doc.inbounds')" :span="2">
            <template v-for="(i, k) in detail.inbounds" :key="i.id">{{ k ? ', ' : '' }}<router-link v-if="can('ecom:inbound:list')" :to="{ path: '/ecom/inbound', query: { keyword: i.inboundNo } }">{{ i.inboundNo }}</router-link><span v-else>{{ i.inboundNo }}</span></template>
          </a-descriptions-item>
        </a-descriptions>
        <a-tabs>
          <a-tab-pane key="goods" :tab="$t('ecomCustoms.doc.goods')"><GoodsTable :items="detail.items" :summary="detail" /></a-tab-pane>
          <a-tab-pane key="details" :tab="$t('ecomCustoms.doc.details')">
            <a-table row-key="id" size="small" :columns="detailColumns" :data-source="detail.details" :pagination="false" :scroll="{ x: detailWidth }" />
          </a-tab-pane>
          <a-tab-pane key="boxes" :tab="$t('ecomCustoms.doc.boxes')">
            <a-table row-key="id" size="small" :columns="boxColumns" :data-source="detail.boxes" :pagination="detail.boxes.length > 50 ? { pageSize: 50 } : false" :scroll="{ x: boxWidth }"
                     :locale="{ emptyText: $t('ecomCustoms.doc.noBoxes') }" />
          </a-tab-pane>
        </a-tabs>
      </template>
    </a-spin>

    <a-modal v-model:open="edit.open" :title="$t('ecomCustoms.doc.editHeader')" width="min(960px, 100vw)" :confirm-loading="edit.saving" @ok="saveHeader">
      <a-form :model="edit.form" layout="vertical"><HeaderFields :model="edit.form" /></a-form>
    </a-modal>
    <CustomsStatusModal ref="statusRef" @done="after" />
  </SubPage>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import { CheckCircleOutlined, DeleteOutlined, DownloadOutlined, EditOutlined, PrinterOutlined, ReloadOutlined, RollbackOutlined, SendOutlined, StopOutlined } from '@ant-design/icons-vue'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import GoodsTable from './GoodsTable.vue'
import HeaderFields from './HeaderFields.vue'
import CustomsStatusModal from './CustomsStatusModal.vue'
import { cancelCustomsDoc, deleteCustomsDoc, getCustomsDoc, rebuildCustomsDoc, updateCustomsDoc, withdrawCustomsDoc } from '@/api/ecom/customs'
import { useAction } from '@/composables/useAction'
import { sumWidth } from '@/composables/useColumns'
import { useLatest } from '@/composables/useLatest'
import { useUserStore } from '@/store/user'
import { money, price, qty } from '@/utils/number'
import { HEADER_FIELDS, canCancel, canDelete, isDeclared, isDraft, pickHeader } from './customsDoc'
import { PRINT_KINDS, exportCustoms, printCustoms } from './customsPrint'

/** 报关单据详情子页：修改表头、重新取数、申报、放行、退回、取消、删除，打印与导出。ref 调用 open(id)、reload() */
const emit = defineEmits(['changed'])
const { t } = useI18n()
const userStore = useUserStore()
const can = (p) => userStore.hasPerm(p)
const DICT_FIELDS = { tradeMode: 'ecom_trade_mode', dealTerm: 'ecom_deal_term', transportMode: 'ecom_transport_mode' }

const right = (title, key, width, fmt) => ({ title, dataIndex: key, width, align: 'right', customRender: ({ text }) => fmt(text) })
const detailColumns = [
  { title: t('ecomCustoms.doc.inboundNo'), dataIndex: 'inboundNo', width: 160 },
  { title: t('ecomCustoms.info.materialCode'), dataIndex: 'materialCode', width: 150 },
  { title: t('ecomCustoms.info.materialName'), dataIndex: 'materialName', width: 200, ellipsis: true },
  { title: t('ecomCustoms.doc.lineNo'), dataIndex: 'lineNo', width: 60 },
  right(t('ecomCustoms.doc.materialQty'), 'qty', 110, qty),
  right(t('ecomCustoms.doc.customsQty'), 'customsQty', 110, qty),
  { title: t('ecomCustoms.info.declarePrice'), key: 'declarePrice', width: 130, align: 'right', customRender: ({ record }) => `${price(record.declarePrice)} ${record.currency}` },
  right(t('ecomCustoms.doc.amount'), 'amount', 120, money),
  right(t('ecomCustoms.doc.netWeight'), 'netWeight', 110, (v) => qty(v, 3)),
  right(t('ecomCustoms.doc.grossWeight'), 'grossWeight', 110, (v) => qty(v, 3)),
  right(t('ecomCustoms.info.refundRate'), 'refundRate', 100, qty)
]
const boxColumns = [
  { title: t('ecomCustoms.doc.inboundNo'), dataIndex: 'inboundNo', width: 160 },
  { title: t('ecomCustoms.doc.boxNo'), dataIndex: 'boxNo', width: 80 },
  { title: t('ecomCustoms.info.nameCn'), dataIndex: 'nameCn', width: 160, ellipsis: true },
  { title: t('ecomCustoms.info.nameEn'), dataIndex: 'nameEn', width: 160, ellipsis: true },
  right(t('ecomCustoms.doc.customsQty'), 'qty', 110, qty),
  right(t('ecomCustoms.doc.netWeight'), 'netWeight', 110, (v) => qty(v, 3)),
  right(t('ecomCustoms.doc.boxGross'), 'grossWeight', 130, (v) => qty(v, 3)),
  { title: t('ecomCustoms.doc.boxSize'), key: 'size', width: 160, customRender: ({ record: b }) => (b.length != null ? [b.length, b.width, b.height].map((v) => Number(v)).join(' × ') : '-') }
]
const detailWidth = sumWidth(detailColumns)
const boxWidth = sumWidth(boxColumns)

const open = ref(false)
const loading = ref(false)
const detail = ref()
const statusRef = ref()
let currentId
const latestLoad = useLatest()
async function load(id) {
  const isCurrent = latestLoad.begin()
  loading.value = true
  try {
    const res = await getCustomsDoc(id)
    if (!isCurrent()) return
    detail.value = res
  } finally {
    if (isCurrent()) loading.value = false
  }
}
function show(id) {
  currentId = id
  detail.value = undefined
  open.value = true
  return load(id)
}
const reload = () => (open.value && currentId ? load(currentId) : undefined)
async function after() {
  await load(currentId)
  emit('changed')
}

const edit = reactive({ open: false, saving: false, form: {} })
function openEdit() {
  edit.form = pickHeader(detail.value)
  edit.open = true
}
async function saveHeader() {
  edit.saving = true
  try {
    await updateCustomsDoc(currentId, pickHeader(edit.form))
    message.success(t('common.msg.saveSuccess'))
    edit.open = false
    await after()
  } finally {
    edit.saving = false
  }
}

const rebuild = useAction(rebuildCustomsDoc, { confirm: () => ({ title: t('ecomCustoms.doc.rebuildConfirm'), content: t('ecomCustoms.doc.rebuildContent') }), reload: after })
const withdraw = useAction(withdrawCustomsDoc, { confirm: () => t('ecomCustoms.doc.withdrawConfirm', { no: detail.value.docNo }), reload: after })
const cancel = useAction(cancelCustomsDoc, { confirm: () => ({ title: t('ecomCustoms.doc.cancelConfirm', { no: detail.value.docNo }), okType: 'danger' }), reload: after })
const remove = useAction(deleteCustomsDoc, {
  confirm: () => ({ title: t('ecomCustoms.doc.deleteConfirm', { no: detail.value.docNo }), okType: 'danger' }),
  successKey: 'common.msg.deleteSuccess',
  reload: () => {
    open.value = false
    emit('changed')
  }
})

const actions = computed(() => {
  const d = detail.value
  const id = d.id
  return [
    { key: 'delete', show: canDelete(d) && can('ecom:customsDoc:remove'), label: t('common.action.delete'), icon: DeleteOutlined, danger: true, run: () => remove(id) },
    { key: 'cancel', show: canCancel(d) && can('ecom:customsDoc:declare'), label: t('ecomCustoms.doc.cancel'), icon: StopOutlined, danger: true, run: () => cancel(id) },
    { key: 'edit', show: isDraft(d) && can('ecom:customsDoc:edit'), label: t('ecomCustoms.doc.editHeader'), icon: EditOutlined, run: openEdit },
    { key: 'rebuild', show: isDraft(d) && can('ecom:customsDoc:edit'), label: t('ecomCustoms.doc.rebuild'), icon: ReloadOutlined, run: () => rebuild(id) },
    { key: 'withdraw', show: isDeclared(d) && can('ecom:customsDoc:declare'), label: t('ecomCustoms.doc.withdraw'), icon: RollbackOutlined, run: () => withdraw(id) },
    { key: 'declare', show: isDraft(d) && can('ecom:customsDoc:declare'), label: t('ecomCustoms.doc.declare'), icon: SendOutlined, primary: true, run: () => statusRef.value.open(d) },
    { key: 'release', show: isDeclared(d) && can('ecom:customsDoc:declare'), label: t('ecomCustoms.doc.release'), icon: CheckCircleOutlined, primary: true, run: () => statusRef.value.open(d) }
  ].filter((a) => a.show)
})
defineExpose({ open: show, reload })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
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
</style>
