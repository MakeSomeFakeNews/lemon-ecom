import { reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { t } from '@/locales'
import { useDictStore } from '@/store/dict'
import { findDict } from '@/utils/dict'
import { writeExcel } from '@/utils/excel'

/** 导出最多读取的页数（每页 500 条） */
const EXPORT_MAX_PAGES = 20

/**
 * 通用分页表格：fetcher 接收 { current, size, ...query }，返回 { records, total }
 * options.params：自定义请求参数（如时间范围拆分为 beginTime/endTime）
 * options.onLoad(params)：用同一份参数刷新页签等附属数据，包含空页回退，不含导出
 * options.onLoadError：当前请求失败时作废相关附属数据，不处理已经过期的请求
 * options.clearOnError：页面通过 loadFailed 展示失败和重试入口，清空失效行及选择，不向调用方抛出列表读取错误
 * options.keepSelection：换页、改查询条件后保留勾选（跨页多选且列出已选内容的选择器用）；默认清空，避免批量操作提交已看不到的行；
 *   条件不变的刷新只保留仍在当前页的勾选（数据变化后排序改变，勾选的行可能已移到其他页）
 * options.rowKey：行标识，与表格的 row-key 一致（字段名或 (record) => 值），默认 id
 *
 * exportAll(columns)：按当前查询条件导出 Excel（传给 TableToolbar 的 exporter）。列取 dataIndex 或 key 对应的字段，
 * 列定义上 dict: '字典类型' 时导出字典标签，exportValue: (record) => 值 可自定义；操作列不导出。
 * 一列合并显示了几项信息（如「订单 / 交货日期」）时，用 exportColumns: [{ title, dataIndex | exportValue, dict }] 导出为多列，
 * 便于在 Excel 中筛选、计算；金额、数量导出原始数值，不带货币符号和千分位
 */
export function useTable(fetcher, query = {}, options = {}) {
  const { rowKey = 'id' } = options
  const keyOf = typeof rowKey === 'function' ? rowKey : (r) => r[rowKey]
  const route = useRoute()
  const list = ref([])
  const loading = ref(false)
  const loadFailed = ref(false)
  const size = ref('middle')
  const selectedKeys = ref([])
  const pagination = reactive({
    current: 1,
    pageSize: 10,
    total: 0,
    showSizeChanger: true,
    showQuickJumper: true,
    showTotal: (total) => t('common.table.total', { total })
  })

  // 请求序号：快速切换筛选条件时，只采用最后一次请求的结果，避免旧数据覆盖新数据
  let requestSeq = 0
  let lastParams

  function load() {
    return loadPage(options.params ? options.params({ ...query }) : { ...query })
  }

  async function loadPage(filters) {
    const seq = ++requestSeq
    loading.value = true
    loadFailed.value = false
    try {
      const params = { current: pagination.current, size: pagination.pageSize, ...filters }
      // 条件或页码变化后，之前勾选的行已不在列表中；条件不变的刷新在读取后去掉已不在当前页的
      const key = JSON.stringify(params)
      if (lastParams !== undefined && key !== lastParams && !options.keepSelection && selectedKeys.value.length) selectedKeys.value = []
      lastParams = key
      options.onLoad?.(params)
      const res = await fetcher(params)
      if (seq !== requestSeq) return
      list.value = res.records
      pagination.total = res.total
      // 删除最后一页的全部数据后回到上一页，沿用已提交的条件，避免读到尚未提交的输入。
      if (!res.records.length && pagination.current > 1) {
        pagination.current -= 1
        return loadPage(filters)
      }
      if (!options.keepSelection && selectedKeys.value.length) {
        const keys = new Set(res.records.map(keyOf))
        const kept = selectedKeys.value.filter((k) => keys.has(k))
        if (kept.length !== selectedKeys.value.length) selectedKeys.value = kept
      }
    } catch (error) {
      if (seq === requestSeq) options.onLoadError?.()
      if (!options.clearOnError) throw error
      if (seq !== requestSeq) return
      list.value = []
      pagination.total = 0
      selectedKeys.value = []
      loadFailed.value = true
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  function search() {
    pagination.current = 1
    load()
  }

  function onTableChange(pag) {
    pagination.current = pag.current
    pagination.pageSize = pag.pageSize
    load()
  }

  const rowSelection = reactive({
    selectedRowKeys: selectedKeys,
    onChange: (keys) => (selectedKeys.value = keys)
  })

  async function exportAll(columns, filename) {
    const cols = columns
      .filter((c) => c.key !== 'action' && (c.dataIndex || c.key || c.exportValue || c.exportColumns))
      .flatMap((c) => (c.exportColumns ? c.exportColumns.map((e) => ({ width: c.width, ...e })) : [c]))
    const dictStore = useDictStore()
    const dicts = {}
    await Promise.all(
      [...new Set(cols.map((c) => c.dict).filter(Boolean))].map(async (t) => (dicts[t] = await dictStore.load(t)))
    )
    const params = options.params ? options.params({ ...query }) : { ...query }
    const records = []
    let total = 0
    for (let page = 1; page <= EXPORT_MAX_PAGES; page++) {
      const res = await fetcher({ ...params, current: page, size: 500 })
      total = res.total
      records.push(...res.records)
      if (records.length >= total || !res.records.length) break
    }
    if (records.length < total) message.warning(t('components.table.exportLimited', { n: records.length }))
    const valueOf = (c, r) => {
      if (c.exportValue) return c.exportValue(r)
      const field = c.dataIndex || c.key
      let v = Array.isArray(field) ? field.reduce((o, k) => o?.[k], r) : r[field]
      if (c.dict) v = findDict(dicts[c.dict], v)?.label ?? v
      if (Array.isArray(v)) v = v.join(t('components.excel.listSep'))
      return v === null || v === undefined ? '' : typeof v === 'object' ? JSON.stringify(v) : v
    }
    await writeExcel(
      filename || route?.meta?.title || t('common.action.export'),
      cols.map((c) => ({ title: c.title, width: c.width ? Math.round(c.width / 7) : 16 })),
      records.map((r) => cols.map((c) => valueOf(c, r)))
    )
  }

  return { list, loading, loadFailed, size, pagination, selectedKeys, rowSelection, load, search, onTableChange, exportAll }
}
