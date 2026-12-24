import { ref, watch } from 'vue'
import { mcfByPackages } from '@/api/ecom/mcf'
import { McfStatus } from '@/constants/enums'
import { useUserStore } from '@/store/user'

/** 配送单占用着包裹：已取消、失败之外的状态 */
export const mcfOccupied = (info) => !!info && ![McfStatus.CANCELLED, McfStatus.FAILED].includes(info.status)

/** 包裹列表的多渠道配送状态：列表变化后批量查询，返回 packageId → { mcfId, mcfNo, status, amzStoreName, trackingNo, errorMsg } */
export function useMcfPackages(list) {
  const userStore = useUserStore()
  const map = ref({})
  watch(
    list,
    async (rows) => {
      const ids = (rows || []).map((r) => r.id)
      if (!ids.length || !(userStore.hasPerm('ecom:package:list') || userStore.hasPerm('ecom:mcf:list'))) {
        map.value = {}
        return
      }
      map.value = Object.fromEntries(((await mcfByPackages(ids)) || []).map((r) => [r.packageId, r]))
    },
    { immediate: true }
  )
  return map
}
