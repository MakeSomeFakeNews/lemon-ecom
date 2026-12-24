<template>
  <a-modal v-model:open="visible" :title="$t('ecomNotify.sub.title', { name: channel?.storeName || '' })" :width="760" :footer="null">
    <div class="bar">
      <span class="tip">{{ $t('ecomNotify.sub.tip') }}</span>
      <a-button v-perm="'ecom:amzNotify:edit'" size="small" :loading="loading" @click="refresh(channel.id)">
        <template #icon><SyncOutlined /></template>{{ $t('ecomNotify.sub.refresh') }}
      </a-button>
    </div>
    <a-table row-key="type" size="small" :columns="columns" :data-source="list" :loading="loading" :pagination="false">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'type'">
          <DictTag type="ecom_amz_notification_type" :value="record.type" />
          <div class="desc">{{ $t(`ecomNotify.typeDesc.${record.type}`) }}</div>
          <div v-if="record.eventBridge" class="desc warn">{{ $t('ecomNotify.sub.eventBridge') }}</div>
        </template>
        <template v-else-if="column.key === 'subscribed'">
          <a-tag :bordered="false" :color="record.subscribed ? 'green' : 'default'">{{ record.subscribed ? $t('ecomNotify.sub.on') : $t('ecomNotify.sub.off') }}</a-tag>
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button v-if="!record.subscribed" v-perm="'ecom:amzNotify:edit'" type="link" size="small" @click="subscribe(channel.id, record.type)">{{ $t('ecomNotify.sub.subscribe') }}</a-button>
          <a-popconfirm v-else :title="$t('ecomNotify.sub.unsubscribeConfirm')" @confirm="unsubscribe(channel.id, record.type)">
            <a-button v-perm="'ecom:amzNotify:edit'" type="link" size="small" danger>{{ $t('ecomNotify.sub.unsubscribe') }}</a-button>
          </a-popconfirm>
        </template>
      </template>
    </a-table>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { SyncOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import { listSubscriptions, refreshSubscriptions, subscribeNotification, unsubscribeNotification } from '@/api/ecom/amzNotify'
import { useAction } from '@/composables/useAction'
import { t } from '@/locales'

/** 店铺的通知订阅：ref 调用 open(队列)，@changed 后刷新列表 */
const emit = defineEmits(['changed'])
const visible = ref(false)
const loading = ref(false)
const channel = ref(null)
const list = ref([])
const columns = [
  { title: t('ecomNotify.common.type'), key: 'type' },
  { title: t('common.field.status'), key: 'subscribed', width: 90 },
  { title: t('common.action.operation'), key: 'action', width: 110 }
]

async function load() {
  loading.value = true
  try {
    list.value = (await listSubscriptions(channel.value.id)) || []
  } finally {
    loading.value = false
  }
}
async function open(record) {
  channel.value = record
  list.value = []
  visible.value = true
  await load()
}
async function changed() {
  await load()
  emit('changed')
}
const subscribe = useAction(subscribeNotification, { reload: changed, loading })
const unsubscribe = useAction(unsubscribeNotification, { reload: changed, loading })
const refresh = useAction(refreshSubscriptions, { reload: changed, loading })

defineExpose({ open })
</script>

<style scoped>
.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.tip,
.desc {
  color: var(--app-text-3);
  font-size: 12px;
}
.desc {
  margin-top: 2px;
}
.desc.warn {
  color: var(--status-warning, #d48806);
}
</style>
