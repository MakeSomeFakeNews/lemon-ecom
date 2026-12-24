<template>
  <div class="wrap">
    <table class="cmp">
      <tbody>
        <tr>
          <th></th>
          <td v-for="(c, i) in data.productColumns" :key="c.position" :class="{ highlight: c.highlight }">
            <ImageField v-model:value="c.image" :width="150" :height="300" :readonly="readonly" class="img" />
            <template v-if="!readonly">
              <a-checkbox v-model:checked="c.highlight">{{ $t('ecomAplus.module.highlight') }}</a-checkbox>
              <a v-if="data.productColumns.length > 1" class="del" @click="removeColumn(data, i)">{{ $t('common.action.delete') }}</a>
            </template>
          </td>
          <td v-if="!readonly && data.productColumns.length < MAX_COLUMNS" class="add">
            <a-button type="dashed" size="small" @click="addColumn(data)"><PlusOutlined /></a-button>
          </td>
        </tr>
        <tr>
          <th>{{ $t('ecomAplus.module.productTitle') }}</th>
          <td v-for="c in data.productColumns" :key="c.position">
            <span v-if="readonly">{{ c.title }}</span>
            <a-input v-else v-model:value="c.title" size="small" :maxlength="80" />
          </td>
        </tr>
        <tr>
          <th>ASIN</th>
          <td v-for="c in data.productColumns" :key="c.position">
            <span v-if="readonly">{{ c.asin }}</span>
            <a-input v-else :value="c.asin" size="small" :maxlength="10" @change="(e) => (c.asin = e.target.value.trim().toUpperCase())" />
          </td>
        </tr>
        <tr v-for="(m, i) in data.metricRowLabels" :key="m.position">
          <th>
            <span v-if="readonly">{{ m.value }}</span>
            <a-input v-else v-model:value="m.value" size="small" :maxlength="100" :placeholder="$t('ecomAplus.module.metric')">
              <template #suffix><DeleteOutlined class="del-icon" @click="removeMetric(data, i)" /></template>
            </a-input>
          </th>
          <td v-for="c in data.productColumns" :key="c.position">
            <span v-if="readonly">{{ metricOf(c, m.position) }}</span>
            <a-input v-else :value="metricOf(c, m.position)" size="small" :maxlength="250" @change="(e) => setMetric(c, m.position, e.target.value)" />
          </td>
        </tr>
      </tbody>
    </table>
    <a-button v-if="!readonly && data.metricRowLabels.length < MAX_METRICS" type="dashed" size="small" @click="addMetric(data)">
      <template #icon><PlusOutlined /></template>{{ $t('ecomAplus.module.addMetric') }}
    </a-button>
  </div>
</template>

<script setup>
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue'
import ImageField from './ImageField.vue'
import { MAX_COLUMNS, MAX_METRICS, addColumn, addMetric, metricOf, removeColumn, removeMetric, setMetric } from './modules'

/** 商品对比表（最多 6 个商品、10 行指标），直接修改传入的 standardComparisonTable */
defineProps({ data: { type: Object, required: true }, readonly: Boolean })
</script>

<style scoped>
.wrap {
  overflow-x: auto;
}
.cmp {
  margin-bottom: 8px;
  border-collapse: collapse;
}
.cmp th,
.cmp td {
  min-width: 130px;
  max-width: 170px;
  padding: 6px;
  border: 1px solid var(--app-border);
  vertical-align: top;
  font-weight: normal;
  text-align: left;
}
.cmp td.highlight {
  background: var(--app-hover);
}
.img {
  max-width: 110px;
}
.del {
  margin-left: 8px;
  font-size: 12px;
}
.del-icon {
  color: var(--app-text-3);
  cursor: pointer;
}
</style>
