<template>
  <a-auto-complete
    :value="value ?? undefined"
    :options="options"
    :placeholder="placeholder"
    :disabled="disabled"
    :maxlength="8"
    allow-clear
    @update:value="(v) => emit('update:value', v ? String(v).toUpperCase() : undefined)"
    @select="(v) => emit('select', v)"
  />
</template>

<script setup>
import { computed } from 'vue'
import { useDict } from '@/composables/useDict'

/** 国家代码：可直接输入（自动大写），下拉列出站点字典中的国家 */
const props = defineProps({
  value: String,
  placeholder: String,
  disabled: Boolean
})
const emit = defineEmits(['update:value', 'select'])
const dict = useDict('ecom_marketplace')
const options = computed(() => {
  const kw = (props.value || '').toUpperCase()
  const all = dict.ecom_marketplace.filter((d) => d.value.length === 2).map((d) => ({ value: d.value, label: `${d.value} ${d.label}` }))
  return all.some((o) => o.value === kw) ? all : all.filter((o) => o.label.toUpperCase().includes(kw))
})
</script>
