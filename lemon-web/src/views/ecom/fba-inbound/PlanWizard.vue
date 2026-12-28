<template>
  <SubPage :open="open" :title="detail ? detail.planNo : $t('ecomFbaInbound.title')" @close="close">
    <template v-if="detail" #title>
      <span>{{ $t('ecomFbaInbound.title') }} {{ detail.planNo }}</span>
      <DictTag type="ecom_fba_plan_status" :value="detail.status" class="title-tag" />
    </template>
    <template v-if="detail" #extra>
      <a-space wrap>
        <a-button v-if="canReconcile" :loading="acting" @click="reconcile">
          <template #icon><SyncOutlined /></template>{{ $t('ecomFbaInbound.wizard.reconcile') }}
        </a-button>
        <a-button v-if="canCancel(detail) && can('cancel')" danger :disabled="acting" @click="cancel">
          <template #icon><StopOutlined /></template>{{ $t('ecomFbaInbound.wizard.cancel') }}
        </a-button>
      </a-space>
    </template>

    <a-spin :spinning="loading">
      <a-skeleton v-if="!detail" active :paragraph="{ rows: 8 }" />
      <template v-else>
        <a-steps :current="step" :status="detail.status === FbaPlanStatus.CANCELLED ? 'error' : 'process'" :items="steps" size="small" class="block" @change="(i) => (step = i)" />

        <a-alert v-if="detail.running" type="info" class="block">
          <template #message><LoadingOutlined /> {{ $t('ecomFbaInbound.wizard.running', { op: opLabel(detail.ops[0]) }) }}</template>
        </a-alert>
        <a-alert v-else-if="failure" :type="failure.type" show-icon class="block" :message="failure.title">
          <template #description>
            <ul class="problems">
              <li v-for="(p, i) in failure.problems" :key="i">
                {{ p.message }}<span v-if="p.details" class="sub-text"> {{ p.details }}</span><span v-if="p.code" class="sub-text"> ({{ p.code }})</span>
              </li>
            </ul>
          </template>
        </a-alert>

        <component :is="STEPS[step]" :key="step" :detail="detail" :active="step === current && detail.status !== FbaPlanStatus.CANCELLED" :busy="busy" :run="run" @edit="emit('edit', detail)" />

        <div class="section-title">{{ $t('ecomFbaInbound.wizard.history') }}</div>
        <a-table :row-key="(r) => r.id" size="small" :columns="opColumns" :data-source="detail.ops" :pagination="detail.ops.length > 5 ? { pageSize: 5, size: 'small' } : false">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'opType'">
              {{ opLabel(record) }}<div v-if="record.shipmentId" class="sub-text">{{ shipmentName(record.shipmentId) }}</div>
            </template>
            <template v-else-if="column.key === 'status'"><DictTag type="ecom_fba_plan_op_status" :value="record.status" /></template>
            <template v-else-if="column.key === 'problems'">
              <div v-for="(p, i) in record.problemList" :key="i">{{ p.message }} <span class="sub-text">{{ p.details }}</span></div>
            </template>
          </template>
        </a-table>
      </template>
    </a-spin>
  </SubPage>
</template>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { Modal, message } from 'ant-design-vue'
import { LoadingOutlined, StopOutlined, SyncOutlined } from '@ant-design/icons-vue'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import StepFinish from './StepFinish.vue'
import StepPacking from './StepPacking.vue'
import StepPlacement from './StepPlacement.vue'
import StepPlan from './StepPlan.vue'
import StepTransport from './StepTransport.vue'
import { cancelFbaPlan, getFbaPlan, reconcileFbaPlan, refreshFbaPlan } from '@/api/ecom/fbaInbound'
import { useDict } from '@/composables/useDict'
import { useLatest } from '@/composables/useLatest'
import { useUserStore } from '@/store/user'
import { FbaPlanOpStatus, FbaPlanStatus } from '@/constants/enums'
import { findDict } from '@/utils/dict'
import { canCancel, isDraft, stepOf } from './fbaPlan'

/**
 * 入库计划向导（子页）：建计划 → 装箱 → 分仓 → 运输 → 完成。每一步的数据都保存在后端，刷新页面、下次打开从当前步骤继续；
 * 提交到亚马逊的操作处理期间每 3 秒查询一次结果，失败时显示亚马逊返回的原因。ref 调用 open(id)、reload()
 */
const emit = defineEmits(['changed', 'edit'])
const { t } = useI18n()
const userStore = useUserStore()
const can = (perm) => userStore.hasPerm(`ecom:fbaInbound:${perm}`)
const dict = useDict('ecom_fba_plan_op', 'ecom_fba_plan_op_status', 'ecom_fba_plan_status')

const POLL_INTERVAL = 3000
const STEPS = [StepPlan, StepPacking, StepPlacement, StepTransport, StepFinish]

const open = ref(false)
const loading = ref(false)
/** 正在提交（接口还没有返回） */
const acting = ref(false)
const detail = ref()
const step = ref(0)
const current = computed(() => (detail.value ? stepOf(detail.value) : 0))
const busy = computed(() => acting.value || !!detail.value?.running)
const latest = useLatest()
let currentId
let timer = null

