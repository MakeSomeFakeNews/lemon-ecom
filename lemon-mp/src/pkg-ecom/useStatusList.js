import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onUnload } from '@dcloudio/uni-app'
import { t } from '@/locales'
import { usePaged } from '@/composables/usePaged'
import { ensureLogin } from '@/utils/session'
import { CHANGED } from './ecom'

/**
 * 按状态筛选的单据列表（头程货件、退货退款）：状态标签带数量、店铺、关键字；查询参数与 Web 端一致——status、keyword，id 直接打开详情。
 * kind 为 CHANGED 的键（详情处理后刷新），statuses() 返回状态字典，detailUrl 为详情页地址
 */
export function useStatusList({ kind, page, countBy, statuses, detailUrl }) {
  const status = ref('')
  const keyword = ref('')
  const storeId = ref(0)
  const counts = ref({})
  const filters = () => ({ storeId: storeId.value || undefined, keyword: keyword.value.trim() || undefined })
  const paged = usePaged((p) => page({ ...p, ...filters(), status: status.value || undefined }))

  const tabs = computed(() => [
    { value: '', label: t('common.all'), count: Object.values(counts.value).reduce((sum, n) => sum + (Number(n) || 0), 0) },
    ...statuses().map((d) => ({ value: d.value, label: d.label, count: counts.value[d.value] || 0 }))
  ])
  const filtered = computed(() => !!(keyword.value.trim() || storeId.value))

  function reload() {
    countBy(filters())
      .then((c) => (counts.value = c || {}))
      .catch(() => {})
    return paged.refresh()
  }
  function reset() {
    keyword.value = ''
    storeId.value = 0
    reload()
  }
  const open = (id) => uni.navigateTo({ url: `${detailUrl}?id=${id}` })

  onLoad(async (q) => {
    if (q.status) status.value = q.status
    if (q.keyword) keyword.value = decodeURIComponent(q.keyword)
    uni.$on(CHANGED[kind], reload)
    if (!(await ensureLogin())) return
    reload()
    if (Number(q.id)) open(Number(q.id))
  })
  onUnload(() => uni.$off(CHANGED[kind], reload))
  onPullDownRefresh(reload)
  onReachBottom(() => paged.more())

  return { status, keyword, storeId, tabs, filtered, paged, reload, reset, open }
}
