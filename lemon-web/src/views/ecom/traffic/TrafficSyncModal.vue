<template>
  <a-modal v-model:open="visible" :title="$t('ecomTraffic.sync')" :confirm-loading="saving" @ok="submit">
    <a-form ref="formRef" :model="form" layout="vertical">
      <a-form-item :label="$t('ecomFba.common.store')" name="storeId" :rules="[{ required: true, message: $t('ecomFba.report.selectStore') }]">
        <StoreSelect v-model:value="form.storeId" :platform="EcomPlatform.AMAZON" />
      </a-form-item>
      <a-form-item
        :label="$t('ecomTraffic.dateRange')"
        name="range"
        :extra="$t('ecomTraffic.syncTip')"
        :rules="[{ required: true, message: $t('ecomTraffic.selectRange') }]"
      >
        <a-range-picker v-model:value="form.range" value-format="YYYY-MM-DD" class="full" />
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import { syncTraffic } from '@/api/ecom/traffic'
import { EcomPlatform } from '@/constants/enums'
import { t } from '@/locales'
import { rangeParams } from '../product-analysis/analytics'
import { recentDays } from './traffic'

/** 按天创建销售与流量报告任务：ref 调用 open(storeId?) */
const visible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = ref({})

function open(storeId) {
  form.value = { storeId: storeId || undefined, range: recentDays(7) }
  visible.value = true
}

async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    const n = await syncTraffic({ storeId: form.value.storeId, ...rangeParams(form.value.range) })
    message.success(t(n ? 'ecomTraffic.syncCreated' : 'ecomTraffic.syncRunning', { n }))
    visible.value = false
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.full {
  width: 100%;
}
</style>
