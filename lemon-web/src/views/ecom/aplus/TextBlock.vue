<template>
  <div class="text-block">
    <template v-if="readonly">
      <div v-if="textOf(data.headline)" class="headline">{{ textOf(data.headline) }}</div>
      <p v-for="(p, i) in data.body?.textList || []" :key="i" class="para">{{ p.value }}</p>
    </template>
    <template v-else>
      <a-input v-if="headline" :value="textOf(data.headline)" :maxlength="150" :placeholder="$t('ecomAplus.module.headline')" @change="(e) => (data.headline = toText(e.target.value, data.headline))" />
      <a-textarea v-if="body" :value="paragraphOf(data.body)" :auto-size="{ minRows: 3, maxRows: 12 }" :placeholder="$t('ecomAplus.module.body')" @change="(e) => (data.body = toParagraph(e.target.value, data.body))" />
      <div v-if="hasFormat(data.body)" class="tip">{{ $t('ecomAplus.module.formatTip') }}</div>
    </template>
  </div>
</template>

<script setup>
import { hasFormat, paragraphOf, textOf, toParagraph, toText } from './modules'

/** 标题 + 正文，直接修改传入的内容对象（data 的 headline、body） */
defineProps({ data: { type: Object, required: true }, headline: Boolean, body: Boolean, readonly: Boolean })
</script>

<style scoped>
.text-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.headline {
  font-weight: 600;
  font-size: 15px;
}
.para {
  margin: 0;
  white-space: pre-wrap;
}
.tip {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
