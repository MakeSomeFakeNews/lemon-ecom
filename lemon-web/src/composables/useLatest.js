/**
 * 只接受最新一次请求的结果：快速切换单据、筛选条件时，旧请求晚返回不能覆盖当前内容
 *
 *   const latest = useLatest()
 *   async function load(id) {
 *     const isCurrent = latest.begin()
 *     const d = await getDetail(id)
 *     if (!isCurrent()) return
 *     detail.value = d
 *   }
 *
 * cancel()：作废进行中的请求（关闭弹窗、清空表单时）
 */
export function useLatest() {
  let seq = 0
  return {
    begin() {
      const current = ++seq
      return () => current === seq
    },
    cancel() {
      seq++
    }
  }
}
