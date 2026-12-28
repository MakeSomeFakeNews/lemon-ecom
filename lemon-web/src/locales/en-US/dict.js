// 字典标签英文翻译：dict_type -> { dict_value: 英文 }（与 sql/init.sql 一致），中文直接使用数据库中的标签
export default {
  // 通用状态
  sys_common_status: {
    '1': 'Enabled', // 启用
    '0': 'Disabled', // 停用
  },
  // 显示状态
  sys_show_hide: {
    '1': 'Visible', // 显示
    '0': 'Hidden', // 隐藏
  },
  // 菜单类型
  sys_menu_type: {
    'M': 'Directory', // 目录
    'C': 'Menu', // 菜单
    'F': 'Button', // 按钮
  },
  // 操作类型
  sys_oper_type: {
    '0': 'Other', // 其他
    '1': 'Create', // 新增
    '2': 'Update', // 修改
    '3': 'Delete', // 删除
    '4': 'Grant', // 授权
    '5': 'Export', // 导出
    '6': 'Force Logout', // 强退
    '7': 'Clear', // 清空
    '8': 'Import', // 导入
  },
  // 成功失败
  sys_success_fail: {
    '1': 'Success', // 成功
    '0': 'Failed', // 失败
  },
  // 数据权限
  sys_data_scope: {
    '1': 'All Data', // 全部数据
    '2': 'Custom', // 自定义数据
    '3': 'Own Department', // 本部门数据
    '4': 'Own Department & Below', // 本部门及以下数据
    '5': 'Self Only', // 仅本人数据
  },
  // 流程分类
  wf_category: {
    'PURCHASE': 'Purchasing', // 采购
    'SALES': 'Sales', // 销售
    'INVENTORY': 'Inventory', // 库存
    'FINANCE': 'Finance', // 财务
    'OTHER': 'Other', // 其他
    'PRODUCTION': 'Production', // 生产
    'HR': 'HR', // 人事
    'PROJECT': 'Project', // 项目
    'ADMIN': 'Administration', // 行政
    'QUALITY': 'Quality', // 质量
    'ECOM': 'E-commerce', // 电商
  },
  // 流程状态
  wf_status: {
    'RUNNING': 'In Approval', // 审批中
    'APPROVED': 'Approved', // 已通过
    'REJECTED': 'Rejected', // 已拒绝
    'CANCELED': 'Withdrawn', // 已撤销
  },
  // 审批动作
  wf_task_action: {
    'APPROVE': 'Approve', // 同意
    'REJECT': 'Reject', // 拒绝
    'TRANSFER': 'Transfer', // 转交
  },
  // 商品品牌
  wms_material_brand: {
    'OWN': 'Own Brand', // 自有品牌
    'OTHER': 'Other', // 其他
  },
  // 发票类型（开票类型，扩展值为税率）
  scm_invoice_kind: {
    'SPECIAL_13': 'VAT Special Invoice 13%', // 增值税专票 13%
    'SPECIAL_9': 'VAT Special Invoice 9%', // 增值税专票 9%
    'SPECIAL_6': 'VAT Special Invoice 6%', // 增值税专票 6%
    'NORMAL_13': 'VAT General Invoice 13%', // 增值税普票 13%
    'NORMAL_3': 'VAT General Invoice 3%', // 增值税普票 3%
    'NORMAL_1': 'VAT General Invoice 1%', // 增值税普票 1%
    'NONE': 'No Invoice', // 不开票
  },
  // 客户区域
  scm_region: {
    'EAST': 'East China', // 华东
    'SOUTH': 'South China', // 华南
    'NORTH': 'North China', // 华北
    'CENTRAL': 'Central China', // 华中
    'SOUTHWEST': 'Southwest China', // 西南
    'NORTHWEST': 'Northwest China', // 西北
    'NORTHEAST': 'Northeast China', // 东北
    'OVERSEAS': 'Overseas', // 海外
  },
  // 物料分类
  wms_material_category: {
    'RAW': 'Raw Material', // 原材料
    'SEMI': 'Semi-finished', // 半成品
    'FINISHED': 'Finished Goods', // 成品
    'PACKING': 'Packaging', // 包装材料
    'OTHER': 'Other', // 其他
    'LOW_VALUE': 'Low-value Consumable', // 低值易耗品
  },
  // 入库类型
  wms_in_type: {
    'PURCHASE': 'Purchase Receipt', // 采购入库
    'SALES_RETURN': 'Sales Return', // 销售退货
    'OTHER': 'Other Inbound', // 其他入库
    'CONSIGN_IN': 'Consignment Inbound', // 寄售入库
    'OPENING': 'Opening Inbound', // 期初入库
    'ASSEMBLY': 'Assembly/Disassembly', // 组装拆卸
  },
  // 出库类型
  // 入库类别（业务字典）
  wms_in_category: {
    SAMPLE_RETURN: 'Sample Return', // 样品退回
    GIFT: 'Gift Received', // 受赠入库
    USE_RETURN: 'Usage Return', // 领用退回
    OTHER: 'Other' // 其他
  },
  // 出库类别（业务字典）
  wms_out_category: {
    SAMPLE: 'Samples', // 样品出库
    GIFT: 'Giveaways', // 赠品出库
    WELFARE: 'Employee Welfare', // 福利领用
    RD: 'R&D Use', // 研发领用
    OFFICE: 'Office Use', // 办公领用
    OTHER: 'Other' // 其他
  },
  wms_out_type: {
    'SALES': 'Sales Delivery', // 销售出库
    'PURCHASE_RETURN': 'Purchase Return', // 采购退货
    'OTHER': 'Other Outbound', // 其他出库
    'SCRAP': 'Scrap Outbound', // 报废出库
    'CONSIGN': 'Consignment Consumption', // 寄售消耗
    'CONSUME': 'Department Issue', // 部门领用
    'ASSEMBLY': 'Assembly/Disassembly', // 组装拆卸
  },
  // 单据状态
  wms_doc_status: {
    'DRAFT': 'Draft', // 草稿
    'DONE': 'Completed', // 已完成
    'TRANSIT': 'In Transit', // 在途
    'APPROVING': 'In Approval', // 审批中
  },
  // 库存业务类型
  wms_biz_type: {
    'IN': 'Inbound', // 入库
    'OUT': 'Outbound', // 出库
    'TRANSFER': 'Transfer', // 调拨
    'CHECK': 'Stock Count', // 盘点
  },
  // 序列号状态
  wms_serial_status: {
    'IN_STOCK': 'In Stock', // 在库
    'OUT': 'Shipped Out', // 已出库
  },
  // 供应商等级
  scm_supplier_level: {
    'A': 'A - Excellent', // A 优秀
    'B': 'B - Good', // B 良好
    'C': 'C - Qualified', // C 合格
    'D': 'D - Needs Improvement', // D 待改进
  },
  // 客户等级
  scm_customer_level: {
    'VIP': 'Key Account', // 重点客户
    'NORMAL': 'Regular', // 普通客户
    'POTENTIAL': 'Prospect', // 潜在客户
  },
  // 订单状态
  scm_order_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVING': 'In Approval', // 审批中
    'APPROVED': 'Approved', // 已审核
    'PARTIAL': 'Partially Completed', // 部分完成
    'COMPLETED': 'Completed', // 已完成
    'CLOSED': 'Closed', // 已关闭
  },
  // 出入库种类
  scm_trade_kind: {
    'PURCHASE_IN': 'Purchase Receipt', // 采购入库
    'PURCHASE_RETURN': 'Purchase Return', // 采购退货
    'SALES_OUT': 'Sales Delivery', // 销售出库
    'SALES_RETURN': 'Sales Return', // 销售退货
  },
  // 发运状态
  scm_shipment_status: {
    'PENDING': 'To Ship', // 待发运
    'SHIPPED': 'In Transit', // 运输中
    'SIGNED': 'Delivered', // 已签收
    'EXCEPTION': 'Exception', // 异常
  },
  // 承运商
  scm_carrier: {
    'SF': 'SF Express', // 顺丰速运
    'JD': 'JD Logistics', // 京东物流
    'ZTO': 'ZTO Express', // 中通快递
    'DEPPON': 'Deppon Logistics', // 德邦物流
    'SELF': 'Pickup / Self-delivery', // 自提 / 自送
  },
  // 订单来源
  scm_order_source: {
    'PURCHASE_PLAN': 'Purchase Plan', // 采购计划
    'MANUAL': 'Manual', // 手工
    'CONSIGN': 'Consignment Settlement', // 寄售结算
    'IMPORT': 'External Import', // 外部导入
    'DIRECT': 'Direct Document', // 直接开单
  },
  // 科目类别
  fin_account_category: {
    'ASSET': 'Assets', // 资产
    'LIABILITY': 'Liabilities', // 负债
    'EQUITY': 'Owners\' Equity', // 所有者权益
    'COST': 'Costs', // 成本
    'PROFIT': 'Profit & Loss', // 损益
  },
  // 凭证状态
  fin_voucher_status: {
    'DRAFT': 'Unapproved', // 未审核
    'AUDITED': 'Approved', // 已审核
    'POSTED': 'Posted', // 已记账
    'APPROVING': 'In Approval', // 审批中
  },
  // 凭证来源
  fin_voucher_source: {
    'MANUAL': 'Manual', // 手工
    'AR': 'Receivable', // 应收
    'AP': 'Payable', // 应付
    'RECEIPT': 'Receipt', // 收款
    'PAYMENT': 'Payment', // 付款
    'DEPRECIATION': 'Depreciation', // 折旧
    'ASSET': 'Asset Disposal', // 资产处置
    'COST': 'Cost Carry-forward', // 成本结转
    'CLOSE': 'P&L Carry-forward', // 结转损益
    'EXPENSE': 'Expense', // 费用
    'ADVANCE': 'Advances', // 预收预付
    'BAD_DEBT': 'Bad Debt', // 坏账
    'REVERSAL': 'Reversal', // 红字冲销
    'TAX': 'Taxes', // 税费
    'CLAIM': 'Expense Claim', // 报销
    'LOAN': 'Loan', // 借款
    'FX': 'Exchange Gain/Loss', // 汇兑
    'TRANSFER': 'Account Transfer', // 账户调拨
    'INCOME_EXPENSE': 'Other Income / Expense', // 其他收支
    'NETTING': 'AR/AP Netting', // 应收应付对冲
  },
  // 核销状态
  fin_bill_status: {
    'UNSETTLED': 'Unsettled', // 未核销
    'PARTIAL': 'Partially Settled', // 部分核销
    'SETTLED': 'Settled', // 已核销
  },
  // 应收应付来源
  fin_bill_source: {
    'SALES_OUT': 'Sales Delivery', // 销售出库
    'SALES_RETURN': 'Sales Return', // 销售退货
    'PURCHASE_IN': 'Purchase Receipt', // 采购入库
    'PURCHASE_RETURN': 'Purchase Return', // 采购退货
    'MANUAL': 'Opening / Manual', // 期初 / 手工
    'ASSET': 'Fixed Asset', // 固定资产
    'OFFSET': 'Offset', // 冲账单
    'ORDER_ADJUST': 'Order Rounding Adjustment', // 订单尾差调整
    'PURCHASE_FREIGHT': 'Purchase Freight', // 采购运费
    'SALES_FREIGHT': 'Sales Freight', // 销售运费
    'SALES_RETURN_FREIGHT': 'Sales Return Freight', // 销售退货运费
    'PURCHASE_RETURN_FREIGHT': 'Purchase Return Freight', // 采购退货运费
    'PLATFORM_FEE': 'Marketplace Fees', // 电商平台费用
  },
  // 运费承担
  scm_freight_bearer: {
    'COMPANY': 'Company Pays', // 本公司承担
    'CUSTOMER': 'Customer Pays (Advanced)', // 客户承担（代垫）
    'SUPPLIER': 'Advanced by Supplier', // 供应商代垫
  },
  // 运费结算方式
  scm_freight_settle: {
    'CASH': 'Cash', // 现付
    'MONTHLY': 'Monthly', // 月结
  },
  // 冲账项目
  fin_offset_item: {
    'FREIGHT': 'Freight Paid on Behalf', // 垫付运费
    'REBATE': 'Sales Rebate', // 销售返利
    'WARRANTY': 'Warranty Compensation', // 三包赔偿
    'OTHER': 'Other', // 其他
  },
  // 冲账单状态
  fin_offset_status: {
    'DRAFT': 'Pending Review', // 待复核
    'REVIEWED': 'Reviewed', // 已复核
  },
  // 结算方式
  fin_settle_method: {
    'TRANSFER': 'Bank Transfer', // 银行转账
    'CASH': 'Cash', // 现金
    'DRAFT': 'Acceptance Bill', // 承兑汇票
    'ONLINE': 'Alipay / WeChat Pay', // 支付宝 / 微信
  },
  // 资产类别
  fin_asset_category: {
    'BUILDING': 'Buildings', // 房屋建筑物
    'MACHINE': 'Machinery', // 机器设备
    'VEHICLE': 'Vehicles', // 运输工具
    'ELECTRONIC': 'Electronic Equipment', // 电子设备
    'FURNITURE': 'Office Furniture', // 办公家具
  },
  // 资产状态
  fin_asset_status: {
    'IN_USE': 'In Use', // 在用
    'IDLE': 'Idle', // 闲置
    'DISPOSED': 'Disposed', // 已处置
  },
  // 消息类别
  sys_message_category: {
    'APPROVAL': 'Approval', // 审批
    'REMIND': 'Reminder', // 提醒
    'ALERT': 'Alert', // 预警
    'SYSTEM': 'System', // 系统
    'NOTICE': 'Notice', // 公告
  },
  // 审批状态
  sys_approve_status: {
    'APPROVED': 'Effective', // 已生效
    'APPROVING': 'In Approval', // 审批中
    'REJECTED': 'Rejected', // 已拒绝
    'CANCELED': 'Withdrawn', // 已撤回
    'DONE': 'Effective', // 已生效
    'DRAFT': 'Draft', // 草稿
  },
  // 冻结状态
  wms_hold_status: {
    'PENDING': 'Pending Inspection', // 待检
    'REJECTED': 'Rejected', // 不合格
    'RELEASED': 'Released', // 已放行
    'RETURNED': 'Returned', // 已退货
  },




  // 仓库类型
  wms_warehouse_type: {
    'NORMAL': 'General', // 普通仓
    'RAW': 'Raw Materials', // 原料仓
    'FINISHED': 'Finished Goods', // 成品仓
    'DEFECT': 'Defective Goods', // 不良品仓
    'CONSIGN_OUT': 'Customer Consignment', // 客户寄售仓
    'CONSIGN_IN': 'Supplier Consignment', // 供应商寄售仓
  },
  // 发票类型
  fin_invoice_type: {
    'SPECIAL': 'Special VAT Invoice', // 增值税专用发票
    'NORMAL': 'General VAT Invoice', // 普通发票
    'E_SPECIAL': 'Digital Invoice (Special)', // 数电票（专票）
    'E_NORMAL': 'Digital Invoice (General)', // 数电票（普票）
  },
  // 报销状态
  fin_claim_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVING': 'In Approval', // 审批中
    'APPROVED': 'To Pay', // 待付款
    'PAID': 'Paid', // 已付款
  },
  // 借款状态
  fin_loan_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVING': 'In Approval', // 审批中
    'APPROVED': 'To Pay', // 待付款
    'PAID': 'Outstanding', // 未还清
    'CLEARED': 'Repaid', // 已还清
  },
  // 预算控制
  fin_budget_control: {
    'NONE': 'No Control', // 不控制
    'WARN': 'Warn on Overrun', // 超预算提示
    'BLOCK': 'Block on Overrun', // 超预算禁止
  },
  // 变更单状态
  scm_change_status: {
    'APPROVING': 'In Approval', // 审批中
    'APPROVED': 'Effective', // 已生效
    'REJECTED': 'Rejected', // 已驳回
  },



  // 采购合同类型
  scm_contract_type: {
    'FRAMEWORK': 'Framework Agreement', // 框架协议
    'FIXED': 'Fixed-quantity Contract', // 固定数量合同
  },
  // 采购合同状态
  scm_contract_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVING': 'In Approval', // 审批中
    'ACTIVE': 'Active', // 生效
    'CLOSED': 'Closed', // 已关闭
  },


  // 供应商确认
  scm_supplier_confirm: {
    'ACCEPTED': 'Accepted', // 已接受
    'REJECTED': 'Rejected', // 已拒绝
  },
  // 对账单状态
  fin_statement_status: {
    'DRAFT': 'Draft', // 草稿
    'SENT': 'Pending Confirmation', // 待确认
    'CONFIRMED': 'Confirmed', // 已确认
    'DISPUTED': 'Disputed', // 有异议
  },
  // 资产变动类型
  fin_asset_move_type: {
    'ASSIGN': 'Assign', // 领用
    'RETURN': 'Return', // 归还
    'TRANSFER': 'Transfer', // 调拨
  },
  // 资产盘点状态
  fin_asset_check_status: {
    'CHECKING': 'Counting', // 盘点中
    'DONE': 'Completed', // 已完成
  },
  // 资产盘点结果
  fin_asset_check_result: {
    'PENDING': 'Not Counted', // 待盘
    'NORMAL': 'Matched', // 相符
    'MOVED': 'Location Changed', // 位置变化
    'LOSS': 'Shortage', // 盘亏
    'GAIN': 'Surplus', // 盘盈
  },
  // 易耗品领用状态
  fin_consumable_status: {
    'DRAFT': 'Draft', // 草稿
    'CONFIRMED': 'Issued', // 已出库
  },
  // 促销类型
  scm_promo_type: {
    'DISCOUNT': 'Discount', // 折扣
    'REDUCE': 'Spend & Save', // 满减
    'GIFT': 'Buy & Get Free', // 买赠
  },




  // 收支方向
  fin_fund_direction: {
    'IN': 'Income', // 收入
    'OUT': 'Expense', // 支出
  },
  // 收支单状态
  fin_io_status: {
    'DRAFT': 'Unconfirmed', // 待确认
    'CONFIRMED': 'Confirmed', // 已确认
  },
  // 关联单位类型
  fin_io_partner_type: {
    'CUSTOMER': 'Customer', // 客户
    'SUPPLIER': 'Supplier', // 供应商
    'OTHER': 'Other', // 其他
  },
  // 手续费支付账户
  fin_fee_bearer: {
    'FROM': 'Paid by Source Account', // 转出账户支付
    'TO': 'Paid by Receiving Account', // 转入账户支付
  },
  // 销售渠道
  scm_channel: {
    'DIRECT': 'Direct', // 直销
    'DEALER': 'Dealer', // 经销商
  },
  // 库位类型
  wms_location_type: {
    'STORAGE': 'Storage', // 存储位
    'PICK': 'Picking', // 拣货位
    'RECEIVE': 'Receiving Staging', // 收货暂存
    'SHIP': 'Shipping Staging', // 发货暂存
    'DEFECT': 'Defective', // 不良品位
  },

  // 存货计价方法
  wms_cost_method: {
    'WEIGHTED': 'Monthly Weighted Average', // 月末一次加权平均
    'MOVING': 'Moving Average', // 移动加权平均
    'FIFO': 'FIFO', // 先进先出
  },
  // 组装拆卸种类
  wms_assembly_kind: {
    'ASSEMBLE': 'Assembly', // 组装
    'DISASSEMBLE': 'Disassembly', // 拆卸
  },

  // 价格控制方式
  scm_price_control_mode: {
    'WARN': 'Warn', // 提示
    'BLOCK': 'Block Saving', // 禁止保存
  },
  // 自定义字段类型
  sys_custom_field_type: {
    'TEXT': 'Text', // 文本
    'TEXTAREA': 'Multi-line Text', // 多行文本
    'NUMBER': 'Number', // 数字
    'DATE': 'Date', // 日期
    'SELECT': 'Dropdown', // 下拉选择
    'BOOL': 'Yes/No', // 是否
  },
  // 集成平台
  sys_im_platform: {
    'DINGTALK': 'DingTalk', // 钉钉
    'WECOM': 'WeCom', // 企业微信
    'FEISHU': 'Feishu (Lark)', // 飞书
  },
  // 公告状态
  sys_notice_status: {
    'DRAFT': 'Draft', // 草稿
    'PUBLISHED': 'Published', // 已发布
    'WITHDRAWN': 'Withdrawn', // 已撤回
  },
  // 公告发布范围
  sys_notice_scope: {
    'ALL': 'Everyone', // 全员
    'DEPT': 'Departments', // 指定部门
    'ROLE': 'Roles', // 指定角色
  },
  // 公告类型
  sys_notice_type: {
    'NOTICE': 'Notice', // 通知
    'ANNOUNCE': 'Announcement', // 公告
    'POLICY': 'Policy', // 制度
    'EVENT': 'Event', // 活动
  },
  // 电商平台
  ecom_platform: {
    'AMAZON': 'Amazon', // 亚马逊
    'ALIEXPRESS': 'AliExpress', // 速卖通
    'EBAY': 'eBay', // eBay
    'SHOPEE': 'Shopee', // Shopee
    'LAZADA': 'Lazada', // Lazada
    'SHOPIFY': 'Shopify', // Shopify
    'TIKTOK': 'TikTok Shop', // TikTok Shop
    'TEMU': 'Temu', // Temu
    'WALMART': 'Walmart', // 沃尔玛
    'OZON': 'Ozon', // Ozon
    'MERCADO_LIBRE': 'Mercado Libre', // 美客多
    'WILDBERRIES': 'Wildberries', // 野莓
    'OTHER': 'Other', // 其他
  },
  // 配送方式
  ecom_fulfillment: {
    'PLATFORM': 'Platform Fulfilled', // 平台仓配送
    'SELLER': 'Seller Fulfilled', // 自发货
  },
  // 在线商品状态
  ecom_listing_status: {
    'ACTIVE': 'Active', // 在售
    'INACTIVE': 'Inactive', // 下架
    'INCOMPLETE': 'Incomplete', // 信息不完整
    'DELETED': 'Deleted', // 已删除
  },
  // 平台订单状态
  ecom_order_status: {
    'PENDING': 'Pending Payment', // 待付款
    'UNSHIPPED': 'Unshipped', // 待发货
    'SHIPPED': 'Shipped', // 已发货
    'CANCELLED': 'Cancelled', // 已取消
    'REFUNDED': 'Refunded', // 已退款
  },
  // 货件状态
  ecom_inbound_cost_alloc: {
    QTY: 'By quantity',
    WEIGHT: 'By weight',
    VOLUME: 'By volume',
    VALUE: 'By value'
  },
  ecom_inbound_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVING': 'Approving', // 审批中
    'SHIPPED': 'In Transit', // 已发运
    'RECEIVED': 'Received', // 已签收
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 结算单状态
  ecom_settlement_status: {
    'IMPORTED': 'Imported', // 已导入
    'CONFIRMED': 'Confirmed', // 已确认
  },
  // 结算明细类型
  ecom_settlement_item_type: {
    'LONG_STORAGE': 'Long-term Storage Fee', // 长期仓储费
    'REMOVAL': 'Removal / Disposal Fee', // 移除 / 弃置费
    'RETURN_FEE': 'Return Processing Fee', // 退货处理费
    'INBOUND_FEE': 'Inbound Placement Fee', // 入库配置费
    'SUBSCRIPTION': 'Subscription Fee', // 订阅费
    'PROMOTION': 'Promotion Fee', // 促销费
    'COUPON': 'Coupon', // 优惠券
    'DEAL': 'Deal Fee', // 秒杀费
    'REIMBURSEMENT': 'Reimbursement', // 赔偿
    'RESERVE': 'Reserve / Release', // 预留 / 释放
    'MARKETPLACE_TAX': 'Marketplace Facilitator Tax', // 平台代收代缴税
    'ORDER': 'Order Revenue', // 订单收入
    'REFUND': 'Refund', // 退款
    'COMMISSION': 'Commission', // 平台佣金
    'FULFILLMENT': 'Fulfillment Fee', // 配送费
    'STORAGE': 'Storage Fee', // 仓储费
    'AD': 'Advertising', // 广告费
    'OTHER': 'Other Fees', // 其他费用
    'ADJUSTMENT': 'Adjustment', // 调整
  },
  // 退货退款类型
  ecom_return_type: {
    'REFUND_ONLY': 'Refund Only', // 仅退款
    'RETURN_REFUND': 'Return & Refund', // 退货退款
  },
  // 退货退款状态
  ecom_return_status: {
    'PENDING': 'Pending', // 待处理
    'RECEIVED': 'Received', // 已入库
    'REFUNDED': 'Refunded', // 已退款
    'CLOSED': 'Closed', // 已关闭
  },
  // 补货紧急程度
  ecom_replenish_level: {
    'OK': 'Sufficient', // 充足
    'WARN': 'Warning', // 预警
    'URGENT': 'Urgent', // 紧急
  },
  // 电商站点
  ecom_marketplace: {
    'US': 'United States', // 美国
    'CA': 'Canada', // 加拿大
    'MX': 'Mexico', // 墨西哥
    'BR': 'Brazil', // 巴西
    'UK': 'United Kingdom', // 英国
    'DE': 'Germany', // 德国
    'FR': 'France', // 法国
    'IT': 'Italy', // 意大利
    'ES': 'Spain', // 西班牙
    'NL': 'Netherlands', // 荷兰
    'PL': 'Poland', // 波兰
    'SE': 'Sweden', // 瑞典
    'AE': 'UAE', // 阿联酋
    'SA': 'Saudi Arabia', // 沙特
    'JP': 'Japan', // 日本
    'AU': 'Australia', // 澳大利亚
    'SG': 'Singapore', // 新加坡
    'MY': 'Malaysia', // 马来西亚
    'TH': 'Thailand', // 泰国
    'PH': 'Philippines', // 菲律宾
    'VN': 'Vietnam', // 越南
    'ID': 'Indonesia', // 印度尼西亚
    'GLOBAL': 'Global', // 全球站
    'RU': 'Russia', // 俄罗斯
  },
  // 运输方式
  ecom_transport_mode: {
    'AIR': 'Air Freight', // 空运
    'SEA': 'Sea Freight', // 海运
    'EXPRESS': 'International Express', // 国际快递
    'RAIL': 'Rail', // 铁路
    'TRUCK': 'Truck', // 卡航
    'LINE': 'Line Haul Parcel', // 专线小包
  },
  // 退货原因
  ecom_return_reason: {
    'QUALITY': 'Quality Issue', // 质量问题
    'DAMAGED': 'Damaged in Transit', // 运输破损
    'WRONG_ITEM': 'Wrong Item', // 发错货
    'NOT_AS_DESCRIBED': 'Not as Described', // 与描述不符
    'NOT_NEEDED': 'No Longer Needed', // 买家不想要
    'LATE': 'Arrived Too Late', // 送达太迟
    'OTHER': 'Other', // 其他
    'SIZE': 'Wrong Size / Spec', // 尺寸 / 规格不合适
    'NOT_RECEIVED': 'Item Not Received', // 未收到货
  },
  // 订单处理状态
  ecom_local_status: {
    'PENDING': 'To Review', // 待审核
    'ON_HOLD': 'On Hold', // 已挂起
    'EXCEPTION': 'Exception', // 异常
    'OUT_OF_STOCK': 'Out of Stock', // 缺货
    'AUDITED': 'To Label', // 待打单
    'LABELED': 'To Ship', // 待发货
    'OUTBOUND': 'Shipped Out', // 已出库
    'PARTIAL': 'Partially Shipped', // 部分发货
    'SHIPPED': 'Shipped', // 已发货
    'CLOSED': 'Closed', // 已关闭
  },
  // 包裹状态
  ecom_package_status: {
    'WAIT_LABEL': 'To Label', // 待打单
    'LABELED': 'To Ship', // 待发货
    'SHIPPED': 'Shipped', // 已发货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 对接物流商
  ecom_carrier: {
    'FOURPX': '4PX', // 递四方 4PX
    'YUNEXPRESS': 'YunExpress', // 云途物流
  },
  // 渠道同步类型
  ecom_sync_type: {
    'MESSAGES': 'Buyer Messages', // 买家消息
    'REVIEWS': 'Reviews', // 评价
    'REVIEW_REQUEST': 'Review Requests', // 请求评价
    'ORDERS': 'Fetch Orders', // 拉取订单
    'SHIP_CONFIRM': 'Confirm Shipment', // 回传发货
    'INVENTORY_PUSH': 'Push Inventory', // 回传库存
    'LISTINGS': 'Fetch Listings', // 拉取商品
    'PLATFORM_STOCK': 'Platform Stock', // 平台仓库存
    'AUTH': 'Authorization', // 授权
  },
  // 商品组成方式
  ecom_compose_type: {
    'SINGLE': 'Single', // 单品
    'BUNDLE': 'Bundle', // 组合
  },
  // 发货计划状态
  ecom_shipment_plan_status: {
    'DRAFT': 'Draft', // 草稿
    'CONFIRMED': 'Confirmed', // 已确认
    'GENERATED': 'Shipments Generated', // 已生成货件
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 采购计划状态
  ecom_purchase_plan_status: {
    'DRAFT': 'Draft', // 草稿
    'APPROVED': 'Approved', // 已审核
    'ORDERED': 'Ordered', // 已下单
    'CLOSED': 'Closed', // 已关闭
  },
  // 预测方法
  ecom_forecast_method: {
    'MA': 'Moving Average', // 移动平均
    'WMA': 'Weighted Moving Average', // 加权移动平均
    'HOLT': 'Exponential Smoothing (Holt)', // 指数平滑（Holt）
    'SEASONAL': 'Weekday Seasonality', // 星期季节性
  },
  // ABC 分类
  ecom_abc_class: {
    'A': 'Class A', // A 类
    'B': 'Class B', // B 类
    'C': 'Class C', // C 类
  },
  // 税种
  ecom_tax_type: {
    'VAT': 'VAT', // 增值税 VAT
    'GST': 'GST', // 商品及服务税 GST
    'SALES_TAX': 'Sales Tax', // 销售税 Sales Tax
  },
  // 回款状态
  ecom_payout_status: {
    'PENDING': 'Pending', // 未到账
    'RECEIVED': 'Received', // 已到账
    'DIFF': 'Difference', // 有差异
  },
  // 费用分摊方式
  ecom_fee_alloc_method: {
    'SKU': 'By SKU', // 按 SKU 直接归属
    'QTY': 'By Quantity', // 按销量
    'SALES': 'By Sales', // 按销售额
    'STORE': 'Store Level', // 留在店铺
  },
  // 收款平台（业务字典）
  ecom_payout_channel: {
    'PINGPONG': 'PingPong', // PingPong
    'LIANLIAN': 'LianLian Pay', // 连连支付
    'PAYONEER': 'Payoneer', // Payoneer
    'WORLDFIRST': 'WorldFirst', // 万里汇 WorldFirst
    'AIRWALLEX': 'Airwallex', // 空中云汇 Airwallex
    'BANK': 'Bank', // 银行
    'OTHER': 'Other', // 其他
  },
  // 结算明细类型 ecom_settlement_item_type 新增以下取值（合并到已有的 ecom_settlement_item_type 中，原有取值不变）：
  // 广告类型
  ecom_ad_type: {
    'SP': 'Sponsored Products', // 商品推广 SP
    'SB': 'Sponsored Brands', // 品牌推广 SB
    'SD': 'Sponsored Display', // 展示型推广 SD
    'GENERIC': 'Platform Generic', // 平台通用
  },
  // 广告状态
  ecom_ad_status: {
    'ENABLED': 'Enabled', // 启用
    'PAUSED': 'Paused', // 暂停
    'ARCHIVED': 'Archived', // 已归档
  },
  // 广告匹配方式
  ecom_ad_match_type: {
    'EXACT': 'Exact', // 精准
    'PHRASE': 'Phrase', // 词组
    'BROAD': 'Broad', // 广泛
    'NEGATIVE_EXACT': 'Negative Exact', // 否定精准
    'NEGATIVE_PHRASE': 'Negative Phrase', // 否定词组
  },
  // 广告规则动作
  ecom_ad_rule_action: {
    'BID_PERCENT': 'Adjust Bid by %', // 竞价按百分比调整
    'BID_SET': 'Set Bid', // 竞价调整到固定值
    'BUDGET_PERCENT': 'Adjust Budget by %', // 日预算按百分比调整
    'BUDGET_SET': 'Set Budget', // 日预算调整到固定值
    'PAUSE': 'Pause', // 暂停
    'ENABLE': 'Enable', // 启用
    'NOTIFY': 'Notify Only', // 仅提醒
  },
  // 广告执行状态
  ecom_ad_log_status: {
    'PENDING': 'Pending', // 待处理
    'APPLIED': 'Applied', // 已执行
    'MANUAL': 'Done Manually', // 已手工执行
    'FAILED': 'Failed', // 失败
    'NOTIFIED': 'Notified', // 仅提醒
    'IGNORED': 'Ignored', // 已忽略
  },
  // 客服会话状态
  ecom_cs_thread_status: {
    'PENDING': 'Awaiting Reply', // 待回复
    'REPLIED': 'Replied', // 已回复
    'CLOSED': 'Closed', // 已关闭
  },
  // 评价处理状态
  ecom_cs_review_status: {
    'NONE': 'No Action Needed', // 无需处理
    'PENDING': 'To Handle', // 待处理
    'PROCESSING': 'In Progress', // 处理中
    'RESOLVED': 'Resolved', // 已处理
  },
  // 模板语言（业务字典）
  ecom_cs_language: {
    'en': 'English', // 英语
    'de': 'German', // 德语
    'ja': 'Japanese', // 日语
    'es': 'Spanish', // 西班牙语
    'fr': 'French', // 法语
    'it': 'Italian', // 意大利语
    'zh': 'Chinese', // 中文
  },
  // 售后类型
  ecom_cs_ticket_type: {
    'RETURN_REFUND': 'Return and Refund', // 退货退款
    'REFUND_ONLY': 'Refund Only', // 仅退款
    'RESEND': 'Resend', // 补发
  },
  // 消息发送状态
  ecom_cs_send_status: {
    'SENDING': 'Sending', // 发送中
    'SENT': 'Sent', // 已发送
    'FAILED': 'Failed', // 发送失败
  },
  // 渠道同步类型（追加到已有的 ecom_sync_type 中）
  // ===== 第四轮：刊登与定价（pub） =====
  // 刊登状态
  ecom_publish_status: {
    'DRAFT': 'Draft', // 草稿
    'PENDING': 'Pending', // 待发布
    'PUBLISHING': 'Publishing', // 发布中
    'SUCCESS': 'Published', // 成功
    'FAILED': 'Failed', // 失败
    'OFFLINE': 'Offline', // 已下架
  },
  // 刊登动作
  ecom_publish_action: {
    'SUBMIT': 'Submit', // 提交发布
    'PUBLISH': 'Publish', // 发布
    'CHECK': 'Check Result', // 查询结果
    'OFFLINE': 'Take Offline', // 下架
  },
  // 改价类型
  ecom_price_change_type: {
    'PRICE': 'Price', // 价格
    'STOCK': 'Stock', // 库存
  },
  // 改价来源
  ecom_price_change_source: {
    'MANUAL': 'Manual', // 手工修改
    'BATCH': 'Bulk Change', // 批量修改
    'REPRICER': 'Repricer', // 自动调价
    'PUBLISH': 'Publishing', // 刊登
    'AUTOMATION': 'Automation Rule', // 自动化规则
  },
  // 改价结果
  ecom_price_change_status: {
    'SUCCESS': 'Pushed', // 已推送
    'FAILED': 'Push Failed', // 推送失败
    'LOCAL': 'Local Only', // 仅本地
  },
  // 调整方式
  ecom_price_adjust_mode: {
    'FIXED': 'Fixed Value', // 固定值
    'PERCENT': 'By Percent', // 按百分比
    'AMOUNT': 'By Amount', // 按金额
    'FORMULA': 'By Formula', // 按公式
  },
  // 调价策略
  ecom_reprice_strategy: {
    'MATCH_LOWEST': 'Match Lowest', // 跟随最低价
    'BEAT_LOWEST': 'Beat Lowest', // 低于最低价
    'MATCH_BUYBOX': 'Match Buy Box', // 跟随购物车价
    'TARGET_MARGIN': 'Target Margin', // 按目标利润率
    'BY_STOCK': 'By Stock / Sales', // 按库存 / 销量
  },
  // 底价方式
  ecom_reprice_floor_mode: {
    'FIXED': 'Fixed Floor', // 固定底价
    'COST_MARGIN': 'Cost + Minimum Margin', // 成本 + 最低利润率
  },
  // 调价结果
  ecom_reprice_log_status: {
    'SUGGESTED': 'Suggested', // 建议
    'PUSHED': 'Pushed', // 已推送
    'FAILED': 'Push Failed', // 推送失败
    'LOCAL': 'Local Only', // 仅本地
    'SKIPPED': 'Skipped', // 跳过
    'IGNORED': 'Ignored', // 已忽略
  },
  // 竞品价格来源
  ecom_competitor_source: {
    'API': 'Platform API', // 平台接口
    'MANUAL': 'Manual Entry', // 手工录入
    'IMPORT': 'Import', // 导入
  },
  // 亚马逊报告类型
  ecom_amz_report_type: {
    'FBA_INVENTORY_PLANNING': 'Inventory Planning (Age)', // 库存规划（库龄）
    'FBA_MYI_INVENTORY': 'FBA Inventory', // FBA 库存
    'LEDGER_DETAIL': 'Inventory Ledger Detail', // 库存分类账明细
    'REIMBURSEMENTS': 'Reimbursements', // 赔偿
    'REMOVAL_ORDERS': 'Removal Order Detail', // 移除订单详情
    'ESTIMATED_FEES': 'Estimated FBA Fees', // 预估 FBA 费用
    'SETTLEMENT': 'Settlement', // 结算报告
    'SALES_TRAFFIC': 'Sales and Traffic', // 销售与流量
  },
  // 报告任务状态
  ecom_amz_report_status: {
    'SUBMITTED': 'Submitted', // 已提交
    'PROCESSING': 'Processing', // 生成中
    'DONE': 'Done', // 已完成
    'FAILED': 'Failed', // 失败
    'CANCELLED': 'Cancelled', // 已取消
  },
  // FBA 处理建议
  ecom_fba_advice: {
    'HEALTHY': 'Healthy', // 健康
    'PROMOTE': 'Off-Amazon Promotion', // 站外推广
    'PRICE_DOWN': 'Markdown', // 降价清仓
    'REMOVE': 'Remove / Dispose', // 移除 / 弃置
  },
  // 移除类型
  ecom_fba_removal_type: {
    'RETURN': 'Return', // 退回
    'DISPOSAL': 'Disposal', // 弃置
  },
  // 移除订单状态
  ecom_fba_removal_status: {
    'DRAFT': 'Draft', // 草稿
    'SUBMITTED': 'Submitted', // 已提交
    'PROCESSING': 'Processing', // 处理中
    'COMPLETED': 'Completed by Amazon', // 亚马逊已完成
    'RECEIVED': 'Received', // 已收货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // FBA 库存状态
  ecom_fba_disposition: {
    'SELLABLE': 'Sellable', // 可售
    'UNSELLABLE': 'Unsellable', // 不可售
  },
  // 索赔类型
  ecom_fba_claim_type: {
    'LOST': 'Lost in Warehouse', // 仓库丢失
    'DAMAGED': 'Damaged in Warehouse', // 仓库损坏
    'INBOUND_SHORTAGE': 'Inbound Shortage', // 入库短少
    'RETURN_NOT_RECEIVED': 'Return Not Received', // 退货未退回
    'FEE_OVERCHARGE': 'Fulfillment Fee Overcharge', // 多收配送费
    'OTHER': 'Other', // 其他
  },
  // 索赔状态
  ecom_fba_claim_status: {
    'PENDING': 'To Submit', // 待提交
    'SUBMITTED': 'Submitted', // 已提交
    'PAID': 'Reimbursed', // 已赔付
    'REJECTED': 'Rejected', // 已驳回
    'IGNORED': 'Ignored', // 已忽略
  },
  // FBA 尺寸类别
  ecom_fba_size_category: {
    'STANDARD': 'Standard-size', // 标准件
    'OVERSIZE': 'Oversize', // 大件
  },
  // FBA 仓储费类型
  ecom_fba_storage_fee_type: {
    'MONTHLY': 'Monthly Storage Fee', // 月度仓储费
    'AGED': 'Aged Inventory Surcharge', // 超龄附加费
  },
  // ===== 第四轮：订单增强（ord） =====
  // 订单类型
  ecom_order_type: {
    'PLATFORM': 'Platform Order', // 平台订单
    'MANUAL': 'Manual Order', // 手工订单
    'RESEND': 'Resend', // 补发单
  },
  // 物流轨迹状态
  ecom_track_status: {
    'NOT_FOUND': 'No Tracking', // 暂无轨迹
    'PICKED_UP': 'Picked Up', // 已揽收
    'IN_TRANSIT': 'In Transit', // 运输中
    'PICKUP': 'Out for Delivery / Pickup', // 到达待取
    'DELIVERED': 'Delivered', // 已签收
    'EXCEPTION': 'Exception', // 异常
    'RETURNED': 'Returned', // 退回
  },
  // 物流轨迹预警
  ecom_track_alert: {
    'NO_SCAN': 'No First Scan', // 超时未上网
    'TRANSIT_TIMEOUT': 'Transit Timeout', // 运输超时
    'EXCEPTION': 'Tracking Exception', // 轨迹异常
  },
  // 黑名单匹配方式
  ecom_blacklist_type: {
    'BUYER': 'Buyer ID', // 买家 ID
    'EMAIL': 'Email', // 邮箱
    'ADDRESS': 'Address', // 地址
    'PHONE': 'Phone', // 电话
  },
  // 店铺岗位（业务字典）
  ecom_store_member_role: {
    'OPERATOR': 'Operator', // 运营
    'CS': 'Customer Service', // 客服
    'ASSISTANT': 'Assistant', // 助理
  },
  // 监控类型
  ecom_monitor_type: {
    'OWN': 'Own Product', // 自己的商品
    'COMPETITOR': 'Competitor', // 竞品
  },
  // 快照来源
  ecom_monitor_source: {
    'API': 'API', // 接口
    'MANUAL': 'Manual', // 手工
    'IMPORT': 'Import', // 导入
  },
  // 监控预警类型
  ecom_monitor_alert_type: {
    'RANK_DROP': 'Rank Drop', // 排名大跌
    'RATING_DROP': 'Rating Drop', // 评分下降
    'NEW_SELLER': 'New Hijacker', // 新增跟卖
    'TITLE_CHANGED': 'Title Changed', // 标题被改
    'IMAGE_CHANGED': 'Image Changed', // 主图被改
    'BULLETS_CHANGED': 'Bullets Changed', // 五点被改
    'DELISTED': 'Delisted', // 被下架
  },
  // 预警处理状态
  ecom_monitor_alert_status: {
    'NEW': 'Open', // 未处理
    'HANDLED': 'Handled', // 已处理
    'IGNORED': 'Ignored', // 已忽略
  },
  // 促销类型（业务字典）
  ecom_promo_type: {
    'COUPON': 'Coupon', // 优惠券
    'LIGHTNING_DEAL': 'Lightning Deal', // 秒杀 / Lightning Deal
    'PRIME_DISCOUNT': 'Prime Exclusive Discount', // Prime 专享折扣
    'SHOPEE_DISCOUNT': 'Shopee Discount', // 虾皮折扣活动
    'TIKTOK_FLASH_SALE': 'TikTok Flash Sale', // TikTok 闪购
    'FULL_REDUCTION': 'Spend & Save', // 店铺满减
    'PRICE_DISCOUNT': 'Price Markdown', // 直降
    'OTHER': 'Other', // 其他
  },
  // 促销状态
  ecom_promo_status: {
    'DRAFT': 'Draft', // 草稿
    'ACTIVE': 'Active', // 已生效
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 促销阶段
  ecom_promo_phase: {
    'NOT_STARTED': 'Upcoming', // 未开始
    'ONGOING': 'Ongoing', // 进行中
    'ENDED': 'Ended', // 已结束
  },
  // 促销推送状态
  ecom_promo_push_status: {
    'NONE': 'Not Pushed', // 未推送
    'PUSHED': 'Pushed', // 已推送
    'FAILED': 'Push Failed', // 推送失败
  },
  // 目标对象
  ecom_ops_target_type: {
    'STORE': 'Store', // 店铺
    'USER': 'Operator', // 运营人员
  },
  // 开发状态
  ecom_dev_status: {
    'PENDING_RESEARCH': 'Pending Research', // 待调研
    'RESEARCHING': 'Researching', // 调研中
    'SAMPLING': 'Sampling', // 打样中
    'PENDING_APPROVAL': 'Pending Approval', // 待审批
    'APPROVED': 'Approved', // 已通过
    'REJECTED': 'Rejected', // 已驳回
    'ABANDONED': 'Abandoned', // 已放弃
  },
  // 样品结论
  ecom_dev_sample_result: {
    'PENDING': 'Pending', // 待评估
    'PASSED': 'Passed', // 合格
    'FAILED': 'Failed', // 不合格
  },
  // 1688 订单状态
  ecom_1688_order_status: {
    'WAIT_BUYER_PAY': 'Awaiting Payment', // 待付款
    'WAIT_SELLER_SEND': 'Awaiting Shipment', // 待发货
    'WAIT_BUYER_RECEIVE': 'In Transit', // 待收货
    'CONFIRM_GOODS': 'Received', // 已收货
    'SUCCESS': 'Completed', // 交易成功
    'CANCEL': 'Cancelled', // 已取消
    'TERMINATED': 'Terminated', // 交易终止
  },
  // 产品来源
  ecom_dev_source: {
    'ALI1688': '1688 Sourcing', // 1688 选品
    'BESTSELLER': 'Marketplace Best Sellers', // 平台热卖
    'FACTORY': 'Trade Show / Factory', // 展会 / 工厂
    'DESIGN': 'Own Design', // 自主设计
    'OTHER': 'Other', // 其他
  },
  // 海外仓服务商
  ecom_owh_provider: {
    'GOODCANG': 'Goodcang', // 谷仓
    'WINIT': 'WINIT', // 万邑通
    'FOURPX_FB4': '4PX Overseas Warehouse', // 递四方海外仓
  },
  // 海外仓入库单状态
  ecom_owh_inbound_status: {
    'DRAFT': 'Draft', // 草稿
    'PUSHED': 'Pushed', // 已推送
    'RECEIVING': 'Receiving', // 收货中
    'RECEIVED': 'Received', // 已收货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 海外仓出库单状态
  ecom_owh_outbound_status: {
    'PUSHING': 'Pushing', // 推送中
    'FAILED': 'Push Failed', // 推送失败
    'PUSHED': 'Pushed', // 已推送
    'INTERCEPTING': 'Intercepting', // 截单中
    'OUTBOUND': 'Shipped by Warehouse', // 已出库
    'SHIPPED': 'Shipped', // 已发货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 海外仓费用类型
  ecom_owh_fee_type: {
    'STORAGE': 'Storage', // 仓租
    'OPERATION': 'Handling', // 操作费
    'FREIGHT': 'Last-mile Freight', // 尾程运费
    'INBOUND': 'Inbound', // 入库费
    'OTHER': 'Other', // 其他
  },
  // 海外仓入库来源
  ecom_owh_inbound_source: {
    'INBOUND': 'Shipment', // 头程货件
    'TRANSFER': 'Transfer', // 调拨单
  },
  // 海外仓费用入账状态
  ecom_owh_fee_status: {
    'PENDING': 'Pending', // 待入账
    'POSTED': 'Posted', // 已入账
    'UNALLOCATED': 'Unallocated', // 无法归属
  },
  // 海外仓退件单状态
  ecom_owh_return_status: {
    'DRAFT': 'Draft', // 草稿
    'PUSHED': 'Pushed', // 已推送
    'RECEIVED': 'Received', // 已收货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 海外仓调拨单状态
  ecom_owh_transfer_status: {
    'DRAFT': 'Draft', // 草稿
    'OUT_PUSHED': 'Source Processing', // 调出仓处理中
    'IN_TRANSIT': 'In Transit', // 在途
    'RECEIVED': 'Received', // 已收货
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 海外仓收货差异状态
  ecom_owh_diff_status: {
    'PENDING': 'Pending', // 待处理
    'LOSS': 'Loss Confirmed', // 确认损耗
    'FOUND': 'Found', // 找回补收
    'ACCEPTED': 'Overage Accepted', // 确认溢收
  },
  // 海外仓收货差异来源
  ecom_owh_diff_source: {
    'INBOUND': 'Inbound', // 入库单
    'RETURN': 'Return', // 退件单
    'TRANSFER': 'Transfer', // 调拨单
  },
  // 日报来源
  ecom_ops_report_source: {
    'SCHEDULE': 'Scheduled', // 定时
    'MANUAL': 'Manual', // 手动
  },
  // 日报 AI 状态
  ecom_ops_report_ai_status: {
    'NONE': 'Not Generated', // 未生成
    'SUCCESS': 'Generated', // 已生成
    'FAILED': 'Failed', // 失败
  },
  // 推送渠道
  ecom_ops_push_channel: {
    'SITE': 'In-app Message', // 站内消息
    'DINGTALK': 'DingTalk', // 钉钉
    'WECOM': 'WeCom', // 企业微信
    'FEISHU': 'Feishu', // 飞书
  },
  // 违禁词类型（业务字典）
  ecom_banned_word_type: {
    'PROHIBITED': 'Prohibited', // 禁用词
    'TRADEMARK': 'Trademark', // 侵权品牌词
    'EXAGGERATION': 'Exaggeration', // 夸大宣传词
    'MEDICAL': 'Medical Claim', // 医疗功效词
  },
  // 违禁词处理方式
  ecom_banned_word_level: {
    'BLOCK': 'Block Publishing', // 阻止发布
    'WARN': 'Warn Only', // 只提醒
  },
  // 违禁词匹配方式
  ecom_banned_word_match: {
    'WORD': 'Whole Word', // 整词
    'CONTAINS': 'Contains', // 包含
  },
  // 异常 SKU 类型
  ecom_ops_abnormal_type: {
    'SALES_DROP': 'Sales Drop', // 销量骤降
    'PROFIT_DROP': 'Profit Drop', // 利润下滑
    'RETURN_RATE_UP': 'Return Rate Up', // 退货率升高
  },
  // 广告异常类型
  ecom_ops_ad_alert_type: {
    'OVER_BUDGET': 'Over Budget', // 超预算
    'ACOS_HIGH': 'High ACOS', // ACOS 偏高
    'NO_ORDER': 'Spend w/o Orders', // 花费无转化
  },

  // 自动化触发器
  ecom_auto_trigger: {
    'ORDER_NEW': 'New Order', // 新订单
    'ORDER_EXCEPTION': 'Order Exception', // 订单异常
    'ORDER_LOSS': 'Order Estimated Loss', // 订单预估亏损
    'STOCKOUT_RISK': 'Stock-out Risk', // 断货风险
    'STOCK_LOW': 'Below Safety Stock', // 低于安全库存
    'REVIEW_NEGATIVE': 'New Negative Review', // 新差评
    'MESSAGE_TIMEOUT': 'Buyer Message Overdue', // 买家消息超时未回复
    'LISTING_HIJACKED': 'Listing Hijacked', // 商品被跟卖
    'LISTING_RANK_DROP': 'Rank Dropped', // 排名大跌
    'LISTING_DELISTED': 'Listing Delisted', // 商品被下架
    'STORE_AUTH_INVALID': 'Store Auth Invalid', // 店铺授权失效
    'SYNC_FAILED': 'Channel Sync Failed', // 渠道同步失败
    'INBOUND_RECEIVED': 'Inbound Received', // 头程货件签收
    'INBOUND_OVERDUE': 'Inbound Overdue', // 头程货件超期
    'AD_ACOS_HIGH': 'Ad ACOS Too High', // 广告 ACOS 过高
    'AD_BUDGET_EXHAUSTED': 'Ad Budget Exhausted', // 广告预算耗尽
    'FBA_CLAIM_DEADLINE': 'FBA Claim Deadline Near', // FBA 索赔临近截止
    'RETURN_RATE_HIGH': 'High Return Rate', // 退货率异常
    'COMPETITOR_PRICE_LOWER': 'Undercut by Competitor', // 价格被竞品低于
  },
  // 自动化动作
  ecom_auto_action: {
    'NOTIFY': 'Send Notification', // 发送通知
    'IM_ROBOT': 'Group Bot', // 群机器人
    'WEBHOOK': 'Webhook', // Webhook
    'TODO': 'Create To-do', // 创建待办
    'ORDER_HOLD': 'Hold Order', // 挂起订单
    'ORDER_TAG': 'Tag Order', // 订单打标签
    'ORDER_ASSIGN': 'Assign Warehouse / Carrier', // 指定仓库 / 物流
    'LISTING_REPRICE': 'Reprice Listing', // 在线商品调价
    'PURCHASE_PLAN': 'Create Purchase Plan', // 生成采购计划
    'CS_TICKET': 'Create After-sales Ticket', // 建售后工单
    'AD_PAUSE': 'Pause Campaign', // 暂停广告活动
    'AD_ADJUST': 'Adjust Bid / Budget', // 调整竞价 / 预算
  },
  // 自动化执行结果
  ecom_auto_result: {
    'RUNNING': 'Running', // 执行中
    'SUCCESS': 'Success', // 成功
    'PARTIAL': 'Partial', // 部分成功
    'FAILED': 'Failed', // 失败
    'NOT_MATCHED': 'Not Matched', // 条件不满足
    'DEBOUNCED': 'Debounced', // 防抖跳过
    'LIMITED': 'Limit Reached', // 达到上限
  },
  // 自动化动作结果
  ecom_auto_action_status: {
    'SUCCESS': 'Success', // 成功
    'FAILED': 'Failed', // 失败
    'SKIPPED': 'Skipped', // 跳过
    'SUGGESTED': 'Suggested', // 仅建议
  },
  // 自动化待办状态
  ecom_auto_todo_status: {
    'OPEN': 'Open', // 待处理
    'DONE': 'Done', // 已完成
  },
  // 自动化触发器分类
  ecom_auto_category: {
    'ORDER': 'Orders', // 订单
    'STOCK': 'Stock', // 库存与补货
    'CS': 'Customer Service', // 客服与评价
    'LISTING': 'Listing Monitor', // 商品监控
    'STORE': 'Stores & Channels', // 店铺与渠道
    'LOGISTICS': 'First-leg Logistics', // 头程物流
    'ADS': 'Ads', // 广告
    'FBA': 'FBA', // FBA
    'PRICE': 'Price', // 价格
  },
  // FBA 入库计划状态
  ecom_fba_plan_status: {
    'DRAFT': 'Draft', // 草稿
    'CREATED': 'Plan Created', // 已建计划
    'PACKING': 'To Pack', // 待装箱
    'PACKED': 'Packed', // 已装箱
    'PLACED': 'Placement Confirmed', // 已分仓
    'TRANSPORTED': 'Transport Confirmed', // 已确认运输
    'DONE': 'Done', // 已完成
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 备货 / 贴标负责方
  ecom_fba_owner: {
    'SELLER': 'Seller', // 卖家
    'AMAZON': 'Amazon', // 亚马逊
    'NONE': 'Not Required', // 不需要
  },
  // FBA 入库操作
  ecom_fba_plan_op: {
    'SET_PREP': 'Set Prep Category', // 设置备货分类
    'CREATE_PLAN': 'Create Plan', // 创建计划
    'GENERATE_PACKING': 'Generate Packing Options', // 生成装箱方案
    'CONFIRM_PACKING': 'Confirm Packing Option', // 确认装箱方案
    'SET_PACKING': 'Submit Box Contents', // 提交装箱
    'GENERATE_PLACEMENT': 'Generate Placement Options', // 生成分仓方案
    'CONFIRM_PLACEMENT': 'Confirm Placement', // 确认分仓
    'GENERATE_TRANSPORT': 'Generate Transport Options', // 生成运输方案
    'GENERATE_WINDOW': 'Get Delivery Windows', // 查询送仓时间窗
    'CONFIRM_WINDOW': 'Confirm Delivery Window', // 确认送仓时间窗
    'CONFIRM_TRANSPORT': 'Confirm Transport', // 确认运输
    'UPDATE_TRACKING': 'Send Tracking Numbers', // 回传运单号
    'CANCEL_PLAN': 'Cancel Plan', // 取消计划
  },
  // FBA 入库操作状态
  ecom_fba_plan_op_status: {
    'SUBMITTING': 'Submitting', // 提交中
    'IN_PROGRESS': 'Processing at Amazon', // 亚马逊处理中
    'SUCCESS': 'Success', // 成功
    'FAILED': 'Failed', // 失败
    'UNKNOWN': 'Result Unknown', // 结果未知
  },
  // 亚马逊货件状态
  ecom_fba_shipment_status: {
    'UNCONFIRMED': 'Unconfirmed', // 未确认
    'WORKING': 'Working', // 处理中
    'READY_TO_SHIP': 'Ready to Ship', // 待发货
    'SHIPPED': 'Shipped', // 已发货
    'IN_TRANSIT': 'In Transit', // 运输中
    'DELIVERED': 'Delivered', // 已送达
    'CHECKED_IN': 'Checked In', // 已登记
    'RECEIVING': 'Receiving', // 接收中
    'CLOSED': 'Closed', // 已完成
    'MIXED': 'Mixed', // 多种状态
    'CANCELLED': 'Cancelled', // 已取消
    'DELETED': 'Deleted', // 已删除
    'ABANDONED': 'Abandoned', // 已放弃
  },
  // FBA 运输方式
  ecom_fba_shipping_mode: {
    'GROUND_SMALL_PARCEL': 'Ground Small Parcel', // 陆运小包裹
    'FREIGHT_LTL': 'LTL Freight', // 零担
    'FREIGHT_FTL_PALLET': 'FTL (Palletized)', // 整车（托盘）
    'FREIGHT_FTL_NONPALLET': 'FTL (Non-palletized)', // 整车（非托盘）
    'OCEAN_LCL': 'Ocean LCL', // 海运拼箱
    'OCEAN_FCL': 'Ocean FCL', // 海运整箱
    'AIR_SMALL_PARCEL': 'Air Small Parcel', // 空运小包裹
    'AIR_SMALL_PARCEL_EXPRESS': 'Air Express', // 空运快递
  },
  // FBA 承运方案
  ecom_fba_shipping_solution: {
    'USE_YOUR_OWN_CARRIER': 'Own Carrier', // 自选承运商
    'AMAZON_PARTNERED_CARRIER': 'Amazon-Partnered Carrier', // 亚马逊合作承运商
  },
  // FBA 备货分类
  ecom_fba_prep_category: {
    'NONE': 'No Prep Needed', // 不需要备货
    'ADULT': 'Adult', // 成人用品
    'BABY': 'Baby', // 母婴用品
    'FC_PROVIDED': 'FC Provided', // 亚马逊提供
    'FRAGILE': 'Fragile', // 易碎品
    'GRANULAR': 'Granular', // 颗粒 / 粉末
    'HANGER': 'Hanger', // 挂装
    'LIQUID': 'Liquid', // 液体
    'PERFORATED': 'Perforated', // 有孔包装
    'SET': 'Set', // 套装
    'SHARP': 'Sharp', // 尖锐物品
    'SMALL': 'Small', // 小件
    'TEXTILE': 'Textile', // 纺织品
    'UNKNOWN': 'Uncategorized', // 未分类
  },
  // FBA 备货方式
  ecom_fba_prep_type: {
    'ITEM_NO_PREP': 'No Prep', // 无需处理
    'ITEM_LABELING': 'Labeling', // 贴标签
    'ITEM_POLYBAGGING': 'Polybagging', // 装塑料袋
    'ITEM_BUBBLEWRAP': 'Bubble Wrap', // 气泡膜包装
    'ITEM_TAPING': 'Taping', // 胶带封装
    'ITEM_BLACK_SHRINKWRAP': 'Black Shrink Wrap', // 黑色收缩膜
    'ITEM_BOXING': 'Boxing', // 装盒
    'ITEM_HANG_GARMENT': 'Hang Garment', // 服装挂装
    'ITEM_RMOVHANG': 'Remove Hanger', // 去除衣架
    'ITEM_CAP_SEALING': 'Cap Sealing', // 瓶盖密封
    'ITEM_DEBUNDLE': 'Debundle', // 拆分组合
    'ITEM_SETCREAT': 'Set Creation', // 组成套装
    'ITEM_SETSTK': 'Set Sticker', // 贴套装标签
    'ITEM_SUFFOSTK': 'Suffocation Sticker', // 贴窒息警告标签
    'ITEM_SIOC': 'Ships in Own Container', // 原包装发货
    'ITEM_BLANKSTK': 'Blank Sticker', // 贴空白标签
  },
  // FBA 入库计划来源
  ecom_fba_plan_source: {
    'MANUAL': 'Manual', // 手工新建
    'SHIPMENT_PLAN': 'Shipment Plan', // 发货计划
    'INBOUND': 'First-leg Shipment', // 头程货件
  },
  // 报关单据状态
  ecom_customs_status: {
    'DRAFT': 'Draft', // 草稿
    'DECLARED': 'Declared', // 已申报
    'RELEASED': 'Released', // 已放行
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 报关品牌类型
  ecom_customs_brand_type: {
    'NONE': 'No Brand', // 无品牌
    'DOMESTIC_OWN': 'Own Domestic Brand', // 境内自主品牌
    'DOMESTIC_ACQUIRED': 'Acquired Domestic Brand', // 境内收购品牌
    'OVERSEAS_OEM': 'Overseas Brand (OEM)', // 境外品牌（贴牌生产）
    'OVERSEAS_OTHER': 'Overseas Brand (Other)', // 境外品牌（其他）
  },
  // 出口享惠情况
  ecom_export_preference: {
    'NO': 'No Preference', // 不享惠
    'YES': 'Preference Applied', // 享惠
    'UNCERTAIN': 'Uncertain', // 不能确定
    'NOT_APPLICABLE': 'Not Applicable', // 不适用
  },
  // 贸易方式
  ecom_trade_mode: {
    '0110': 'General Trade 0110', // 一般贸易 0110
    '9710': 'Cross-border B2B 9710', // 跨境电商 B2B 直接出口 9710
    '9810': 'Overseas Warehouse 9810', // 跨境电商出口海外仓 9810
    '9610': 'Cross-border Retail 9610', // 跨境贸易电子商务 9610
    '1039': 'Market Procurement 1039', // 市场采购 1039
  },
  // 成交方式
  ecom_deal_term: {
    'FOB': 'FOB', // FOB
    'CIF': 'CIF', // CIF
    'CFR': 'C&F', // C&F
    'EXW': 'EXW', // EXW
  },
  // 货物性质
  ecom_cargo_nature: {
    'GENERAL': 'General Cargo', // 普货
    'BATTERY': 'With Battery', // 带电
    'MAGNETIC': 'Magnetic', // 带磁
    'LIQUID': 'Liquid / Powder / Paste', // 液体 / 粉末 / 膏体
    'SENSITIVE': 'Sensitive', // 敏感货
  },
  // 头程询价状态
  ecom_freight_rfq_status: {
    'DRAFT': 'Draft', // 草稿
    'INQUIRING': 'Inquiring', // 询价中
    'AWARDED': 'Awarded', // 已选定
    'CANCELLED': 'Cancelled', // 已取消
  },
  // 物流商报价状态
  ecom_freight_rfq_supplier_status: {
    'PENDING': 'Not Sent', // 未发出
    'INVITED': 'Awaiting Quote', // 待报价
    'QUOTED': 'Quoted', // 已报价
  },
  // 头程计费方式
  ecom_freight_charge_mode: {
    'PER_KG': 'Per kg (Gross)', // 按毛重 kg
    'PER_VOLUME_KG': 'Volumetric (Greater of Gross)', // 按体积重（与毛重取大）
    'PER_SHIPMENT': 'Per Shipment', // 整票
  },
  // 报价来源
  ecom_freight_quote_source: {
    'PORTAL': 'Forwarder', // 物流商填写
    'INTERNAL': 'Entered Internally', // 内部代录
  },
  // 亚马逊通知类型
  ecom_amz_notification_type: {
    'ORDER_CHANGE': 'Order Changed', // 订单变化
    'ANY_OFFER_CHANGED': 'Offer Changed', // 报价变化
    'REPORT_PROCESSING_FINISHED': 'Report Finished', // 报告完成
    'FBA_INVENTORY_AVAILABILITY_CHANGES': 'FBA Inventory Changed', // FBA 库存变化
    'LISTINGS_ITEM_STATUS_CHANGE': 'Listing Status Changed', // 商品状态变化
    'FULFILLMENT_ORDER_STATUS': 'Fulfillment Status Changed', // 配送状态变化
    'FEED_PROCESSING_FINISHED': 'Feed Processed', // 文件处理完成
  },
  // 通知处理状态
  ecom_amz_notification_status: {
    'PENDING': 'Pending', // 待处理
    'DONE': 'Done', // 已处理
    'IGNORED': 'Ignored', // 已忽略
    'FAILED': 'Failed', // 失败
  },
  // 多渠道配送状态
  ecom_mcf_status: {
    'SUBMITTING': 'Submitting', // 提交中
    'SUBMITTED': 'Submitted', // 已提交
    'OUTBOUND': 'Shipped by Amazon', // 亚马逊已发货
    'SHIPPED': 'Shipped', // 已发货
    'EXCEPTION': 'Needs Attention', // 需人工处理
    'CANCELLED': 'Cancelled', // 已取消
    'FAILED': 'Failed', // 失败
  },
  // 多渠道配送时效
  ecom_mcf_speed: {
    'STANDARD': 'Standard', // 标准
    'EXPEDITED': 'Expedited', // 加急
    'PRIORITY': 'Priority', // 优先
  },
  // VAT 发票类型
  ecom_vat_invoice_type: {
    'INVOICE': 'Invoice', // 发票
    'CREDIT_NOTE': 'Credit Note', // 贷项发票
  },
  // VAT 发票上传状态
  ecom_vat_upload_status: {
    'NONE': 'Not Uploaded', // 未上传
    'PENDING': 'Queued', // 待上传
    'SUBMITTED': 'Processing', // 处理中
    'DONE': 'Uploaded', // 已上传
    'FAILED': 'Failed', // 失败
  },
  // 透明码状态
  ecom_transparency_code_status: {
    'AVAILABLE': 'Available', // 可用
    'USED': 'Used', // 已使用
    'VOID': 'Void', // 已作废
  },
  // 透明码批次类型
  ecom_transparency_batch_type: {
    'IMPORT': 'Import', // 导入
    'PRINT': 'Print', // 打印
  },
  // A+ 页面状态
  ecom_aplus_status: {
    'LOCAL': 'Local Draft', // 本地草稿
    'DRAFT': 'Amazon Draft', // 亚马逊草稿
    'SUBMITTED': 'In Review', // 审核中
    'APPROVED': 'Published', // 已发布
    'REJECTED': 'Rejected', // 未通过
    'REMOVED': 'Removed on Amazon', // 亚马逊已删除
  },
}
