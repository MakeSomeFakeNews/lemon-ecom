import { reactive } from 'vue'
import { getStoreOptions } from '@/api/ecom'
import { getToken } from '@/utils/auth'

/** 店铺列表：本区页面共用，换了账号（令牌变化）后重新加载，不同用户可见的店铺不同 */
const state = reactive({ list: [] })
let token = null

export function useStores() {
  const current = getToken()
  if (current && token !== current) {
    token = current
    state.list = []
    getStoreOptions()
      .then((list) => (state.list = list || []))
      .catch(() => (token = null))
  }
  return state
}
