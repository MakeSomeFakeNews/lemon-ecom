<template>
  <div class="table-page">
    <a-card v-show="showSearch" :bordered="false" class="page-card">
      <SearchForm :model="query" @search="search" @reset="resetQuery">
        <a-form-item :label="$t('common.field.keyword')" name="keyword">
          <a-input v-model:value="query.keyword" :placeholder="$t('ecomCustoms.info.keywordPh')" allow-clear @press-enter="search" />
        </a-form-item>
        <a-form-item :label="$t('ecomCustoms.info.hsCode')" name="hsCode">
          <a-input v-model:value="query.hsCode" allow-clear @press-enter="search" />
        </a-form-item>
      </SearchForm>
    </a-card>

    <a-card :bordered="false" class="page-card table-card">
      <TableToolbar :exporter="exportAll" v-model:size="size" v-model:checked="checked" v-model:show-search="showSearch" :columns="columns" @refresh="load">
        <a-button v-perm="'ecom:customsInfo:add'" type="primary" @click="formRef.openCreate()">
          <template #icon><PlusOutlined /></template>{{ $t('ecomCustoms.info.add') }}
        </a-button>
        <a-button v-perm="'ecom:customsInfo:import'" @click="importOpen = true">
          <template #icon><ImportOutlined /></template>{{ $t('common.action.import') }}
        </a-button>
      </TableToolbar>
      <a-table row-key="id" :size="size" :columns="visibleColumns" :data-source="list" :loading="loading" :pagination="pagination"
               :scroll="{ x: scrollX, y: '100%' }" @change="onTableChange">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'material'">
            <div class="nowrap">{{ record.materialCode }}</div>
            <div class="sub-text">{{ record.materialName }}{{ record.materialSpec ? ` · ${record.materialSpec}` : '' }}</div>
          </template>
          <template v-else-if="column.key === 'brandType'"><DictTag type="ecom_customs_brand_type" :value="record.brandType" /></template>
          <template v-else-if="column.key === 'exportPreference'"><DictTag type="ecom_export_preference" :value="record.exportPreference" /></template>
          <template v-else-if="column.key === 'declarePrice'">
            {{ record.declarePrice != null ? `${price(record.declarePrice)} ${record.currency || ''}` : '-' }}
          </template>
          <template v-else-if="column.key === 'flags'">
            <a-tag v-if="record.hasBattery === 1" color="orange">{{ $t('ecomCustoms.info.battery') }}</a-tag>
            <a-tag v-if="record.hasMagnet === 1" color="purple">{{ $t('ecomCustoms.info.magnet') }}</a-tag>
            <span v-if="record.hasBattery !== 1 && record.hasMagnet !== 1">-</span>
          </template>
          <template v-else-if="column.key === 'action'">
            <TableActions
              :actions="[
                { type: 'edit', perm: 'ecom:customsInfo:edit', onClick: () => formRef.openEdit(record) },
                { type: 'delete', perm: 'ecom:customsInfo:remove', confirm: $t('ecomCustoms.info.deleteConfirm', { code: record.materialCode }), onClick: () => remove(record.id) }
              ]"
            />
          </template>
        </template>
      </a-table>
    </a-card>
    <CustomsInfoForm ref="formRef" @success="load" />
    <ImportModal v-model:open="importOpen" :title="$t('ecomCustoms.info.title')" :columns="importColumns" :importer="importCustomsInfo" :sample="importSample" @success="search" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ImportOutlined, PlusOutlined } from '@ant-design/icons-vue'
import SearchForm from '@/components/SearchForm.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import DictTag from '@/components/DictTag.vue'
import ImportModal from '@/components/ImportModal.vue'
import TableActions from '@/components/common/TableActions.vue'
import { actionColumn } from '@/components/common/tableActions'
import CustomsInfoForm from './CustomsInfoForm.vue'
import { deleteCustomsInfo, importCustomsInfo, pageCustomsInfo } from '@/api/ecom/customs'
import { useAction } from '@/composables/useAction'
import { useColumns } from '@/composables/useColumns'
import { useDict } from '@/composables/useDict'
import { useRouteOpen } from '@/composables/useRouteOpen'
import { useTable } from '@/composables/useTable'
import { price, qty } from '@/utils/number'
import { flagText, importColumns, importSample } from './info'

