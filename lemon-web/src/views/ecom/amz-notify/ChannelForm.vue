<template>
  <FormDrawer :drawer="drawer" :create-title="$t('ecomNotify.channel.add')" :edit-title="$t('ecomNotify.channel.edit')">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-alert type="info" show-icon class="guide" :message="$t('ecomNotify.channel.guide')" />
      <a-form-item :label="$t('ecomNotify.common.store')" name="storeId">
        <StoreSelect v-model:value="form.storeId" :platform="EcomPlatform.AMAZON" :disabled="form.id != null" />
      </a-form-item>
      <a-form-item :label="$t('ecomNotify.channel.queueArn')" name="queueArn">
        <a-input v-model:value="form.queueArn" :maxlength="255" placeholder="arn:aws:sqs:us-east-1:123456789012:lemon-notify" @blur="fillRegion" />
      </a-form-item>
      <a-form-item :label="$t('ecomNotify.channel.region')" name="region" :extra="$t('ecomNotify.channel.regionExtra')">
        <a-input v-model:value="form.region" :maxlength="32" placeholder="us-east-1" />
      </a-form-item>
      <a-form-item :label="$t('ecomNotify.channel.accessKeyId')" name="accessKeyId">
        <a-input v-model:value="form.accessKeyId" :maxlength="128" autocomplete="off" :placeholder="keepText" />
      </a-form-item>
      <a-form-item :label="$t('ecomNotify.channel.secretAccessKey')" name="secretAccessKey" :extra="$t('ecomNotify.channel.keyExtra')">
        <a-input-password v-model:value="form.secretAccessKey" :maxlength="128" autocomplete="new-password" :placeholder="keepText" />
      </a-form-item>
      <a-form-item :label="$t('ecomNotify.channel.endpointUrl')" name="endpointUrl" :extra="$t('ecomNotify.channel.endpointExtra')">
        <a-input v-model:value="form.endpointUrl" :maxlength="255" />
      </a-form-item>
      <a-form-item :label="$t('common.field.status')" name="status">
        <a-switch :checked="form.status === STATUS_ENABLED" @change="(v) => (form.status = v ? STATUS_ENABLED : STATUS_DISABLED)" />
      </a-form-item>
      <a-form-item :label="$t('common.field.remark')" name="remark">
        <a-input v-model:value="form.remark" :maxlength="255" />
      </a-form-item>
    </a-form>
  </FormDrawer>
</template>

<script setup>
import { computed } from 'vue'
import FormDrawer from '@/components/FormDrawer.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { saveNotifyChannel } from '@/api/ecom/amzNotify'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { EcomPlatform } from '@/constants/enums'
import { STATUS_DISABLED, STATUS_ENABLED } from '@/utils/constants'
import { t } from '@/locales'

/** 店铺通知队列的连接信息：访问密钥只写不读，编辑时留空不修改 */
const emit = defineEmits(['success'])
const ARN = /^arn:aws:sqs:([a-z0-9-]+):\d{12}:[A-Za-z0-9_-]{1,80}$/
const FIELDS = ['storeId', 'queueArn', 'region', 'endpointUrl', 'accessKeyId', 'secretAccessKey', 'remark']

const drawer = useFormDrawer({
  emptyForm: () => ({ id: undefined, ...Object.fromEntries(FIELDS.map((f) => [f, undefined])), status: STATUS_ENABLED, hasCredentials: false }),
  create: saveNotifyChannel,
  update: (id, payload) => saveNotifyChannel(payload),
  toPayload: (f) => ({ ...Object.fromEntries(FIELDS.map((k) => [k, f[k] || undefined])), status: f.status }),
  onSuccess: () => emit('success')
})
const { formRef, form } = drawer
const keepText = computed(() => (form.value.hasCredentials ? t('ecomNotify.channel.keep') : ''))
const keyRule = (label) => ({
  validator: (_, v) => (v || form.value.hasCredentials ? Promise.resolve() : Promise.reject(t('common.rule.required', { name: label })))
})
const rules = {
  storeId: [{ required: true, message: t('common.rule.required', { name: t('ecomNotify.common.store') }) }],
  queueArn: [
    { required: true, message: t('common.rule.required', { name: t('ecomNotify.channel.queueArn') }) },
    { pattern: ARN, message: t('ecomNotify.channel.arnRule') }
  ],
  accessKeyId: [keyRule(t('ecomNotify.channel.accessKeyId'))],
  secretAccessKey: [keyRule(t('ecomNotify.channel.secretAccessKey'))]
}

/** 区域默认取 ARN 中的 */
function fillRegion() {
  const m = ARN.exec(form.value.queueArn || '')
  if (m && !form.value.region) form.value.region = m[1]
}

defineExpose({ openCreate: drawer.openCreate, openEdit: drawer.openEdit })
</script>

<style scoped>
.guide {
  margin-bottom: 16px;
}
</style>
