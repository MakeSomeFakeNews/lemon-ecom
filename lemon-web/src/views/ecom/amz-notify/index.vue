<template>
  <div class="notify-page">
    <a-card :bordered="false" class="page-card tabs-card">
      <a-tabs v-model:active-key="tab">
        <a-tab-pane key="channel" :tab="$t('ecomNotify.tab.channel')" />
        <a-tab-pane key="log" :tab="$t('ecomNotify.tab.log')" />
      </a-tabs>
    </a-card>
    <ChannelTab v-if="tab === 'channel'" />
    <LogTab v-else />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import ChannelTab from './ChannelTab.vue'
import LogTab from './LogTab.vue'

/** 亚马逊通知：店铺的 SQS 队列与订阅、收到的通知及处理结果 */
const tab = ref('channel')
</script>

<style scoped>
/* 标签页在上，下面的列表占满剩余高度（表头固定、表格内滚动） */
.notify-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.notify-page > .page-card + .page-card {
  margin-top: 0;
}
.notify-page > :last-child {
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
