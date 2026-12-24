<template>
  <a-modal v-model:open="open" :title="releasing ? $t('ecomCustoms.doc.release') : $t('ecomCustoms.doc.declare')" :confirm-loading="saving" @ok="submit">
    <a-form ref="formRef" :model="form" layout="vertical">
      <a-form-item name="date" :label="releasing ? $t('ecomCustoms.doc.releaseDate') : $t('ecomCustoms.doc.declareDate')" :rules="[{ required: true, message: $t('ecomCustoms.doc.selectDate') }]">
        <a-date-picker v-model:value="form.date" value-format="YYYY-MM-DD" class="full" />
      </a-form-item>
      <a-form-item name="declarationNo" :label="$t('ecomCustoms.doc.declarationNo')" :rules="releasing ? [{ required: true, message: $t('ecomCustoms.doc.inputDeclarationNo') }] : []"
                   :extra="releasing ? undefined : $t('ecomCustoms.doc.declarationNoLater')">
        <a-input v-model:value="form.declarationNo" :maxlength="32" />
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import { today } from '@/components/wms/wms'
import { declareCustomsDoc, releaseCustomsDoc } from '@/api/ecom/customs'
import { isDeclared } from './customsDoc'

/** 登记申报（草稿）/ 登记放行（已申报），按单据状态决定。ref 调用 open(doc) */
const emit = defineEmits(['done'])
const { t } = useI18n()
const open = ref(false)
const saving = ref(false)
const releasing = ref(false)
const formRef = ref()
const form = ref({})
let docId

function show(doc) {
  docId = doc.id
  releasing.value = isDeclared(doc)
  form.value = { date: today(), declarationNo: doc.declarationNo || '' }
  open.value = true
}
async function submit() {
  await formRef.value.validate()
  saving.value = true
  try {
    const { date, declarationNo } = form.value
    if (releasing.value) await releaseCustomsDoc(docId, { releaseDate: date, declarationNo })
    else await declareCustomsDoc(docId, { declareDate: date, declarationNo: declarationNo || null })
    message.success(t('common.msg.operationSuccess'))
    open.value = false
    emit('done')
  } finally {
    saving.value = false
  }
}
defineExpose({ open: show })
</script>

<style scoped>
.full {
  width: 100%;
}
</style>
