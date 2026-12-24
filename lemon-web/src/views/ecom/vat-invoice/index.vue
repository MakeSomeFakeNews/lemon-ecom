<template>
  <div class="vat-page">
    <a-card :bordered="false" class="page-card tabs-card">
      <a-tabs v-model:active-key="tab">
        <a-tab-pane key="pending" :tab="$t('ecomVat.tab.pending')" />
        <a-tab-pane key="invoice" :tab="$t('ecomVat.tab.invoice')" />
        <a-tab-pane key="profile" :tab="$t('ecomVat.tab.profile')" />
      </a-tabs>
    </a-card>
    <PendingTab v-if="tab === 'pending'" />
    <InvoiceTab v-else-if="tab === 'invoice'" />
    <ProfileTab v-else />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import InvoiceTab from './InvoiceTab.vue'
import PendingTab from './PendingTab.vue'
import ProfileTab from './ProfileTab.vue'

/** VAT 发票：待开票订单、已开发票与贷项发票（可上传亚马逊欧洲站）、各站点的卖家税号 */
const tab = ref('pending')
</script>

<style scoped>
/* 标签页在上，下面的列表占满剩余高度（表头固定、表格内滚动） */
.vat-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.vat-page > .page-card + .page-card {
  margin-top: 0;
}
.vat-page > :last-child {
  flex: 1;
  min-height: 0;
  height: auto;
}
.tabs-card {
  flex: none;
}
.tabs-card :deep(.ant-card-body) {
  padding: 4px 24px 0;
}
.tabs-card :deep(.ant-tabs-nav) {
  margin-bottom: 0;
}
</style>
