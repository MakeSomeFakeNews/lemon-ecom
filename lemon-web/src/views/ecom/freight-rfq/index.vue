<template>
  <div class="rfq-page">
    <a-card :bordered="false" class="page-card tabs-card">
      <a-tabs v-model:active-key="tab">
        <a-tab-pane key="rfq" :tab="$t('ecomRfq.rfq.title')" />
        <a-tab-pane key="history" :tab="$t('ecomRfq.history.title')" />
      </a-tabs>
    </a-card>
    <RfqList v-if="tab === 'rfq'" />
    <QuoteHistory v-else />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import QuoteHistory from './QuoteHistory.vue'
import RfqList from './RfqList.vue'

/** 货代询价：询价单（发出报价链接、比价、选定、写回货件）与历史报价 */
const tab = ref('rfq')
</script>

<style scoped>
.rfq-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.rfq-page > .page-card + .page-card {
  margin-top: 0;
}
.rfq-page > :last-child {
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
