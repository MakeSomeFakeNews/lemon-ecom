<template>
  <div>
    <a-alert v-if="active" type="warning" show-icon class="block" :message="$t('ecomFbaInbound.placement.hint')" />
    <a-button v-if="generatable" :type="detail.placementOptions.length ? 'default' : 'primary'" :loading="busy" class="block" @click="exec(() => generateFbaPlacement(detail.id))">
      <template #icon><ClusterOutlined /></template>{{ $t(detail.placementOptions.length ? 'ecomFbaInbound.common.regenerate' : 'ecomFbaInbound.placement.generate') }}
    </a-button>
    <a-empty v-if="!options.length" :image="simpleImage" :description="$t('ecomFbaInbound.placement.empty')" />
    <a-row :gutter="[12, 12]">
      <a-col v-for="(o, i) in options" :key="o.id" :xs="24" :xl="options.length > 1 ? 12 : 24">
        <a-card size="small" :class="{ chosen: o.id === detail.placementOptionId }">
          <template #title>
            {{ $t('ecomFbaInbound.placement.optionN', { n: i + 1 }) }}
            <a-tag color="blue" :bordered="false">{{ $t('ecomFbaInbound.placement.shipments', { n: o.shipments.length }) }}</a-tag>
            <a-tag v-if="o.id === detail.placementOptionId" color="green" :bordered="false">{{ $t('ecomFbaInbound.common.confirmed') }}</a-tag>
            <a-tag v-else :color="isExpired(o.expiration) ? 'red' : 'default'" :bordered="false">{{ expireText(o.expiration) }}</a-tag>
          </template>
          <template v-if="active && confirmable" #extra>
            <a-button type="primary" size="small" :disabled="busy" @click="confirm(o)">{{ $t('ecomFbaInbound.placement.confirm') }}</a-button>
          </template>
          <div class="fee">{{ $t('ecomFbaInbound.common.placementFee') }} <b>{{ feeText(o.feeTotal, o.currency) }}</b></div>
          <div v-for="(f, n) in o.fees" :key="`f${n}`" class="sub-text">{{ f.description }}：{{ feeText(f.amount, f.currency) }}</div>
          <div v-for="(f, n) in o.discounts" :key="`d${n}`" class="sub-text">{{ $t('ecomFbaInbound.common.discount') }} {{ f.description }}（{{ f.target }}）：{{ feeText(f.amount, f.currency) }}</div>
          <a-table :row-key="(r) => r.shipmentId" size="small" :columns="columns" :data-source="o.shipments" :pagination="false" class="shipments">
            <template #bodyCell="{ column, record, index }">
              <template v-if="column.key === 'name'">{{ record.name || $t('ecomFbaInbound.common.shipmentN', { n: index + 1 }) }}</template>
              <template v-else-if="column.key === 'warehouse'">
                <b>{{ record.warehouse || $t('ecomFbaInbound.placement.optimized') }}</b>
                <div class="sub-text">{{ record.address }}</div>
              </template>
              <template v-else-if="column.key === 'items'"><a-tag v-for="x in record.items" :key="x.sellerSku" class="tag">{{ x.sellerSku }} × {{ qty(x.qty) }}</a-tag></template>
              <template v-else-if="column.key === 'qty'">{{ qty(sumBy(record.items, 'qty')) }}</template>
            </template>
          </a-table>
        </a-card>
      </a-col>
    </a-row>
  </div>
</template>

<script setup>
import { computed, h } from 'vue'
import { useI18n } from 'vue-i18n'
import { Empty, Modal } from 'ant-design-vue'
import { ClusterOutlined } from '@ant-design/icons-vue'
import { confirmFbaPlacement, generateFbaPlacement } from '@/api/ecom/fbaInbound'
import { useUserStore } from '@/store/user'
import { FbaPlanStatus } from '@/constants/enums'
import { qty, sumBy } from '@/utils/number'
import { expireText, feeText, isExpired } from './fbaPlan'

/** 第 3 步 分仓：比较各方案的入库配置费与目的仓，确认后不可更改（二次确认，显示金额） */
const props = defineProps({ detail: { type: Object, required: true }, active: Boolean, busy: Boolean, run: { type: Function, required: true } })
const { t } = useI18n()
const userStore = useUserStore()
const confirmable = userStore.hasPerm('ecom:fbaInbound:confirm')
const generatable = computed(() => userStore.hasPerm('ecom:fbaInbound:submit') && props.active && [FbaPlanStatus.CREATED, FbaPlanStatus.PACKED].includes(props.detail.status))
const simpleImage = Empty.PRESENTED_IMAGE_SIMPLE

/** 确认后只显示已确认的方案 */
const options = computed(() => {
  const list = props.detail.placementOptions
  const chosen = list.filter((o) => o.id === props.detail.placementOptionId)
  return chosen.length ? chosen : list
})
const columns = [
  { title: t('ecomFbaInbound.common.shipment'), key: 'name', width: 160 },
  { title: t('ecomFbaInbound.common.destination'), key: 'warehouse', width: 200 },
  { title: t('ecomFbaInbound.common.items'), key: 'items' },
  { title: t('ecomFbaInbound.common.qty'), key: 'qty', width: 80, align: 'right' }
]
const exec = (fn) => props.run(fn).catch(() => {})

function confirm(o) {
  Modal.confirm({
    title: t('ecomFbaInbound.placement.confirmTitle'),
    content: () =>
      h('div', [
        h('p', { class: 'fba-confirm-fee' }, `${t('ecomFbaInbound.common.placementFee')}：${feeText(o.feeTotal, o.currency)}`),
        h('p', t('ecomFbaInbound.placement.confirmContent', { n: o.shipments.length, list: o.shipments.map((s) => s.warehouse || t('ecomFbaInbound.placement.optimized')).join('、') }))
      ]),
    okType: 'danger',
    okText: t('ecomFbaInbound.placement.confirmOk'),
    onOk: () => props.run(() => confirmFbaPlacement(props.detail.id, o.id, o.feeTotal))
  })
}
</script>

<style>
.fba-confirm-fee {
  font-size: 16px;
  font-weight: 600;
}
</style>
<style scoped>
.block {
  margin-bottom: 16px;
}
.fee {
  margin-bottom: 4px;
}
.fee b {
  font-size: 18px;
}
.chosen {
  border-color: var(--app-primary);
}
.shipments {
  margin-top: 8px;
}
.tag {
  margin: 2px 6px 2px 0;
  white-space: nowrap;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
