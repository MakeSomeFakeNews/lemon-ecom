/** 商品速查（lookup.xxx）：搜索、查询价格设置、商品详情（库存分布、售价 / 进价历史、图片）、往来明细、价格参考 */
export default {
  entry: '商品速查',
  searchPh: '名称 / 规格 / 简拼 / 条码',
  voiceHold: '按住说话',
  voiceRelease: '松开结束',
  voiceFail: '没有识别到内容',
  voiceDenied: '请允许使用麦克风',
  colQty: '库存',
  colPrice: '价格',
  noPrice: '不显示价格',
  priceDenied: '没有权限查看所选价格，只显示库存',
  showPrice: '显示价格',
  empty: '没有找到与「{text}」匹配的商品，可以试试规格、编码或拼音首字母',
  emptyAll: '还没有商品，在电脑端「物料管理」中添加',
  noStock: '无货',
  tab: {
    stock: '库存',
    sales: '售价',
    purchase: '进价',
    image: '图片'
  },
  setting: {
    title: '显示哪种价格',
    tip: '选一种显示在搜索结果中，会记住你的选择；灰色的没有查看权限',
    purchase: '进货类',
    cost: '成本',
    sales: '销售类',
    none: '其他',
    noPermission: '无权限',
    saved: '已保存'
  },
  image: {
    empty: '没有图片，可在电脑端「物料管理」中上传'
  },
  stock: {
    batch: '批次 {batch}',
    expiry: '有效期至 {date}',
    frozen: '冻结 {n}',
    total: '各仓库合计',
    excluded: '含不良品仓、寄售仓等 {n}，搜索结果中的库存不包括这部分',
    empty: '各仓库都没有库存',
    history: '经营历史（进销存）'
  },
  price: {
    recent: '最近 3 次',
    latest: '最新',
    max: '最高',
    min: '最低',
    none: '暂无记录',
    noSales: '还没有销售记录',
    noPurchase: '还没有采购记录',
    noPermission: '没有查看该价格的权限',
    moreTrades: '全部交易历史',
    moreContent: '价格参考（报价、客户对比等）',
    scope: '按看得到的单据统计，单价为优惠前含税单价'
  },
  trades: {
    salesTitle: '售价交易历史',
    purchaseTitle: '进价交易历史',
    start: '开始日期',
    end: '结束日期',
    keywordPh: '单位编号、名称或电话',
    empty: '没有符合条件的交易',
    qty: '数量 {n}',
    prepared: '制单 {name}',
    reviewed: '复核 {name}'
  },
  ref: {
    title: '价格参考',
    keywordPh: '往来单位编码或名称',
    quotations: '报价',
    sales: '销售',
    purchases: '进货',
    customerCompare: '客户对比',
    supplierCompare: '供货商对比',
    noPermission: '没有查看价格参考的权限',
    empty: '没有符合条件的记录',
    last: '最新',
    min: '最低',
    max: '最高'
  }
}
