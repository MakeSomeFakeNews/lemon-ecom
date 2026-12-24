<template>
  <SubPage :open="visible" :title="detail?.name || ''" @close="visible = false">
    <template v-if="detail" #title>
      <span class="title">{{ detail.name }}</span>
      <DictTag type="ecom_aplus_status" :value="detail.status" />
      <a-tag v-if="detail.dirty" color="orange" :bordered="false">{{ $t('ecomAplus.list.dirty') }}</a-tag>
    </template>
    <template v-if="detail" #extra>
      <a-space wrap>
        <a-button v-if="can('ecom:aplus:edit') && editable" @click="emit('edit', detail)">{{ $t('common.action.edit') }}</a-button>
        <a-button v-if="can('ecom:aplus:edit') && editable" :loading="busy" @click="validate(detail.id)">{{ $t('ecomAplus.action.validate') }}</a-button>
        <a-button v-if="can('ecom:aplus:submit') && editable && detail.dirty" :loading="busy" @click="push(detail.id)">{{ $t('ecomAplus.action.push') }}</a-button>
        <a-button v-if="can('ecom:aplus:submit') && editable && (detail.dirty || detail.status !== AplusStatus.APPROVED)" type="primary" :loading="busy" @click="submit(detail.id)">{{ $t('ecomAplus.action.submit') }}</a-button>
      </a-space>
    </template>
    <a-spin :spinning="loading">
      <template v-if="detail">
        <a-alert v-if="detail.errorMsg" type="warning" show-icon class="block" :message="detail.errorMsg" />
        <a-alert v-for="(x, i) in issues" :key="i" :type="x.error ? 'error' : 'info'" show-icon class="block" :message="`${x.code || ''} ${x.message}`" />
        <a-descriptions :column="{ xs: 1, sm: 2, lg: 4 }" size="small" class="block">
          <a-descriptions-item :label="$t('ecomAplus.common.store')">{{ detail.storeName || storeName }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomAplus.common.locale')">{{ detail.locale || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomAplus.list.type')">{{ detail.contentType || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomAplus.list.amzUpdateTime')">{{ detail.amzUpdateTime || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomAplus.form.asins')" :span="4">{{ (detail.asinList || []).join(', ') || '-' }}</a-descriptions-item>
        </a-descriptions>
        <a-card v-for="(m, i) in modules" :key="i" size="small" class="block">
          <template #title>{{ i + 1 }}. {{ moduleName(m.contentModuleType) }}</template>
          <ModuleBody :module="m" readonly />
        </a-card>
      </template>
    </a-spin>
  </SubPage>
</template>

<script setup>
import { computed, provide, ref } from 'vue'
import { message } from 'ant-design-vue'
import SubPage from '@/components/SubPage.vue'
import DictTag from '@/components/DictTag.vue'
import ModuleBody from './ModuleBody.vue'
import { getAplus, pushAplus, submitAplus, validateAplus } from '@/api/ecom/aplus'
import { useAction } from '@/composables/useAction'
import { AplusStatus } from '@/constants/enums'
import { useUserStore } from '@/store/user'
import { t, tt } from '@/locales'
import { ensureDocument } from './modules'

/** A+ 页面预览：校验、保存到亚马逊、提交审核。open(record)、reload()；编辑交给页面（@edit），操作后触发 changed */
const emit = defineEmits(['edit', 'changed'])
const userStore = useUserStore()
const can = (perm) => userStore.hasPerm(perm)
const visible = ref(false)
const loading = ref(false)
const busy = ref(false)
const detail = ref(null)
const storeName = ref('')
const issues = ref([])
const images = ref({})
let currentId = null
provide('aplusImages', { images, storeId: computed(() => detail.value?.storeId) })
const editable = computed(() => detail.value && detail.value.status !== AplusStatus.SUBMITTED)
const modules = computed(() => (detail.value?.document ? ensureDocument(detail.value.document).contentModuleList : []))
const moduleName = (type) => tt(`ecomAplus.moduleType.${type}`, type)

async function load() {
  loading.value = true
  try {
    const d = await getAplus(currentId)
    images.value = Object.fromEntries((d.images || []).map((i) => [i.uploadId, i]))
    detail.value = d
  } finally {
    loading.value = false
  }
}
function open(record) {
  currentId = record.id
  storeName.value = record.storeName || ''
  detail.value = null
  issues.value = []
  visible.value = true
  load()
}
function reload() {
  if (!visible.value) return
  issues.value = []
  return load()
}
async function changed() {
  await reload()
  emit('changed')
}
async function validate(id) {
  busy.value = true
  try {
    const list = (await validateAplus(id)) || []
    await reload()
    issues.value = list
    if (!list.some((x) => x.error)) message.success(t('ecomAplus.action.valid'))
  } finally {
    busy.value = false
  }
}
const push = useAction(pushAplus, { successKey: 'ecomAplus.action.pushed', loading: busy, reload: changed })
const submit = useAction(submitAplus, { confirm: { title: t('ecomAplus.action.submitConfirm'), content: t('ecomAplus.action.submitContent') }, successKey: 'ecomAplus.action.submitted', loading: busy, reload: changed })
defineExpose({ open, reload })
</script>

<style scoped>
.title {
  margin-right: 8px;
}
.block {
  margin-bottom: 12px;
}
</style>
