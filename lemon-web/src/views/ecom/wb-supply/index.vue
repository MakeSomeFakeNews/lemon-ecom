<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="load" @reset="reset">
        <a-form-item :label="$t('ecomWb.supply.store')" name="storeId">
          <StoreSelect v-model:value="query.storeId" :platform="EcomPlatform.WILDBERRIES" :allow-clear="false" @change="load" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <span class="tip">{{ $t('ecomWb.supply.tip') }}</span>
      </TableToolbar>
      <a-table
        row-key="id"
        :size="size"
        :columns="visibleColumns"
        :data-source="list"
        :loading="loading"
        :pagination="false"
        :scroll="{ x: scrollX, y: '100%' }"
        :locale="{ emptyText: query.storeId ? $t('ecomWb.supply.empty') : $t('ecomWb.supply.pickStore') }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'id'"><a @click="ordersRef.open(query.storeId, record)">{{ record.id }}</a></template>
          <template v-else-if="column.key === 'done'">
            <a-tag :color="record.done ? 'green' : 'processing'" :bordered="false">{{ $t(record.done ? 'ecomWb.supply.delivered' : 'ecomWb.supply.open') }}</a-tag>
          </template>
          <template v-else-if="column.key === 'cargoType'">{{ record.cargoType ? $t(`ecomWb.supply.cargo.${record.cargoType}`) : '-' }}</template>
          <template v-else-if="column.key === 'crossBorder'">{{ $t(record.crossBorder ? 'common.status.yes' : 'common.status.no') }}</template>
          <template v-else-if="column.key === 'rejectReason'"><span class="problem">{{ record.rejectReason }}</span></template>
          <template v-else-if="column.key === 'action'"><TableActions :actions="rowActions(record)" /></template>
        </template>
      </a-table>
    </a-card>

    <SupplyOrders ref="ordersRef" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { BarcodeOutlined, CarOutlined, QrcodeOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import StoreSelect, { useStores } from '@/components/ecom/StoreSelect.vue'
import SupplyOrders from './SupplyOrders.vue'
import { deliverWbSupply, listWbSupplies, wbSupplyBarcode, wbSupplyStickers } from '@/api/ecom/wb'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { showPdf } from '@/utils/print'
import { EcomPlatform } from '@/constants/enums'
import { t } from '@/locales'

/**
 * 野莓供货单：订单发货时系统自动加入未交付的供货单，这里打印订单贴纸、交付、打印供货单二维码。数据直接取自平台
 */
const columns = [
  { title: t('ecomWb.supply.no'), key: 'id', dataIndex: 'id', width: 170 },
  { title: t('ecomWb.supply.name'), dataIndex: 'name', width: 210, ellipsis: true },
  { title: t('common.field.status'), key: 'done', width: 100 },
  { title: t('ecomWb.supply.cargoType'), key: 'cargoType', width: 110 },
  { title: t('ecomWb.supply.crossBorder'), key: 'crossBorder', width: 90 },
  { title: t('ecomWb.supply.createdTime'), dataIndex: 'createdTime', width: 160 },
  { title: t('ecomWb.supply.closedTime'), dataIndex: 'closedTime', width: 160 },
  { title: t('ecomWb.supply.scanTime'), dataIndex: 'scanTime', width: 160 },
  { title: t('ecomWb.supply.rejectReason'), key: 'rejectReason', dataIndex: 'rejectReason', width: 200, ellipsis: true },
  actionColumn(3, [t('ecomWb.supply.stickers'), t('ecomWb.supply.deliver'), t('ecomWb.supply.barcode')])
]
const size = ref('middle')
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-wb-supply')
const showSearch = ref(true)
const query = reactive({ storeId: undefined })
const list = ref([])
const loading = ref(false)
const ordersRef = ref()
const stores = useStores()

/** 只有一个野莓店铺时直接选中 */
function pickDefault() {
  const own = stores.value.filter((s) => s.platform === EcomPlatform.WILDBERRIES)
  if (!query.storeId && own.length === 1) {
    query.storeId = own[0].id
    load()
  }
}
onMounted(pickDefault)
watch(stores, pickDefault)

async function load() {
  const storeId = query.storeId
  if (!storeId) {
    list.value = []
    return
  }
  loading.value = true
  try {
    const rows = (await listWbSupplies(storeId)) || []
    // 等待期间换了店铺时丢弃旧结果
    if (storeId === query.storeId) list.value = rows
  } catch {
    if (storeId === query.storeId) list.value = []
  } finally {
    loading.value = false
  }
}
function reset() {
  query.storeId = undefined
  list.value = []
  pickDefault()
}

const stickers = useAction(async (r) => showPdf(await wbSupplyStickers(query.storeId, r.id), `${t('ecomWb.supply.stickers')} ${r.id}`), { successKey: false })
const barcode = useAction(async (r) => showPdf(await wbSupplyBarcode(query.storeId, r.id), `${t('ecomWb.supply.barcode')} ${r.id}`), { successKey: false })
const deliver = useAction((r) => deliverWbSupply(query.storeId, r.id), {
  confirm: (r) => ({ title: t('ecomWb.supply.deliverTitle', { no: r.id }), content: t('ecomWb.supply.deliverContent') }),
  successKey: 'ecomWb.supply.deliverDone',
  reload: () => load()
})
const rowActions = (record) => [
  { key: 'stickers', label: t('ecomWb.supply.stickers'), icon: BarcodeOutlined, onClick: () => stickers(record) },
  { key: 'deliver', label: t('ecomWb.supply.deliver'), icon: CarOutlined, perm: 'ecom:wbSupply:deliver', show: !record.done, onClick: () => deliver(record) },
  { key: 'barcode', label: t('ecomWb.supply.barcode'), icon: QrcodeOutlined, show: record.done, onClick: () => barcode(record) }
]
</script>

<style scoped>
.tip {
  color: var(--app-text-3);
  font-size: 12px;
}
.problem {
  color: var(--status-critical, #cf1322);
}
</style>
