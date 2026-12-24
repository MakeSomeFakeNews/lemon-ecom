/** 运营管理 → 数据分析 → 流量转化（后端 /ecom/traffic），以及从亚马逊拉取结算报告、同步平台仓库存的文字 */
export default {
  tip: '数据来自亚马逊销售与流量报告，约延迟 2 天且会回刷，日期为站点当地日期。自然流量 = 访客数 − 广告点击，为估算值：同一访客 24 小时内多次点击广告只算一个访客；广告点击和系统订单只统计有流量数据的日期',
  keywordPh: 'ASIN / 平台 SKU / 标题',
  dateRange: '日期范围',
  selectRange: '请选择日期范围',
  sync: '同步流量数据',
  syncTip: '每天一个报告任务，一次最多 60 天，最晚到昨天；亚马逊限制创建频率，任务会排队提交',
  syncCreated: '已创建 {n} 个报告任务，生成后自动下载，可在「亚马逊报告」中查看进度',
  syncRunning: '所选日期的报告任务正在进行中',
  trend: '每日趋势',
  rates: '赢得率与自然占比',
  measure: {
    sessions: '访客数',
    pageViews: '浏览量',
    units: '订购件数',
    sales: '订购销售额',
    conversion: '转化率'
  },
  sort: {
    SESSIONS: '按访客数排序',
    PAGE_VIEWS: '按浏览量排序',
    UNITS: '按订购件数排序',
    SALES: '按销售额排序',
    CONVERSION: '按转化率排序'
  },
  sessions: '访客数',
  pageViews: '浏览量',
  units: '订购件数',
  sales: '订购销售额',
  conversion: '转化率',
  buyBoxPercent: '购买按钮赢得率',
  adClicks: '广告点击',
  adOrders: '广告订单',
  naturalSessions: '自然访客',
  adSessions: '广告访客',
  naturalSessionPercent: '自然流量占比',
  naturalOrderPercent: '自然订单占比',
  systemUnits: '系统订单件数',
  systemOrders: '{n} 个平台订单',
  parentAsin: '父 ASIN',
  skuCount: '等 {n} 个',
  mom: '环比',
  points: '{n} 个百分点',
  compareRange: '环比区间：{range}',
  missingDays: '{n} 天没有流量数据',
  missingRates: '以下币种没有维护汇率，销售额未计入：{list}',
  settlement: {
    pull: '从亚马逊拉取',
    upload: '上传结算报告',
    pullTip: '列出亚马逊最近 90 天生成的结算报告，导入还没有的',
    pulled: '亚马逊共 {listed} 份结算报告，本次处理 {processed} 份，可在「亚马逊报告」中查看说明',
    pulledPartly: '本次处理 {processed} 份，失败 {failed} 份：{error}',
    uploadTip: '在卖家平台「付款 → 报告库」下载的「平面文件 V2」结算报告'
  },
  stock: {
    sync: '从平台同步',
    created: '已创建 FBA 库存报告任务，亚马逊生成后自动更新，可在「亚马逊报告」中查看进度'
  }
}
