/** VAT 发票 */
export default {
  tab: { pending: '待开票订单', invoice: '发票', profile: '卖家税号' },
  common: {
    store: '店铺',
    marketplace: '站点',
    orderNo: '平台订单号',
    buyer: '买家',
    currency: '币种',
    vatRate: '税率',
    vatNo: 'VAT 税号',
    net: '不含税金额',
    vat: '税额',
    gross: '含税金额'
  },
  pending: {
    keywordPh: '订单号 / 买家',
    orderDate: '下单日期',
    country: '收件国家',
    refund: '退款金额',
    profile: '卖家税号',
    profileSet: '已维护',
    profileMissing: '未维护',
    generate: '开票',
    tip: '已发货、由卖家申报 VAT / GST 的订单。平台代扣代缴的订单由平台开票，不在这里显示',
    confirmTitle: '为 {n} 张订单开票',
    confirmContent: '发票号连续生成，开票后不能修改或删除，退款时开贷项发票冲减。',
    uploadToo: '亚马逊欧洲站的订单同时上传发票'
  },
  invoice: {
    no: '发票号',
    type: '类型',
    date: '开票日期',
    origin: '冲减 {no}',
    credited: '已贷项',
    keywordPh: '发票号 / 订单号 / 买家',
    upload: '上传到亚马逊',
    uploadStatus: '上传状态',
    uploadTime: '提交时间',
    tip: '只有亚马逊欧洲站支持上传。每 2 分钟提交一批并查询结果，失败的可查看原因后重新上传'
  },
  credit: {
    title: '贷项发票',
    titleOf: '开贷项发票 - {no}',
    return: '退货退款单',
    amount: '含税金额（{currency}）',
    rest: '最多可冲减 {n}',
    reason: '原因',
    reasonExtra: '显示在贷项发票上，请用买家能看懂的语言填写',
    transactionId: '亚马逊交易号',
    transactionExtra: '上传到亚马逊时必填，见 VAT 发票数据报告（VAT Invoice Data Report）的 transaction-id 列',
    done: '已开贷项发票'
  },
  profile: {
    add: '新增税号',
    edit: '修改税号',
    allStores: '全部店铺',
    storeExtra: '不同店铺使用不同主体时，为店铺单独维护一份',
    legalName: '开票名称',
    address: '开票地址',
    invoicePrefix: '发票号前缀',
    invoiceSeq: '发票已用流水号',
    creditPrefix: '贷项发票前缀',
    creditSeq: '贷项已用流水号',
    seqTip: '发票号 = 前缀 + 6 位流水，从已用流水号的下一个开始连续生成。流水号只能改大',
    nextInvoice: '下一个发票号',
    nextCredit: '下一个贷项发票号',
    note: '发票底部说明',
    prefixRule: '最多 16 位字母、数字、斜杠、短横线、下划线',
    vatNoRule: '4 到 20 位字母和数字，不含空格',
    deleteConfirm: '确定删除该税号信息？已开的发票不受影响'
  },
  result: {
    generated: '已开票 {n} 张',
    queued: '{n} 张发票已排队上传',
    partial: '成功 {ok} 张，失败 {fail} 张',
    generateFail: '部分订单没有开票',
    uploadFail: '部分发票不能上传'
  }
}
