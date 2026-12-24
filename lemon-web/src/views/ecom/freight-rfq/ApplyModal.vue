<template>
  <a-modal v-model:open="open" :title="$t('ecomRfq.apply.title')" :confirm-loading="saving" @ok="submit">
    <a-alert type="info" show-icon class="tip" :message="$t('ecomRfq.apply.hint', { name: quote?.supplierName, channel: quote?.channelName, amount: money(quote?.totalBase) })" />
    <a-form ref="formRef" :model="form" layout="vertical">
      <a-form-item :label="$t('ecomRfq.rfq.inbound')" name="inboundId" :rules="[{ required: true, message: $t('ecomRfq.apply.selectInbound') }]" :extra="$t('ecomRfq.apply.inboundExtra')">
        <InboundSelect v-model:value="form.inboundId" :plan-id="rfq?.inboundId ? undefined : rfq?.planId" :label="form.inboundNo" :disabled="fixed" usable />
      </a-form-item>
      <a-form-item :label="$t('ecomRfq.apply.channel')" name="channelId" :extra="$t('ecomRfq.apply.channelExtra')"><ChannelSelect v-model:value="form.channelId" /></a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import ChannelSelect from '@/components/ecom/ChannelSelect.vue'
import InboundSelect from './InboundSelect.vue'
import { applyFreightQuote } from '@/api/ecom/freightRfq'
import { money } from '@/utils/number'

/** 把选定报价写回头程货件：由货件发起的询价固定为该货件，由计划发起的只能选该计划生成的货件。ref 调用 open(rfq) */
const emit = defineEmits(['done'])
const { t } = useI18n()
const open = ref(false)
const saving = ref(false)
const formRef = ref()
const rfq = ref()
const form = ref({})
const quote = computed(() => (rfq.value?.quotes || []).find((q) => q.awarded))
const fixed = computed(() => rfq.value?.inboundId != null || rfq.value?.appliedInboundId != null)

function show(r) {
  rfq.value = r
  form.value = { inboundId: r.appliedInboundId ?? r.inboundId ?? undefined, inboundNo: r.appliedInboundNo || r.inboundNo, channelId: undefined }
  open.value = true
}
async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    await applyFreightQuote(rfq.value.id, { inboundId: form.value.inboundId, channelId: form.value.channelId ?? null })
    message.success(t('ecomRfq.apply.done'))
    open.value = false
    emit('done')
  } finally {
    saving.value = false
  }
}
defineExpose({ open: show })
</script>

<style scoped>
.tip {
  margin-bottom: 16px;
}
</style>
