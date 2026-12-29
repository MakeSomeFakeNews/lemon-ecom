<template>
  <a-modal v-model:open="visible" :title="$t('ecomMcf.create.title')" :width="820" :mask-closable="false" :ok-text="$t('ecomMcf.create.submit')" :ok-button-props="{ disabled: !selected }" :confirm-loading="submitting" @ok="submit">
    <a-form layout="vertical">
      <a-row :gutter="16">
        <a-col :span="12">
          <a-form-item :label="$t('ecomMcf.common.amzStore')" required>
            <a-select v-model:value="form.amzStoreId" :options="stores" :placeholder="$t('ecomMcf.create.storePh')" @change="onStore" />
          </a-form-item>
        </a-col>
        <a-col :span="12">
          <a-form-item :label="$t('ecomMcf.create.packing')">
            <a-checkbox v-model:checked="form.blankBox" @change="clearPreview">{{ $t('ecomMcf.create.blankBox') }}</a-checkbox>
            <a-checkbox v-model:checked="form.blockAmzl" @change="clearPreview">{{ $t('ecomMcf.create.blockAmzl') }}</a-checkbox>
          </a-form-item>
        </a-col>
      </a-row>
    </a-form>

    <a-spin :spinning="planning">
      <template v-if="plan">
        <div class="receiver">{{ plan.orderNos }} · {{ plan.receiver }} · {{ plan.address }}</div>
        <a-table row-key="materialId" size="small" :columns="lineColumns" :data-source="plan.lines" :pagination="false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'materialQty'">{{ qty(record.materialQty) }}</template>
            <template v-else-if="column.key === 'sellerSku'">
              <a-select v-if="record.options.length" :value="record.sellerSku" size="small" class="full" :options="skuOptions(record)" @change="(v) => chooseSku(record, v)" />
              <span v-else class="err">{{ $t('ecomMcf.create.noSku') }}</span>
            </template>
          </template>
        </a-table>
        <a-button class="preview-btn" :disabled="!canPreview" :loading="previewing" @click="preview">{{ $t('ecomMcf.create.preview') }}</a-button>
      </template>
    </a-spin>

    <template v-if="options.length">
      <a-radio-group v-model:value="speed" class="options">
        <a-radio v-for="o in options" :key="o.speed" :value="o.speed" :disabled="!o.fulfillable || o.fee == null" class="option">
          <DictTag type="ecom_mcf_speed" :value="o.speed" />
          <template v-if="o.fulfillable">
            <b>{{ o.currency }} {{ money(o.fee) }}</b>
            <span v-if="o.feeBase != null" class="sub-text">≈ {{ symMoney(o.feeBase) }}</span>
            <span class="sub-text">{{ $t('ecomMcf.create.arrival', { from: day(o.earliestArrival), to: day(o.latestArrival) }) }}</span>
          </template>
          <span v-else class="err">{{ $t('ecomMcf.create.unfulfillable') }} {{ o.reasons.join('; ') }}</span>
        </a-radio>
      </a-radio-group>
      <a-alert type="warning" show-icon :message="$t('ecomMcf.create.feeTip')" />
      <a-form layout="vertical" class="extra">
        <a-row :gutter="16">
          <a-col :span="12">
            <a-form-item :label="$t('ecomMcf.create.comment')">
              <a-input v-model:value="form.comment" :maxlength="200" placeholder="Thank you for your order!" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item :label="$t('common.field.remark')"><a-input v-model:value="form.remark" :maxlength="255" /></a-form-item>
          </a-col>
        </a-row>
      </a-form>
    </template>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import DictTag from '@/components/DictTag.vue'
import { createMcf, getMcf, mcfStores, planMcf, previewMcf } from '@/api/ecom/mcf'
import { McfStatus } from '@/constants/enums'
import { money, qty, symMoney } from '@/utils/number'
import { t } from '@/locales'
import { useLatest } from '@/composables/useLatest'

/**
 * 提交多渠道配送：open({ packageId } 或 { orderId })。选店铺 → 核对 SKU → 预览各时效费用 → 选择并二次确认后提交（产生真实费用），完成后触发 done
 */
const emit = defineEmits(['done'])
const visible = ref(false)
const planning = ref(false)
const previewing = ref(false)
const submitting = ref(false)
const stores = ref([])
const target = ref({})
const form = ref({})
const plan = ref(null)
const options = ref([])
const speed = ref()
const selected = computed(() => options.value.find((o) => o.speed === speed.value))
const canPreview = computed(() => plan.value?.lines.length && plan.value.lines.every((l) => l.sellerSku))
const day = (v) => (v ? String(v).slice(0, 10) : '-')

