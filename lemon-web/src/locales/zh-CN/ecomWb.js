/** 电商 → 野莓 Wildberries：FBS 供货单、销售报告拉取（后端 /ecom/wb） */
export default {
  supply: {
    store: '野莓店铺',
    pickStore: '请先选择野莓店铺',
    empty: '没有未交付或最近交付的供货单',
    tip: '订单发货时自动加入未交付的供货单；打印贴纸、装完后在这里交付，交付后打印二维码贴在货上',
    no: '供货单号',
    name: '名称',
    open: '装配中',
    delivered: '已交付',
    cargoType: '货物类型',
    cargo: { 1: '小件', 2: '超大件', 3: '大件' },
    crossBorder: '跨境',
    createdTime: '建立时间',
    closedTime: '交付时间',
    scanTime: '仓库扫描时间',
    rejectReason: '拒收原因',
    stickers: '订单贴纸',
    barcode: '二维码',
    deliver: '交付',
    deliverTitle: '交付供货单 {no}？',
    deliverContent: '交付后不能再加入订单，供货单中的订单全部变为「配送中」',
    deliverDone: '供货单已交付，请打印二维码',
    orders: '供货单订单',
    taskId: '装配任务',
    orderNo: '平台订单号',
    sku: '平台 SKU',
    problem: '标识码问题',
    problems: '{n} 个订单缺少标识码或没有通过校验，请在野莓后台补充后再交付',
    notLocal: '（系统中没有）'
  },
  settlement: {
    platformPull: '从平台拉取',
    pull: '从野莓拉取',
    pullTip: '导入野莓最近 90 天还没有导入的每周销售报告；平台每分钟只能取一份，一次最多 2 份，可能需要几分钟',
    pulled: '已导入 {processed} 份销售报告',
    remaining: '已导入 {processed} 份，还有 {remaining} 份，可稍后再次拉取或等待定时任务',
    none: '没有新的销售报告',
    failed: '导入 {processed} 份，失败 {failed} 份：{error}'
  }
}
