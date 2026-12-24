<template>
  <template v-if="def">
    <TextBlock v-if="def.headline || def.body" :data="data" :headline="!!def.headline" :body="!!def.body" :readonly="readonly" class="row-gap" />
    <a-radio-group v-if="def.side && !readonly" v-model:value="data.imagePositionType" size="small" class="row-gap">
      <a-radio-button value="LEFT">{{ $t('ecomAplus.module.left') }}</a-radio-button>
      <a-radio-button value="RIGHT">{{ $t('ecomAplus.module.right') }}</a-radio-button>
    </a-radio-group>
    <div v-if="def.blocks && data[def.blocks[0].field]" class="blocks" :class="{ side: def.side, right: def.side && data.imagePositionType === 'RIGHT' }">
      <template v-for="b in def.blocks" :key="b.field">
        <div v-if="data[b.field]" class="block">
          <ImageField v-if="!readonly || data[b.field].image" v-model:value="data[b.field].image" :width="b.width" :height="b.height" :readonly="readonly" />
          <TextBlock :data="data[b.field]" headline body :readonly="readonly" />
        </div>
      </template>
    </div>
    <ComparisonTable v-if="def.comparison" :data="data" :readonly="readonly" />
    <ImageField v-if="def.logo" v-model:value="data.companyLogo" :width="def.width" :height="def.height" :readonly="readonly" class="logo" />
  </template>
  <div v-else>
    <div class="tip">{{ $t('ecomAplus.module.unsupported') }}</div>
    <a-collapse ghost>
      <a-collapse-panel key="raw" :header="$t('ecomAplus.module.raw')"><pre class="raw">{{ JSON.stringify(module, null, 2) }}</pre></a-collapse-panel>
    </a-collapse>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import ComparisonTable from './ComparisonTable.vue'
import ImageField from './ImageField.vue'
import TextBlock from './TextBlock.vue'
import { MODULES } from './modules'

/** 一个模块的内容：支持的类型按定义显示表单（readonly 时为预览），其他类型只显示原始内容、不修改 */
const props = defineProps({ module: { type: Object, required: true }, readonly: Boolean })
const def = computed(() => MODULES[props.module.contentModuleType])
const data = computed(() => props.module[def.value.key])
</script>

<style scoped>
.row-gap {
  margin-bottom: 12px;
}
.blocks {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
}
.block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}
.blocks.side {
  grid-template-columns: 1fr;
}
.blocks.side .block {
  display: grid;
  grid-template-columns: 240px 1fr;
  gap: 16px;
}
.blocks.side.right .block {
  grid-template-columns: 1fr 240px;
}
.blocks.side.right .block > :first-child {
  order: 2;
}
.logo {
  max-width: 360px;
}
.tip {
  color: var(--app-text-3);
}
.raw {
  max-height: 320px;
  margin: 0;
  overflow: auto;
  font-size: 12px;
}
</style>
