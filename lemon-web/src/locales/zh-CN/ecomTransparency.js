/** 亚马逊透明计划 */
export default {
  common: { store: '店铺', sku: '平台 SKU', title: '商品标题' },
  label: { name: '透明计划标签' },
  list: {
    add: '登记 SKU',
    edit: '修改登记',
    keywordPh: 'SKU / ASIN / GTIN / 标题',
    lowOnly: '只看余量不足',
    lowTip: '低于预警数 {n}，请到亚马逊透明计划后台下载后导入',
    tip: '亚马逊没有提供下载透明码的公开接口：请在透明计划后台下载透明码文件后导入，再按数量分配打印。每个码只能用于一件商品，打印后不会再次分配',
    available: '可用',
    used: '已使用',
    voided: '已作废',
    warnQty: '预警数',
    warnExtra: '可用数量低于它时发送站内消息，0 不预警',
    gtinExtra: '登记透明计划时使用的 UPC / EAN。填写后，导入自有序列号时会核对',
    gtinRule: '应为 8 到 14 位数字',
    deleteConfirm: '确定删除？已导入透明码的 SKU 不能删除，可以停用'
  },
  import: {
    title: '导入透明码',
    titleOf: '导入透明码 - {sku}',
    ok: '导入',
    tip: '支持 csv、txt、xlsx，自动识别文件中的透明码（AZ: 或 ZA: 开头，或 GTIN + 序列号）。请确认文件属于该 SKU，亚马逊生成的码无法自动核对商品',
    drag: '点击或拖入文件',
    found: '{file}：识别到 {n} 个透明码',
    tooMany: '一次最多导入 {n} 个，请拆分文件',
    done: '导入 {n} 个，重复跳过 {dup} 个，不正确 {bad} 个',
    samples: '不正确的示例：{list}',
    dupTip: '重复的透明码已经导入过，不会再次入库'
  },
  print: {
    action: '分配打印',
    titleOf: '分配并打印 - {sku}',
    ok: '分配并打印',
    qty: '打印数量',
    rest: '可用 {n} 个，一次最多 2000 个',
    remark: '用途',
    remarkPh: '如采购单号、头程货件号',
    tip: '分配后这些码记为已使用，不会再分配给其他商品。没有打印成功时，在「记录」中补打同一批'
  },
  batch: {
    title: '记录',
    titleOf: '导入与打印记录 - {sku}',
    type: '类型',
    qty: '数量',
    remark: '文件 / 用途',
    printCount: '打印次数',
    operator: '操作人',
    reprint: '补打',
    reprintConfirm: '补打会重印同一批码，请先销毁之前打印的标签，避免两件商品贴同一个码'
  },
  void: {
    title: '作废透明码',
    tip: '标签损坏或丢失时作废，作废后不能恢复',
    placeholder: '粘贴或扫描透明码，每行一个，最多 500 个',
    found: '识别到 {n} 个',
    done: '已作废 {n} 个'
  }
}
