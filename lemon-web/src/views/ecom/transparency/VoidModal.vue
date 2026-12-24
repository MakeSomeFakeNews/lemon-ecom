<template>
  <a-modal v-model:open="visible" :title="$t('ecomTransparency.void.title')" :ok-button-props="{ disabled: !codes.length || codes.length > 500, danger: true }" :confirm-loading="saving" @ok="submit">
    <p class="tip">{{ $t('ecomTransparency.void.tip') }}</p>
    <a-textarea v-model:value="text" :rows="6" :placeholder="$t('ecomTransparency.void.placeholder')" />
    <div class="tip">{{ $t('ecomTransparency.void.found', { n: codes.length }) }}</div>
  </a-modal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { voidTransparencyCodes } from '@/api/ecom/transparency'
import { useAction } from '@/composables/useAction'
import { t } from '@/locales'
import { extractCodes } from './codes'

/** 作废透明码（标签损坏、丢失）：open()，@success 后刷新列表 */
const emit = defineEmits(['success'])
const visible = ref(false)
const saving = ref(false)
const text = ref('')
const codes = computed(() => extractCodes(text.value))
const run = useAction(voidTransparencyCodes, {
  successKey: (n) => t('ecomTransparency.void.done', { n }),
  loading: saving,
  reload: () => {
    visible.value = false
    emit('success')
  }
})
const submit = () => run(codes.value)
function open() {
  text.value = ''
  visible.value = true
}
defineExpose({ open })
</script>

<style scoped>
.tip {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
