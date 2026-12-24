<template>
  <a @click="router.push({ path: '/ecom/mcf', query: { id: info.mcfId } })"><DictTag type="ecom_mcf_status" :value="info.status" /></a>
  <a-tooltip v-if="info.errorMsg" :title="info.errorMsg"><ExclamationCircleOutlined class="warn" /></a-tooltip>
  <div class="sub-text">FBA · {{ info.amzStoreName }}</div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ExclamationCircleOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'

/** 包裹列表中的多渠道配送状态（点状态查看配送单），info 为 useMcfPackages 返回的一项 */
defineProps({ info: { type: Object, required: true } })
const router = useRouter()
</script>

<style scoped>
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
.warn {
  margin-left: 4px;
  color: var(--ant-color-warning, #faad14);
}
</style>
