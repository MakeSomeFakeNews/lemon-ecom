<template>
  <a-modal v-model:open="visible" :title="$t(late ? 'ecomOwh.cancel.lateTitle' : 'ecomOwh.cancel.title', { no: late ? record?.lateOrderNo : record?.outboundNo })" :confirm-loading="saving" ok-type="danger" @ok="submit">
    <p class="tip">{{ $t(late ? 'ecomOwh.cancel.lateTip' : 'ecomOwh.cancel.tip') }}</p>
    <a-checkbox v-if="late" v-model:checked="confirmedAbsent">{{ $t('ecomOwh.cancel.lateConfirmed') }}</a-checkbox>
    <a-alert v-if="!late && unconfirmed" type="warning" show-icon class="unconfirmed" :message="$t('ecomOwh.cancel.unconfirmedTip')" />
    <a-form v-if="!late" layout="vertical">
      <a-form-item :label="$t('ecomOwh.cancel.reason')">
        <a-input v-model:value="reason" :maxlength="255" />
      </a-form-item>
      <a-form-item v-if="unconfirmed">
        <a-checkbox v-model:checked="confirmedAbsent">{{ $t('ecomOwh.cancel.confirmedAbsent') }}</a-checkbox>
      </a-form-item>
      <a-form-item>
        <a-checkbox v-model:checked="cancelPackage">{{ $t('ecomOwh.cancel.cancelPackage') }}</a-checkbox>
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { message } from 'ant-design-vue'
import { useI18n } from 'vue-i18n'
import { cancelOwhOutbound, voidLateOwhOutbound } from '@/api/ecom/owh'
import { OwhOutboundStatus } from '@/constants/enums'

/** 取消 / 截单：服务商已开始作业时为截单中，之后同步结果；可同时取消包裹（订单回到待审核）。open(record)；open(record, true) 为作废待核对的服务商单 */
const emit = defineEmits(['done'])
const { t } = useI18n()

const visible = ref(false)
const saving = ref(false)
const record = ref(null)
const reason = ref('')
const cancelPackage = ref(false)
const confirmedAbsent = ref(false)
const late = ref(false)
// 推送请求已发出、结果未确认：取消时向服务商核实，接口核实不了时可由人工确认
const unconfirmed = computed(() => record.value?.unconfirmed === 1)

function open(r, voidLate = false) {
  if (saving.value) return
  late.value = voidLate
  record.value = { ...r }
  reason.value = ''
  cancelPackage.value = false
  confirmedAbsent.value = false
  visible.value = true
}

async function submit() {
  if (saving.value) return
  saving.value = true
  try {
    if (late.value) {
      const done = await voidLateOwhOutbound(record.value.id, confirmedAbsent.value, record.value.lateOrderNo)
      message.success(done ? t('ecomOwh.cancel.lateDone') : t('ecomOwh.cancel.intercepting'))
      visible.value = false
      emit('done')
      return
    }
    const st = await cancelOwhOutbound(record.value.id, {
      reason: reason.value || null,
      cancelPackage: cancelPackage.value,
      confirmedAbsent: confirmedAbsent.value,
      expectedPushCount: record.value.pushCount
    })
    message.success(st === OwhOutboundStatus.INTERCEPTING ? t('ecomOwh.cancel.intercepting') : t('ecomOwh.cancel.cancelled'))
    visible.value = false
    emit('done')
  } catch (error) {
    if (late.value || confirmedAbsent.value) {
      visible.value = false
      emit('done')
    }
    throw error
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.tip {
  color: var(--app-text-3);
}
.unconfirmed {
  margin-bottom: 12px;
}
</style>