/** 物料报关信息：品名、HS 编码、申报要素、申报单价、重量、退税率与各目的国编码；导出的列与导入模板相同，可修改后再导入 */
const { t } = useI18n()
useDict('ecom_customs_brand_type', 'ecom_export_preference')

const columns = [
  {
    title: t('ecomCustoms.info.material'),
    key: 'material',
    width: 220,
    fixed: 'left',
    exportColumns: [{ title: t('ecomCustoms.info.materialCode'), dataIndex: 'materialCode' }, { title: t('ecomCustoms.info.materialName'), dataIndex: 'materialName' }]
  },
  { title: t('ecomCustoms.info.nameCn'), dataIndex: 'nameCn', width: 140, ellipsis: true },
  { title: t('ecomCustoms.info.nameEn'), dataIndex: 'nameEn', width: 160, ellipsis: true },
  { title: t('ecomCustoms.info.hsCode'), dataIndex: 'hsCode', width: 130 },
  { title: t('ecomCustoms.info.declareElements'), dataIndex: 'declareElements', width: 240, ellipsis: true },
  { title: t('ecomCustoms.info.brandType'), key: 'brandType', dataIndex: 'brandType', width: 130, dict: 'ecom_customs_brand_type' },
  { title: t('ecomCustoms.info.exportPreference'), key: 'exportPreference', dataIndex: 'exportPreference', width: 110, dict: 'ecom_export_preference' },
  { title: t('ecomCustoms.info.originCountry'), dataIndex: 'originCountry', width: 80 },
  {
    title: t('ecomCustoms.info.declarePrice'),
    key: 'declarePrice',
    width: 130,
    align: 'right',
    exportColumns: [{ title: t('ecomCustoms.info.declarePrice'), dataIndex: 'declarePrice' }, { title: t('ecomCustoms.info.currency'), dataIndex: 'currency' }]
  },
  { title: t('ecomCustoms.info.customsUnit'), dataIndex: 'customsUnit', width: 90 },
  { title: t('ecomCustoms.info.unitRatio'), dataIndex: 'unitRatio', width: 100, align: 'right', customRender: ({ text }) => qty(text, 6) },
  { title: t('ecomCustoms.info.netWeight'), dataIndex: 'netWeight', width: 110, align: 'right', customRender: ({ text }) => qty(text) },
  { title: t('ecomCustoms.info.grossWeight'), dataIndex: 'grossWeight', width: 110, align: 'right', customRender: ({ text }) => qty(text) },
  {
    title: t('ecomCustoms.info.flags'),
    key: 'flags',
    width: 130,
    exportColumns: [
      { title: t('ecomCustoms.info.hasBattery'), exportValue: (r) => flagText(r.hasBattery) },
      { title: t('ecomCustoms.info.hasMagnet'), exportValue: (r) => flagText(r.hasMagnet) }
    ]
  },
  { title: t('ecomCustoms.info.refundRate'), dataIndex: 'refundRate', width: 100, align: 'right' },
  { title: t('ecomCustoms.info.destText'), dataIndex: 'destText', width: 240, ellipsis: true },
  { title: t('ecomCustoms.info.texture'), dataIndex: 'texture', width: 120, ellipsis: true },
  { title: t('ecomCustoms.info.purpose'), dataIndex: 'purpose', width: 120, ellipsis: true },
  { title: t('common.field.remark'), dataIndex: 'remark', width: 160, ellipsis: true },
  actionColumn(2)
]
const { checked, visibleColumns, scrollX } = useColumns(columns, 'ecom-customs-info')
const showSearch = ref(true)
const emptyQuery = () => ({ keyword: undefined, hsCode: undefined })
const query = reactive(emptyQuery())
const { list, loading, size, pagination, load, search, onTableChange, exportAll } = useTable(pageCustomsInfo, query)
useRouteOpen({ keyword: (kw) => (query.keyword = kw), reload: () => search() })
onMounted(load)
function resetQuery() {
  Object.assign(query, emptyQuery())
  search()
}

const formRef = ref()
const importOpen = ref(false)
const remove = useAction(deleteCustomsInfo, { successKey: 'common.msg.deleteSuccess', reload: () => load() })
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.nowrap {
  white-space: nowrap;
}
</style>
