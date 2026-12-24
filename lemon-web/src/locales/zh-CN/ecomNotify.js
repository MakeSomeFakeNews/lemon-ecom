/** 亚马逊消息通知 */
export default {
  common: { store: '店铺', type: '通知类型', result: '收到 {received} 条，处理 {done} 条，失败 {failed} 条，推迟 {waiting} 条' },
  tab: { channel: '队列与订阅', log: '通知日志' },
  channel: {
    add: '新增队列',
    edit: '修改队列',
    tip: '亚马逊把订单、报价、报告、库存变化推送到您自己的 SQS 队列，系统每分钟收取一次。同一卖家账号的多个站点只需配置一个队列',
    guide: '先在 AWS 中建立标准队列，在队列的访问策略中允许亚马逊主体 437568002678 执行 sqs:SendMessage 和 sqs:GetQueueAttributes；再建立只有该队列收取、删除、查询属性权限的访问密钥',
    queueArn: 'SQS 队列 ARN',
    arnRule: '格式为 arn:aws:sqs:区域:账号:队列名称，不支持 FIFO 队列',
    region: '区域',
    regionExtra: '默认取 ARN 中的区域',
    keys: '访问密钥',
    keySaved: '已设置',
    keyMissing: '未设置',
    accessKeyId: '访问密钥 ID',
    secretAccessKey: '访问密钥',
    keyExtra: '加密保存，保存后不再显示',
    keep: '已设置，留空不修改',
    endpointUrl: '自定义服务地址',
    endpointExtra: '使用 VPC 终端节点等情况时填写，一般留空',
    subscriptions: '订阅',
    subCount: '{n} 种',
    lastPollTime: '最近收取',
    lastReceived: '收到消息数',
    test: '测试连接',
    testOk: '连接正常，队列中约有 {n} 条消息',
    poll: '立即收取',
    deleteConfirm: '删除后不再收取该店铺的通知，确定删除？'
  },
  sub: {
    title: '通知订阅 - {name}',
    tip: '订阅属于卖家账号，对该账号的全部站点生效',
    refresh: '从亚马逊刷新',
    on: '已订阅',
    off: '未订阅',
    subscribe: '订阅',
    unsubscribe: '取消订阅',
    unsubscribeConfirm: '取消后亚马逊不再推送这种通知，确定取消？',
    eventBridge: '亚马逊只推送到 EventBridge：订阅后在 AWS EventBridge 中关联合作伙伴事件源，并建规则转发到该队列'
  },
  typeDesc: {
    ORDER_CHANGE: '自动增量同步订单，同一店铺的多条合并、间隔至少 3 分钟',
    ANY_OFFER_CHANGED: '更新竞品价格，并在卖家数增加时提醒跟卖（每 5 分钟最多一条）',
    REPORT_PROCESSING_FINISHED: '报告生成后立即取回，不用等待轮询',
    FEED_PROCESSING_FINISHED: '上传 VAT 发票等处理完成后立即取回结果',
    FBA_INVENTORY_AVAILABILITY_CHANGES: '更新平台仓库存和 FBA 库存健康的数量',
    LISTINGS_ITEM_STATUS_CHANGE: '更新在线商品的在售、下架状态',
    FULFILLMENT_ORDER_STATUS: '多渠道配送的状态变化时立即同步，取回运单号'
  },
  log: {
    receiveTime: '收到时间',
    eventTime: '事件时间',
    bizKey: '对象',
    keywordPh: '订单号 / ASIN / SKU / 报告 ID / 通知 ID',
    message: '处理结果',
    attempts: '失败次数',
    nextTime: '下次处理',
    notificationId: '通知 ID',
    payload: '通知内容',
    retry: '重新处理'
  }
}
