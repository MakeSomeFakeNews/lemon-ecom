<template>
  <a-table row-key="lineNo" size="small" :columns="columns" :data-source="items" :pagination="false" :scroll="{ x: scrollX }">
    <template #bodyCell="{ column, record }">
      <template v-if="column.key === 'name'">
        <div>{{ record.nameCn }}</div>
        <div class="sub-text">{{ record.nameEn }}</div>
      </template>
      <template v-else-if="column.key === 'dest'">
        <template v-if="record.destHsCode">
          <div>{{ record.destHsCode }}</div>
          <div class="sub-text">{{ record.destDutyRate != null ? `${Number(record.destDutyRate)}%` : '-' }}</div>
        </template>
        <span v-else class="warn">{{ $t('ecomCustoms.doc.destMissing') }}</span>
      </template>
      <template v-else-if="column.key === 'qty'">{{ qty(record.qty) }} {{ record.unit }}</template>
      <template v-else-if="column.key === 'unitPrice'">{{ price(record.unitPrice) }}</template>
      <template v-else-if="column.key === 'amount'">{{ money(record.amount) }}</template>
      <template v-else-if="column.key === 'netWeight' || column.key === 'grossWeight'">{{ qty(record[column.key], 3) }}</template>
      <template v-else-if="column.key === 'boxCount'">{{ record.boxCount ?? '-' }}</template>
    </template>
    <template #summary>
      <a-table-summary-row>
        <a-table-summary-cell :col-span="6">{{ $t('ecomCustoms.doc.total') }}</a-table-summary-cell>
        <a-table-summary-cell align="right"><b>{{ money(summary.totalAmount) }} {{ summary.currency }}</b></a-table-summary-cell>
        <a-table-summary-cell align="right">{{ qty(summary.netWeight, 3) }}</a-table-summary-cell>
        <a-table-summary-cell align="right">{{ qty(summary.grossWeight, 3) }}</a-table-summary-cell>
        <a-table-summary-cell align="right">{{ summary.boxCount ?? '-' }}</a-table-summary-cell>
        <a-table-summary-cell />
      </a-table-summary-row>
    </template>
  </a-table>
</template>

<script setup>
import { useI18n } from 'vue-i18n'
import { sumWidth } from '@/composables/useColumns'
import { money, price, qty } from '@/utils/number'

/** 合并后的商品行与合计（生成预览、详情共用）；summary 为带合计字段的单据或预览结果 */
defineProps({ items: { type: Array, required: true }, summary: { type: Object, required: true } })
const { t } = useI18n()
const columns = [
  { title: t('ecomCustoms.doc.lineNo'), dataIndex: 'lineNo', width: 60 },
  { title: t('ecomCustoms.info.hsCode'), dataIndex: 'hsCode', width: 130 },
  { title: t('ecomCustoms.doc.goodsName'), key: 'name', width: 200 },
  { title: t('ecomCustoms.doc.destHs'), key: 'dest', width: 140 },
  { title: t('ecomCustoms.doc.qty'), key: 'qty', width: 120, align: 'right' },
  { title: t('ecomCustoms.doc.unitPrice'), key: 'unitPrice', width: 110, align: 'right' },
  { title: t('ecomCustoms.doc.amount'), key: 'amount', width: 150, align: 'right' },
  { title: t('ecomCustoms.doc.netWeight'), key: 'netWeight', width: 110, align: 'right' },
  { title: t('ecomCustoms.doc.grossWeight'), key: 'grossWeight', width: 110, align: 'right' },
  { title: t('ecomCustoms.doc.boxCount'), key: 'boxCount', width: 80, align: 'right' },
  { title: t('ecomCustoms.info.declareElements'), dataIndex: 'declareElements', width: 280, ellipsis: true }
]
const scrollX = sumWidth(columns)
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.warn {
  color: var(--ant-color-warning, #faad14);
}
</style>
