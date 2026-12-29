<template>
  <SubPage :open="open" :title="$t('ecomCustoms.doc.createTitle')" @close="open = false">
    <a-spin :spinning="loading">
      <a-form ref="formRef" :model="form" layout="vertical">
        <a-row :gutter="16">
          <a-col :xs="24" :lg="12">
            <a-form-item :label="$t('ecomCustoms.doc.inbounds')" name="inboundIds" :rules="[{ required: true, type: 'array', min: 1, message: $t('ecomCustoms.doc.selectInbound') }]">
              <RemoteSelect v-model:value="form.inboundIds" multiple :fetch="fetchInbound" :fetch-by-ids="inboundsByIds" :to-label="inboundLabel" :dropdown-width="420"
                            :placeholder="$t('ecomCustoms.doc.inboundPh')" @update:value="preview" />
            </a-form-item>
          </a-col>
          <a-col :xs="12" :lg="6">
            <a-form-item :label="$t('ecomCustoms.doc.destCountry')" name="destCountry" :rules="[{ required: true, message: $t('ecomCustoms.doc.inputCountry') }]">
              <CountryInput v-model:value="form.destCountry" @select="preview" @blur="preview" />
            </a-form-item>
          </a-col>
          <a-col :xs="12" :lg="6">
            <a-form-item :label="$t('ecomCustoms.info.currency')" name="currency" :rules="[{ required: true, message: $t('ecomCustoms.doc.selectCurrency') }]">
              <a-select v-model:value="form.currency" show-search :options="currencyOptions(currencies)" @change="preview" />
            </a-form-item>
          </a-col>
        </a-row>

        <template v-if="result">
          <a-alert v-if="result.missing.length" type="error" show-icon class="block" :message="$t('ecomCustoms.doc.missingTitle', { n: result.missing.length })">
            <template #description>
              <a-table row-key="materialId" size="small" :columns="missingColumns" :data-source="result.missing" :pagination="result.missing.length > 8 ? { pageSize: 8, size: 'small' } : false">
                <template #bodyCell="{ column, record }">
                  <template v-if="column.key === 'fields'"><a-tag v-for="f in record.fields" :key="f" color="red">{{ f }}</a-tag></template>
                </template>
              </a-table>
              <a-space class="missing-actions">
                <a-button v-if="userStore.hasPerm('ecom:customsInfo:list')" size="small" @click="openInfo">{{ $t('ecomCustoms.doc.goMaintain') }}</a-button>
                <a-button size="small" @click="preview"><template #icon><ReloadOutlined /></template>{{ $t('ecomCustoms.doc.recheck') }}</a-button>
              </a-space>
            </template>
          </a-alert>
          <a-alert v-if="result.warnings.length" type="warning" show-icon class="block">
            <template #message><div v-for="w in result.warnings" :key="w">{{ w }}</div></template>
          </a-alert>
          <div class="section-title">{{ $t('ecomCustoms.doc.goods') }}</div>
          <GoodsTable :items="result.items" :summary="result" class="block" />
        </template>

        <div class="section-title">{{ $t('ecomCustoms.doc.headerInfo') }}</div>
        <HeaderFields :model="form" />
      </a-form>
    </a-spin>
    <template #footer>
      <a-button @click="open = false">{{ $t('common.action.cancel') }}</a-button>
      <a-button type="primary" :loading="saving" :disabled="loading || !result || result.missing.length > 0" @click="submit">{{ $t('ecomCustoms.doc.generate') }}</a-button>
    </template>
  </SubPage>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import SubPage from '@/components/SubPage.vue'
import RemoteSelect from '@/components/common/RemoteSelect.vue'
import CountryInput from '@/components/ecom/CountryInput.vue'
import { currencyOptions, useCurrencies } from '@/components/fin/currency'
import GoodsTable from './GoodsTable.vue'
import HeaderFields from './HeaderFields.vue'
import { getEcomInbound, pageEcomInbound } from '@/api/ecom/inbound'
import { addCustomsDoc, previewCustomsDoc } from '@/api/ecom/customs'
import { InboundStatus } from '@/constants/enums'
import { useUserStore } from '@/store/user'
import { emptyHeader, pickHeader } from './customsDoc'

/** 由头程货件（可多选）生成报关单据：先汇总预览，列出缺少的物料资料，齐全后生成草稿。ref 调用 open(inboundIds?) */
const emit = defineEmits(['created'])
const { t } = useI18n()
const router = useRouter()
const userStore = useUserStore()
const currencies = useCurrencies()

const open = ref(false)
const loading = ref(false)
const saving = ref(false)
const formRef = ref()
const result = ref()
const emptyForm = () => ({ inboundIds: [], destCountry: undefined, currency: undefined, ...emptyHeader() })
const form = ref(emptyForm())
const missingColumns = [
  { title: t('ecomCustoms.info.materialCode'), dataIndex: 'materialCode', width: 160 },
  { title: t('ecomCustoms.info.materialName'), dataIndex: 'materialName', width: 220, ellipsis: true },
  { title: t('ecomCustoms.doc.missingFields'), key: 'fields' }
]

const inboundLabel = (i) => [i.docNo, i.storeName, i.shipmentId].filter(Boolean).join(' · ')
const fetchInbound = async (p) => {
  const res = await pageEcomInbound(p)
  return { ...res, records: res.records.filter((i) => i.status !== InboundStatus.CANCELLED) }
}
const inboundsByIds = (ids) => Promise.all(ids.map((id) => getEcomInbound(id)))

let seq = 0
/** 后端带出的目的国、币种：换货件时没有改过的按新货件重新带出 */
let auto = {}
/** 汇总：目的国、币种为空时用后端带出的默认值 */
async function preview() {
  if (!form.value.inboundIds.length) {
    seq++
    loading.value = false
    result.value = undefined
    return
  }
  const current = ++seq
  const own = (k) => (form.value[k] && form.value[k] !== auto[k] ? form.value[k] : null)
  loading.value = true
  try {
    const res = await previewCustomsDoc({ inboundIds: form.value.inboundIds, destCountry: own('destCountry'), currency: own('currency') })
    if (current !== seq) return
    result.value = res
    if (!own('destCountry')) form.value.destCountry = res.destCountry || undefined
    if (!own('currency')) form.value.currency = res.currency
    auto = { destCountry: res.destCountry, currency: res.currency }
  } catch (e) {
    if (current === seq) result.value = undefined
    throw e
  } finally {
    if (current === seq) loading.value = false
  }
}

async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    const f = form.value
    const id = await addCustomsDoc({ inboundIds: f.inboundIds, destCountry: f.destCountry, currency: f.currency, header: pickHeader(f) })
    message.success(t('ecomCustoms.doc.created'))
    open.value = false
    emit('created', id)
  } finally {
    saving.value = false
  }
}

/** 在新窗口维护物料资料，补齐后回来重新检查 */
function openInfo() {
  window.open(router.resolve({ path: '/ecom/customs-info' }).href, '_blank')
}

function show(inboundIds = []) {
  form.value = { ...emptyForm(), inboundIds }
  result.value = undefined
  open.value = true
  return preview()
}
defineExpose({ open: show })
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.missing-actions {
  margin-top: 8px;
}
.section-title {
  margin: 4px 0 12px;
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
</style>