const lineColumns = [
  { title: t('ecomMcf.create.material'), dataIndex: 'materialName', ellipsis: true },
  { title: t('ecomMcf.create.materialQty'), key: 'materialQty', width: 100, align: 'right' },
  { title: t('ecomMcf.create.amzSku'), key: 'sellerSku', width: 320 },
  { title: t('ecomMcf.create.qty'), dataIndex: 'qty', width: 80, align: 'right' }
]
const skuOptions = (line) =>
  line.options.map((o) => ({
    value: o.sellerSku,
    label: t('ecomMcf.create.skuOption', { sku: o.sellerSku, pack: qty(o.packQty || 1), stock: o.fulfillableQty == null ? '-' : qty(o.fulfillableQty) })
  }))

const latestOpen = useLatest()
const latestPlan = useLatest()
const latestPreview = useLatest()
async function open(source) {
  const isCurrent = latestOpen.begin()
  latestPlan.cancel()
  planning.value = false
  target.value = source
  form.value = { amzStoreId: undefined, skus: {}, blankBox: false, blockAmzl: false, comment: '', remark: '' }
  plan.value = null
  clearPreview()
  visible.value = true
  const res = ((await mcfStores()) || []).map((s) => ({ value: s.id, label: `${s.name} (${s.marketplace})` }))
  if (!isCurrent()) return
  stores.value = res
  if (stores.value.length === 1) {
    form.value.amzStoreId = stores.value[0].value
    onStore()
  }
}

const source = () => {
  const { amzStoreId, skus, blankBox, blockAmzl } = form.value
  return { ...target.value, amzStoreId, skus, blankBox, blockAmzl }
}
function clearPreview() {
  latestPreview.cancel()
  previewing.value = false
  options.value = []
  speed.value = undefined
}
function onStore() {
  form.value.skus = {}
  loadPlan()
}
function chooseSku(line, sku) {
  form.value.skus = { ...form.value.skus, [line.materialId]: sku }
  loadPlan()
}
async function loadPlan() {
  const isCurrent = latestPlan.begin()
  clearPreview()
  planning.value = true
  try {
    const res = await planMcf(source())
    if (!isCurrent()) return
    plan.value = res
  } catch {
    if (!isCurrent()) return
    plan.value = null // 原因已由请求拦截器提示
  } finally {
    if (isCurrent()) planning.value = false
  }
}
async function preview() {
  clearPreview()
  const isCurrent = latestPreview.begin()
  previewing.value = true
  try {
    const res = (await previewMcf(source())) || []
    if (!isCurrent()) return
    options.value = res
    speed.value = options.value.find((o) => o.fulfillable && o.fee != null)?.speed
  } finally {
    if (isCurrent()) previewing.value = false
  }
}

function submit() {
  const o = selected.value
  Modal.confirm({
    title: t('ecomMcf.create.confirmTitle', { fee: `${o.currency} ${money(o.fee)}` }),
    content: t('ecomMcf.create.confirmContent'),
    okType: 'danger',
    onOk: async () => {
      submitting.value = true
      try {
        const id = await createMcf({ source: source(), speed: o.speed, confirmedFee: o.fee, comment: form.value.comment || undefined, remark: form.value.remark || undefined })
        visible.value = false
        const d = await getMcf(id).catch(() => null)
        d?.status === McfStatus.SUBMITTING ? message.warning(t('ecomMcf.create.pending')) : message.success(t('ecomMcf.create.done'))
        emit('done', id)
      } catch {
        clearPreview() // 被拒绝或费用已变化：重新预览
      } finally {
        submitting.value = false
      }
    }
  })
}

defineExpose({ open })
</script>

<style scoped>
.receiver {
  margin-bottom: 8px;
  color: var(--app-text-2);
}
.full {
  width: 100%;
}
.preview-btn {
  margin-top: 12px;
}
.options {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 16px 0 12px;
}
.option b {
  margin: 0 8px;
}
.sub-text {
  margin-right: 8px;
  color: var(--app-text-3);
  font-size: 12px;
}
.err {
  color: var(--status-critical, #cf1322);
}
.extra {
  margin-top: 12px;
}
</style>
