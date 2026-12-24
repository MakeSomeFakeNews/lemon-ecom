<template>
  <div>
    <a-card v-for="(g, i) in detail.boxGroups" :key="g.groupId" size="small" class="group">
      <template #title>
        {{ title(g, i) }}
        <span class="sub-text">{{ $t('ecomFbaInbound.box.packed', { a: qty(total(g, 'boxedQty')), b: qty(total(g, 'qty')), n: g.boxes.length }) }}</span>
        <CheckCircleFilled v-if="total(g, 'boxedQty') === total(g, 'qty')" class="done" />
      </template>
      <template v-if="editable" #extra>
        <a-button size="small" type="primary" ghost :disabled="busy" @click="edit(g, i)"><template #icon><InboxOutlined /></template>{{ $t('ecomFbaInbound.box.edit') }}</a-button>
      </template>
      <a-table :row-key="(r) => r.sellerSku" size="small" :columns="skuColumns" :data-source="g.skus" :pagination="false" class="skus">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'sku'">{{ record.sellerSku }}<div class="sub-text">{{ record.title }}</div></template>
          <template v-else-if="column.key === 'qty'">{{ qty(record.qty) }}</template>
          <template v-else-if="column.key === 'boxedQty'"><span :class="{ warn: Number(record.boxedQty) < Number(record.qty) }">{{ qty(record.boxedQty) }}</span></template>
        </template>
      </a-table>
      <a-table v-if="g.boxes.length" row-key="boxNo" size="small" :columns="boxColumns" :data-source="g.boxes" :pagination="g.boxes.length > 10 ? { pageSize: 10, size: 'small' } : false">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'boxNo'">#{{ record.boxNo }}<div v-if="record.amazonBoxId" class="sub-text">{{ record.amazonBoxId }}</div></template>
          <template v-else-if="column.key === 'size'">
            <span v-if="record.length && record.width && record.height">{{ Number(record.length) }}×{{ Number(record.width) }}×{{ Number(record.height) }} cm</span>
            <span v-else class="warn">{{ $t('ecomFbaInbound.box.missing') }}</span>
          </template>
          <template v-else-if="column.key === 'weight'">
            <a-tooltip v-if="overweight(record)" :title="$t('ecomFbaInbound.box.overweight', { max: qty(maxWeight) })"><span class="warn">{{ qty(record.weight, 3) }} kg</span></a-tooltip>
            <span v-else-if="record.weight">{{ qty(record.weight, 3) }} kg</span>
            <span v-else class="warn">{{ $t('ecomFbaInbound.box.missing') }}</span>
          </template>
          <template v-else-if="column.key === 'items'">
            <a-tag v-for="x in record.items" :key="x.sellerSku" class="tag">{{ x.sellerSku }} × {{ qty(x.qty) }}</a-tag>
          </template>
        </template>
      </a-table>
    </a-card>
    <InboundBoxModal ref="boxRef" :api="save" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { CheckCircleFilled, InboxOutlined } from '@ant-design/icons-vue'
import InboundBoxModal from '../inbound/InboundBoxModal.vue'
import { saveFbaBoxes } from '@/api/ecom/fbaInbound'
import { qty, sumBy } from '@/utils/number'
import { isPlaced } from './fbaPlan'

/** 装箱组（分仓后为亚马逊货件）的商品与箱子，编辑复用头程货件的装箱弹窗 */
const props = defineProps({ detail: { type: Object, required: true }, editable: Boolean, busy: Boolean, run: { type: Function, required: true } })
const { t } = useI18n()

const skuColumns = [
  { title: t('ecom.common.sellerSku'), key: 'sku' },
  { title: 'FNSKU', dataIndex: 'fnsku', width: 130 },
  { title: t('ecomFbaInbound.common.qty'), key: 'qty', width: 90, align: 'right' },
  { title: t('ecomFbaInbound.box.boxedQty'), key: 'boxedQty', width: 90, align: 'right' }
]
const boxColumns = [
  { title: t('ecomFbaInbound.box.boxNo'), key: 'boxNo', width: 200 },
  { title: t('ecomFbaInbound.box.size'), key: 'size', width: 170 },
  { title: t('ecomFbaInbound.box.weight'), key: 'weight', width: 110 },
  { title: t('ecomFbaInbound.box.content'), key: 'items' },
  { title: t('ecomFbaInbound.common.trackingNo'), dataIndex: 'trackingNo', width: 160 }
]
const total = (g, field) => sumBy(g.skus, field)
const title = (g, i) => g.name || t(isPlaced(props.detail) ? 'ecomFbaInbound.common.shipmentN' : 'ecomFbaInbound.box.groupN', { n: i + 1 })
/** 已选装箱方案的单箱重量上限（kg） */
const maxWeight = computed(() => props.detail.packingOptions.find((o) => o.id === props.detail.packingOptionId)?.maxWeight)
const overweight = (b) => maxWeight.value != null && Number(b.weight) > Number(maxWeight.value)

const boxRef = ref()
let groupId
function edit(g, i) {
  groupId = g.groupId
  boxRef.value.open({ id: props.detail.id, docNo: title(g, i), skuLines: g.skus, boxes: g.boxes })
}
const save = (id, boxes) => props.run(() => saveFbaBoxes(id, groupId, boxes))
</script>

<style scoped>
.group {
  margin-bottom: 12px;
}
.skus {
  margin-bottom: 8px;
}
.tag {
  margin: 2px 6px 2px 0;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
  font-weight: normal;
}
.done {
  color: var(--ant-color-success, #52c41a);
}
.warn {
  color: var(--ant-color-warning, #faad14);
}
</style>
