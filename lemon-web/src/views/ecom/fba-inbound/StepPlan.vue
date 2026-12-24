<template>
  <div>
    <a-alert v-if="active" type="info" show-icon class="block" :message="$t('ecomFbaInbound.plan.hint')" />
    <a-descriptions :column="{ xs: 1, sm: 2, lg: 4 }" size="small" class="block">
      <a-descriptions-item :label="$t('ecom.common.store')">{{ detail.storeName }}（{{ detail.storeMarketplace }}）</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.common.source')"><DictTag type="ecom_fba_plan_source" :value="detail.sourceType" /> {{ detail.sourceNo }}</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.common.fromWarehouse')">{{ detail.fromWarehouseName || '-' }}</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.common.toWarehouse')">{{ detail.toWarehouseName || '-' }}</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.address.title')" :span="2">{{ address }}</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.common.amazonPlan')">{{ detail.inboundPlanId || '-' }}</a-descriptions-item>
      <a-descriptions-item :label="$t('ecomFbaInbound.common.totalQty')">{{ qty(detail.totalQty) }}</a-descriptions-item>
      <a-descriptions-item v-if="detail.remark" :label="$t('common.field.remark')" :span="4">{{ detail.remark }}</a-descriptions-item>
    </a-descriptions>

    <a-table row-key="id" size="small" :columns="columns" :data-source="detail.items" :pagination="false" :scroll="{ x: 1000 }" class="block">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'sku'">{{ record.sellerSku }}<div class="sub-text">{{ record.title }}</div></template>
        <template v-else-if="column.key === 'qty'">{{ qty(record.qty) }}</template>
        <template v-else-if="column.key === 'prepOwner'"><DictTag type="ecom_fba_owner" :value="record.prepOwner" /></template>
        <template v-else-if="column.key === 'labelOwner'"><DictTag type="ecom_fba_owner" :value="record.labelOwner" /></template>
        <template v-else-if="column.key === 'prep'">
          <template v-if="prepOf(record.sellerSku)">
            <DictTag type="ecom_fba_prep_category" :value="prepOf(record.sellerSku).category" />
            <DictTag v-for="x in prepOf(record.sellerSku).types" :key="x" type="ecom_fba_prep_type" :value="x" />
          </template>
          <span v-else class="sub-text">{{ $t('ecomFbaInbound.plan.prepNotQueried') }}</span>
        </template>
      </template>
    </a-table>

    <a-space v-if="active" wrap>
      <a-button v-if="can('edit')" :disabled="busy" @click="emit('edit')"><template #icon><EditOutlined /></template>{{ $t('common.action.edit') }}</a-button>
      <a-button v-if="can('edit')" :disabled="busy" @click="exec(() => queryFbaPrep(detail.id), 'ecomFbaInbound.plan.prepQueried')">
        <template #icon><SearchOutlined /></template>{{ $t('ecomFbaInbound.plan.queryPrep') }}
      </a-button>
      <a-button v-if="can('submit') && detail.prep.length" :disabled="busy" @click="openPrep"><template #icon><TagsOutlined /></template>{{ $t('ecomFbaInbound.plan.setPrep') }}</a-button>
      <a-button v-if="can('submit')" type="primary" :loading="busy" @click="exec(() => submitFbaPlan(detail.id))">
        <template #icon><SendOutlined /></template>{{ $t('ecomFbaInbound.plan.submit') }}
      </a-button>
    </a-space>

    <a-modal v-model:open="prepOpen" :title="$t('ecomFbaInbound.plan.setPrep')" width="min(860px, 100vw)" :confirm-loading="busy" @ok="savePrep">
      <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.plan.setPrepHint')" />
      <a-table row-key="sellerSku" size="small" :columns="prepColumns" :data-source="prepRows" :pagination="false" :scroll="{ y: 380 }"
               :row-selection="{ selectedRowKeys: prepKeys, onChange: (keys) => (prepKeys = keys) }">
        <template #bodyCell="{ column, record }">
          <a-select v-if="column.key === 'category'" v-model:value="record.category" :options="options('ecom_fba_prep_category', FbaPrepCategory.UNKNOWN)" class="full" />
          <a-select v-else-if="column.key === 'types'" v-model:value="record.types" mode="multiple" :options="options('ecom_fba_prep_type')" class="full" />
        </template>
      </a-table>
    </a-modal>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import { EditOutlined, SearchOutlined, SendOutlined, TagsOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import { queryFbaPrep, setFbaPrep, submitFbaPlan } from '@/api/ecom/fbaInbound'
import { useDict } from '@/composables/useDict'
import { useUserStore } from '@/store/user'
import { FbaPrepCategory } from '@/constants/enums'
import { qty } from '@/utils/number'

/** 第 1 步 建计划：核对商品与地址、查询 / 设置备货要求，提交后在亚马逊创建入库计划。run 由向导传入，执行接口并更新详情 */
const props = defineProps({ detail: { type: Object, required: true }, active: Boolean, busy: Boolean, run: { type: Function, required: true } })
const emit = defineEmits(['edit'])
const { t } = useI18n()
const userStore = useUserStore()
const can = (perm) => userStore.hasPerm(`ecom:fbaInbound:${perm}`)
const dict = useDict('ecom_fba_prep_category', 'ecom_fba_prep_type')

const columns = [
  { title: t('ecom.common.sellerSku'), key: 'sku', width: 260 },
  { title: 'FNSKU', dataIndex: 'fnsku', width: 130 },
  { title: t('ecomFbaInbound.common.qty'), key: 'qty', width: 90, align: 'right' },
  { title: t('ecomFbaInbound.common.prepOwner'), key: 'prepOwner', width: 100 },
  { title: t('ecomFbaInbound.common.labelOwner'), key: 'labelOwner', width: 100 },
  { title: t('ecomFbaInbound.common.expiration'), dataIndex: 'expiration', width: 110 },
  { title: t('ecomFbaInbound.common.lotCode'), dataIndex: 'lotCode', width: 110 },
  { title: t('ecomFbaInbound.plan.prep'), key: 'prep', width: 260 }
]
const address = computed(() => {
  const a = props.detail.address
  return [a.name, a.phone, a.addressLine1, a.addressLine2, a.district, a.city, a.state, a.postcode, a.countryCode].filter(Boolean).join(', ')
})
const prepOf = (sku) => props.detail.prep.find((p) => p.sellerSku === sku)
const exec = (fn, success) => props.run(fn, success).catch(() => {})

const prepOpen = ref(false)
const prepRows = ref([])
const prepKeys = ref([])
const prepColumns = [
  { title: t('ecom.common.sellerSku'), dataIndex: 'sellerSku', width: 220 },
  { title: t('ecomFbaInbound.plan.category'), key: 'category', width: 180 },
  { title: t('ecomFbaInbound.plan.types'), key: 'types' }
]
const options = (type, except) => dict[type].filter((d) => d.value !== except).map((d) => ({ value: d.value, label: d.label }))
const missing = (p) => !p.category || p.category === FbaPrepCategory.UNKNOWN
/** 默认勾选还没有分类的商品 */
function openPrep() {
  prepRows.value = props.detail.items.map((i) => {
    const p = prepOf(i.sellerSku) || {}
    return { sellerSku: i.sellerSku, category: missing(p) ? undefined : p.category, types: [...(p.types || [])] }
  })
  prepKeys.value = props.detail.items.filter((i) => missing(prepOf(i.sellerSku) || {})).map((i) => i.sellerSku)
  prepOpen.value = true
}
async function savePrep() {
  const items = prepRows.value.filter((r) => prepKeys.value.includes(r.sellerSku))
  if (!items.length || items.some((r) => !r.category || !r.types.length)) {
    message.error(t('ecomFbaInbound.plan.prepIncomplete'))
    return
  }
  await props.run(() => setFbaPrep(props.detail.id, items))
  prepOpen.value = false
}
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.full {
  width: 100%;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
