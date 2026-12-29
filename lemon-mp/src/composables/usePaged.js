import { reactive } from 'vue'

/**
 * 下拉刷新 + 触底加载的分页列表。fetcher 接收 { current, size }，返回 { records, total }（与后端分页接口一致）
 *
 *   const paged = usePaged((p) => pageCustomers({ ...p, keyword: keyword.value }))
 *   onLoad(() => paged.refresh()); onPullDownRefresh(() => paged.refresh()); onReachBottom(() => paged.more())
 *   模板：paged.list、<l-load-more :status="paged.status" />
 */
export function usePaged(fetcher, size = 20) {
  const state = reactive({
    list: [],
    total: 0,
    current: 0,
    /** loading | more | noMore */
    status: 'more',
    loaded: false,
    /** 第一页读取失败（列表已清空），空状态显示「加载失败」而不是「没有数据」 */
    failed: false
  })

  // 请求序号：切换筛选条件、刷新后，之前的请求（含触底加载）晚返回时丢弃
  let seq = 0

  async function fetch(page) {
    const current = ++seq
    state.status = 'loading'
    try {
      const res = await fetcher({ current: page, size })
      if (current !== seq) return
      const records = res?.records || []
      state.list = page === 1 ? records : state.list.concat(records)
      state.total = res?.total ?? state.list.length
      state.current = page
      state.failed = false
      state.status = state.list.length >= state.total || records.length < size ? 'noMore' : 'more'
    } catch (e) {
      if (current === seq) {
        state.status = 'more'
        // 第一页失败：条件可能已变，不能留着旧条件的列表和页码继续翻页，下次从第一页重新读取
        if (page === 1) Object.assign(state, { list: [], total: 0, current: 0, failed: true })
      }
      throw e
    } finally {
      if (current === seq) state.loaded = true
    }
  }

  state.refresh = () => fetch(1).catch(() => {}).finally(() => uni.stopPullDownRefresh())
  state.more = () => (state.status === 'more' ? fetch(state.current + 1).catch(() => {}) : Promise.resolve())
  return state
}