const steps = computed(() =>
  ['plan', 'packing', 'placement', 'transport', 'finish'].map((k, i) => ({ title: t(`ecomFbaInbound.step.${k}`), description: t(`ecomFbaInbound.step.${k}Desc`), disabled: i > current.value }))
)
const opColumns = [
  { title: t('ecomFbaInbound.wizard.op'), key: 'opType', width: 200 },
  { title: t('common.field.status'), key: 'status', width: 130 },
  { title: t('ecomFbaInbound.wizard.message'), key: 'problems' },
  { title: t('ecomFbaInbound.wizard.submitTime'), dataIndex: 'createTime', width: 160 },
  { title: t('ecomFbaInbound.wizard.finishTime'), dataIndex: 'finishTime', width: 160 }
]
const opLabel = (op) => findDict(dict.ecom_fba_plan_op, op?.opType)?.label || op?.opType || ''
const shipmentName = (id) => {
  const s = (detail.value?.shipments || []).find((x) => x.shipmentId === id)
  return s ? s.confirmationId || s.shipmentName || id : id
}
/** 最近一次操作失败 / 结果未知时的提示（同一批中有一个失败也提示） */
const failure = computed(() => {
  const ops = detail.value?.ops || []
  const last = ops.filter((o) => o.batchId === ops[0]?.batchId)
  const bad = last.filter((o) => o.status === FbaPlanOpStatus.FAILED || o.status === FbaPlanOpStatus.UNKNOWN)
  if (!bad.length) return null
  const unknown = bad.some((o) => o.status === FbaPlanOpStatus.UNKNOWN)
  return {
    type: unknown ? 'warning' : 'error',
    title: t(unknown ? 'ecomFbaInbound.wizard.unknown' : 'ecomFbaInbound.wizard.failed', { op: opLabel(bad[0]) }),
    problems: bad.flatMap((o) => o.problemList || [])
  }
})
const canReconcile = computed(() => can('submit') && !isDraft(detail.value) && detail.value.status !== FbaPlanStatus.CANCELLED && !detail.value.running)

/** 采用最新的详情：状态推进时跳到新的步骤，处理中时继续定时查询 */
function apply(d) {
  // 等待期间已关闭或打开了另一个计划
  if (!open.value || d.id !== currentId) return
  const from = detail.value ? stepOf(detail.value) : null
  const status = detail.value?.status
  detail.value = d
  if (from !== stepOf(d)) step.value = stepOf(d)
  if (status && status !== d.status) emit('changed')
  clearTimeout(timer)
  if (d.running && open.value) timer = setTimeout(poll, POLL_INTERVAL)
}
async function poll() {
  const id = currentId
  try {
    const d = await refreshFbaPlan(id)
    if (open.value && id === currentId) apply(d)
  } catch {
    // 网络错误时稍后再查
    if (open.value && id === currentId) timer = setTimeout(poll, POLL_INTERVAL * 3)
  }
}

/** 执行一步：fn 返回最新详情；失败时重新读取（操作记录中有失败原因） */
async function run(fn, successKey) {
  acting.value = true
  try {
    const d = await fn()
    if (successKey) message.success(t(successKey))
    apply(d)
    return d
  } catch (e) {
    await reload()
    throw e
  } finally {
    acting.value = false
  }
}

async function load(id) {
  const isCurrent = latest.begin()
  loading.value = true
  try {
    const d = await getFbaPlan(id)
    if (isCurrent()) apply(d)
  } finally {
    if (isCurrent()) loading.value = false
  }
}
function show(id) {
  currentId = id
  clearTimeout(timer)
  detail.value = undefined
  open.value = true
  return load(id)
}
const reload = () => (open.value && currentId ? load(currentId) : undefined)
function close() {
  open.value = false
  latest.cancel()
  loading.value = false
  clearTimeout(timer)
  emit('changed')
}
onBeforeUnmount(() => clearTimeout(timer))

const reconcile = () => run(() => reconcileFbaPlan(detail.value.id), 'ecomFbaInbound.wizard.reconciled').catch(() => {})
function cancel() {
  const d = detail.value
  Modal.confirm({
    title: t('ecomFbaInbound.wizard.cancelConfirm', { no: d.planNo }),
    content: isDraft(d) ? '' : t('ecomFbaInbound.wizard.cancelContent'),
    okType: 'danger',
    onOk: () => run(() => cancelFbaPlan(d.id))
  })
}

defineExpose({ open: show, reload })
</script>

<style scoped>
.title-tag {
  margin-left: 8px;
  vertical-align: 1px;
}
.block {
  margin-bottom: 16px;
}
.problems {
  margin: 0;
  padding-left: 18px;
}
.section-title {
  margin: 24px 0 10px;
  padding-left: 8px;
  border-left: 3px solid var(--app-primary);
  font-weight: 600;
  line-height: 1.2;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
