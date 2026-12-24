<template>
  <a-modal v-model:open="visible" :title="$t('ecomTransparency.import.titleOf', { sku: sku?.sellerSku || '' })" :ok-text="$t('ecomTransparency.import.ok')" :ok-button-props="{ disabled: !codes.length }" :confirm-loading="saving" @ok="submit">
    <a-alert type="info" show-icon class="block" :message="$t('ecomTransparency.import.tip')" />
    <a-upload-dragger :show-upload-list="false" accept=".csv,.txt,.xlsx" :before-upload="pick">
      <p class="ant-upload-drag-icon"><InboxOutlined /></p>
      <p>{{ $t('ecomTransparency.import.drag') }}</p>
    </a-upload-dragger>
    <div v-if="fileName" class="result">{{ $t('ecomTransparency.import.found', { file: fileName, n: codes.length }) }}</div>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import { InboxOutlined } from '@ant-design/icons-vue'
import { importTransparencyCodes } from '@/api/ecom/transparency'
import { t } from '@/locales'
import { MAX_CODES, readCodes } from './codes'

/** 导入从亚马逊下载的透明码文件：open(SKU)，@success 后刷新列表 */
const emit = defineEmits(['success'])
const visible = ref(false)
const saving = ref(false)
const sku = ref(null)
const fileName = ref('')
const codes = ref([])

function open(record) {
  sku.value = record
  fileName.value = ''
  codes.value = []
  visible.value = true
}
async function pickFile(file) {
  try {
    codes.value = await readCodes(file)
    fileName.value = file.name
    if (codes.value.length > MAX_CODES) {
      message.error(t('ecomTransparency.import.tooMany', { n: MAX_CODES }))
      codes.value = []
    }
  } catch (e) {
    message.error(e.message)
  }
}
/** 只读取内容，不上传文件 */
function pick(file) {
  pickFile(file)
  return false
}
async function submit() {
  saving.value = true
  try {
    const r = await importTransparencyCodes({ skuId: sku.value.id, fileName: fileName.value.slice(0, 128), codes: codes.value })
    const text = t('ecomTransparency.import.done', { n: r.imported, dup: r.duplicated, bad: r.invalid })
    if (r.invalid || r.duplicated) Modal.warning({ title: text, content: r.samples?.length ? t('ecomTransparency.import.samples', { list: r.samples.join(', ') }) : t('ecomTransparency.import.dupTip') })
    else message.success(text)
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.block {
  margin-bottom: 12px;
}
.result {
  margin-top: 12px;
}
</style>
