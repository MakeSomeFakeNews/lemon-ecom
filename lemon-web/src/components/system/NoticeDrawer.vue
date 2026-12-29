<template>
  <a-drawer :open="open" :title="$t('system.notice.detailTitle')" width="min(760px, 100vw)" destroy-on-close @close="open = false">
    <a-spin :spinning="loading">
      <NoticeView v-if="notice" :notice="notice" />
    </a-spin>
  </a-drawer>
</template>

<script setup>
import { ref } from 'vue'
import NoticeView from './NoticeView.vue'
import { getMyNotice, readMyNotice } from '@/api/system/notice'
import { useLatest } from '@/composables/useLatest'

/**
 * 员工端公告详情：open(id) 打开，未读的打开即标记已读（对应的站内消息一并已读），触发 read 事件让列表刷新未读标记
 */
const emit = defineEmits(['read'])
const open = ref(false)
const loading = ref(false)
const notice = ref(null)

const latestShow = useLatest()
async function show(id) {
  const isCurrent = latestShow.begin()
  notice.value = null
  open.value = true
  loading.value = true
  try {
    const res = await getMyNotice(id)
    if (!isCurrent()) return
    notice.value = res
  } catch {
    if (!isCurrent()) return
    // 不存在、已撤回或已过期：错误提示由请求拦截器显示
    open.value = false
    return
  } finally {
    if (isCurrent()) loading.value = false
  }
  if (!notice.value.read) {
    await readMyNotice(id)
    emit('read', id)
    if (isCurrent()) notice.value.read = true
  }
}

defineExpose({ open: show })
</script>
