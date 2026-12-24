<template>
  <SubPage :open="visible" :title="detail ? $t('ecomMcf.detail.title', { no: detail.mcfNo }) : ''" @close="visible = false">
    <template v-if="detail" #extra><DictTag type="ecom_mcf_status" :value="detail.status" /></template>
    <a-spin :spinning="loading">
      <template v-if="detail">
        <a-alert v-if="detail.errorMsg" type="warning" show-icon class="block" :message="detail.errorMsg" />
        <a-descriptions :column="{ xs: 1, sm: 2, lg: 3 }" size="small" class="block">
          <a-descriptions-item :label="$t('ecomMcf.common.packageNo')">
            <a @click="router.push({ path: '/ecom/package', query: { keyword: detail.packageNo } })">{{ detail.packageNo }}</a>
          </a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.orderNos')">{{ detail.orderNos || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.orderStore')">{{ detail.storeName }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.amzStore')">{{ detail.amzStoreName }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.warehouse')">{{ detail.warehouseName }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.receiver')">{{ [detail.shipName, detail.shipCountry].filter(Boolean).join(' · ') }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.speed')"><DictTag type="ecom_mcf_speed" :value="detail.speed" /></a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.estFee')">{{ detail.feeCurrency }} {{ money(detail.estFee) }}（{{ symMoney(detail.estFeeBase) }}）</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.estArrival')">{{ detail.estArrival || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.sellerOrderId')">{{ detail.sellerOrderId }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.amzStatus')">{{ detail.amzStatus || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.syncTime')">{{ detail.syncTime || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomMcf.common.trackingNo')" :span="3">{{ detail.trackingNos || detail.trackingNo || '-' }}</a-descriptions-item>
          <a-descriptions-item v-if="detail.remark" :label="$t('common.field.remark')" :span="3">{{ detail.remark }}</a-descriptions-item>
        </a-descriptions>
        <a-table row-key="id" size="small" :columns="columns" :data-source="detail.items" :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'materialQty'">{{ qty(record.materialQty) }}</template>
          </template>
        </a-table>
      </template>
    </a-spin>
  </SubPage>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import { getMcf } from '@/api/ecom/mcf'
import { money, qty, symMoney } from '@/utils/number'
import { t } from '@/locales'

/** 多渠道配送单详情：open(id)、reload() */
const router = useRouter()
const visible = ref(false)
const loading = ref(false)
const detail = ref(null)
let currentId = null
const columns = [
  { title: t('ecomMcf.create.material'), key: 'material', customRender: ({ record }) => `${record.materialCode || ''} ${record.materialName || ''}` },
  { title: t('ecomMcf.create.materialQty'), key: 'materialQty', width: 110, align: 'right' },
  { title: t('ecomMcf.create.amzSku'), dataIndex: 'sellerSku', width: 220 },
  { title: t('ecomMcf.create.qty'), dataIndex: 'qty', width: 90, align: 'right' }
]
async function load() {
  loading.value = true
  try {
    detail.value = await getMcf(currentId)
  } finally {
    loading.value = false
  }
}
function open(id) {
  currentId = id
  detail.value = null
  visible.value = true
  load()
}
const reload = () => (visible.value ? load() : undefined)
defineExpose({ open, reload })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
</style>
