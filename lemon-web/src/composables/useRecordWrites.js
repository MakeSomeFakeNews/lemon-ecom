import { shallowReactive } from 'vue'

/** 整组替换时，重开同一记录要等上一次提交结束再读。其他记录可以独立编辑。 */
export function useRecordWrites() {
  const pending = shallowReactive(new Map())
  const saving = (key, owner) => owner === undefined ? pending.has(key) : pending.get(key)?.owner === owner
  // 写失败时原请求仍会报错。重开的表单也必须重新读取服务端实际数据。
  const wait = (key) => pending.get(key)?.request.catch(() => {})

  async function track(key, request, owner) {
    pending.set(key, { request, owner })
    try {
      return await request
    } finally {
      pending.delete(key)
    }
  }
  return { saving, wait, track }
}
