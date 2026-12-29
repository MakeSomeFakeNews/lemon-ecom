# 升级说明

## 升级步骤

1. **备份数据库**。升级会修改表结构，MySQL 的表结构变更不能回滚。
2. 更新代码或镜像，重启后端。启动时自动执行 `db/upgrade` 中还没有执行过的脚本，执行记录在表 `sys_schema_upgrade`。
3. 查看启动日志确认升级完成。某个脚本失败时后端不会启动，按日志处理后重新启动会接着执行；升级中途被中断的，直接重新启动即可，已完成的表、列、索引变更自动跳过。
4. 重新登录，检查新菜单和下面的事项。

> **不要对已有的库重新执行 `sql/init.sql`**，它会删除并重建全部表，只用于新建的库。

多个实例同时启动时会自动排队，只有一个实例执行升级。数据库账号要有建表、改表权限；没有时设置 `LEMON_UPGRADE_ENABLED=false`，由管理员手工执行脚本并在 `sys_schema_upgrade` 中登记文件名。

## 本次升级需要处理的事项

### 必须检查

| 事项 | 说明 |
| --- | --- |
| 速卖通店铺 | 旧网关已下线，改为网页授权。在开放平台登记回调地址，原令牌过期后在店铺上重新「授权」 |
| 万邑通账号 | 补填 Client ID、Client Secret 和应用 Code，重新拉取物流产品并设置默认产品 |
| Shopee 多规格商品 | 规格没有填 SKU 的商品，以前全部规格用同一个 SKU，现在按「商品 ID:规格 ID」区分，要重新映射本地物料 |
| Shopee、TikTok Shop 平台物流 | 店铺授权中填写发货方式，或先在卖家后台安排发货，否则回传发货会报错（以前会显示成功） |
| 沃尔玛非美国站店铺 | 不再支持，会直接提示。加拿大、墨西哥、智利使用另一套接口 |
| Temu 店铺 | 以前同步的金额字段和单位有误，升级前的订单金额要与平台核对 |

### 行为变化

| 事项 | 说明 |
| --- | --- |
| 订单同步 | 单张订单写入失败不再影响其他订单，失败的自动重试；订单多时分几次拉完。未处理的订单会按平台更新件数、金额、配送方式并补充收件信息 |
| 买家申请取消、平台修改订单 | 未发货的订单自动挂起或更新，已生成包裹的提示人工处理 |
| 回传库存 | 可售数会扣除未发货的包裹和待处理的订单，并合计共用同一仓库的全部店铺，回传的数量可能比以前少 |
| 头程成本 | 平台配送订单按先进先出的货件批次取头程成本，不再统一取最近一次货件；头程费用可按数量、重量、体积、货值分摊 |
| 补货建议 | 多个在线商品共用平台仓时按销量分摊库存，建议补货量可能比以前多 |
| 平台结算 | 预留金默认记其他应收款、代收代缴税默认记其他应付款，不再进销售费用；在「凭证科目设置 → 电商平台费用」中单独设置过的不受影响。同一订单分几期结算时费用累计 |
| 统计归日 | 利润、销量统计按店铺时区归日。已有订单沿用原来的日期，**修改店铺时区后**按新时区重算 |
| 店铺权限 | 对修改、删除同样生效，没有授权的店铺数据不能再通过编号操作 |
| 扫码 | 物料编码、条码、包装条码不能互相重复；已有的重复数据扫码时会报错，请修正后再扫 |
| 采购退货 | 入库时修改过订单优惠的，按实际入库净额退货（以前按订单价），填写时显示的退货金额与保存后一致。历史入库在升级时回填；外币订单一张入库单含多个订单行的无法精确还原，仍按订单价退货，需人工核对（见下面的核对语句 1）。退货数量超过可退数量时在填写时就提示 |
| 出入库草稿 | 外币订单的草稿合计改为按订单汇率折算的本位币，以前保存的在升级时折算 |
| 防止重复发货 | 同一包裹在海外仓出库和亚马逊多渠道配送之间互斥；有推送失败的海外仓出库单时，先取消才能改用多渠道配送。推送请求已发出但结果没有确认的，包裹不能取消、改仓、拆分、合并，要先重推或取消出库单，由系统向服务商核实。**升级前推送失败、推送中的出库单都按未确认处理**。推送超时后服务商才返回受理的登记为「待核对」，处理后才能继续操作包裹 |
| 海外仓出库 | 同一 SKU 汇总后不是整件的不能推送，以前会逐行进位、可能多发 |
| 批量改价 / 改库存 | 修改任何设置后要重新预览；结果与预览不一致的不推送 |
| 银行对账 | 已勾对的凭证不能修改、删除，先取消勾对；余额调节表把跨期勾对的列为未达账项 |
| 期末调汇、账龄、未开票 | 按截止日期重算，查询历史日期的结果可能与以前不同；调汇凭证与冲回凭证成对删除，每个期间只能有一对。外币尾款折算后本位币为 0 的收付款无需凭证 |
| 回款对账 | 差额凭证不能在凭证管理中单独删除，要撤销到账；同一流水号只能归属一笔到账，手工登记重复的流水号会被拒绝 |
| 已结账期间 | 折算后本位币为 0、没有凭证的预收预付，所在期间结账后也不能删除 |
| 固定资产 | 已处置的资产要先删除处置凭证才能删除 |
| 平台更换商品 | 平台没有返回金额时沿用原金额；商品或件数变了而没有金额的订单自动挂起，核对金额后再取消挂起 |
| 海外仓库存调整 | 确认之后差异又变了的不调整，要重新核对。接口 `/ecom/owh/stock/adjust` 的参数由 `ids` 改为 `lines`（每行的仓库、物料和差异） |
| 更换供应商、客户 | 自动带出的单价清空后重新取价，没有新价格的要重新填写；手工改过的保留 |

### 可选设置

| 设置 | 说明 |
| --- | --- |
| 平台配送订单自动出库 | 已有店铺默认关闭，在店铺上开启后每 30 分钟处理一次。开启前先确认平台仓库存准确 |
| 平台授权密钥 `LEMON_CREDENTIAL_KEY` | 建议单独设置。设置后已保存的授权仍能使用；之后更换密钥时，把原来的密钥填在 `LEMON_CREDENTIAL_OLD_KEYS` |
| 定时任务线程数 `LEMON_JOB_POOL_SIZE` | 默认 6，店铺多时可以调大 |
| FBA 报告每日同步 | 从未执行过的会自动启用，只处理有授权的亚马逊店铺，不需要时在「定时任务」中停用 |

### 不会自动修正的历史数据

- 已经出库的订单中，因为同步问题金额为 0 或金额有误的
- 已经计入销售费用的预留金、代收代缴税凭证
- 已出库订单的头程成本
- 以前并发操作造成的重复冲销、重复扣减已开票金额，以及同一订单的多张 VAT 发票，需要人工核对
- 重复的回款流水号只由最早的一条占用；同一期间有多对调汇凭证的只登记最早的一对，其余要人工核对后逐张删除

升级后可以用下面的语句查出需要人工核对的数据：

```sql
-- 1. 采购入库改过优惠、升级时无法精确还原差额的订单行（多为外币订单，一张入库单含多个订单行）
--    missing_adjust 为按入库单本位币金额反算的应补差额（订单币种，有折算尾差）；receipt_docs 为相关的入库单
SELECT o.tenant_id, o.order_no, o.currency, i.id AS order_item_id, i.receipt_adjust,
       ROUND(x.received - (i.done_amount - i.close_adjust + i.receipt_adjust), 2) AS missing_adjust, x.receipt_docs
FROM scm_order_item i
JOIN scm_order o ON o.id = i.order_id
JOIN (SELECT di.order_item_id, COUNT(*) AS line_count, MIN(d.exchange_rate) AS min_rate,
             SUM(CASE WHEN d.kind = 'PURCHASE_IN' THEN di.amount ELSE -di.amount END / d.exchange_rate) AS received,
             MAX(CASE WHEN d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0 THEN 1 ELSE 0 END) AS adjusted,
             GROUP_CONCAT(DISTINCT CASE WHEN d.kind = 'PURCHASE_IN' THEN CONCAT(d.doc_no, '(ID ', d.id, ')') END) AS receipt_docs
      FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id
      WHERE d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)
      GROUP BY di.order_item_id) x ON x.order_item_id = i.id
WHERE x.adjusted = 1
  AND ABS(x.received - (i.done_amount - i.close_adjust + i.receipt_adjust)) > 0.01 * x.line_count / LEAST(x.min_rate, 1)
ORDER BY o.tenant_id, o.order_no, i.id;

-- 2. 重复的回款流水号（忽略首尾空格）；occupied = 1 的一条占用该流水号，其余需核对后删除或撤销
SELECT p.tenant_id, r.ref, p.id AS payout_id, p.store_id, p.payout_date, p.amount, p.pay_currency, p.status,
       CASE WHEN p.ref_key IS NULL THEN 0 ELSE 1 END AS occupied
FROM ecom_payout p
JOIN (SELECT tenant_id, TRIM(bank_ref) AS ref FROM ecom_payout WHERE TRIM(bank_ref) <> ''
      GROUP BY tenant_id, TRIM(bank_ref) HAVING COUNT(*) > 1) r ON r.tenant_id = p.tenant_id AND r.ref = TRIM(p.bank_ref)
ORDER BY p.tenant_id, r.ref, p.id;

-- 3. 同一期间的多张调汇凭证（不含电商回款的差额凭证）；registered = 1 的为已登记的一对，其余需核对后逐张删除
SELECT v.tenant_id, v.source_no, v.id AS voucher_id, v.voucher_no, v.voucher_date, v.summary, v.status,
       CASE WHEN EXISTS (SELECT 1 FROM fin_fx_revaluation r WHERE r.tenant_id = v.tenant_id AND v.id IN (r.voucher_id, r.reverse_voucher_id))
            THEN 1 ELSE 0 END AS registered
FROM fin_voucher v
JOIN (SELECT f.tenant_id, f.source_no FROM fin_voucher f
      WHERE f.source_type = 'FX' AND f.source_no REGEXP '^FX-[0-9]{6}(-R)?$'
        AND NOT EXISTS (SELECT 1 FROM ecom_payout p WHERE p.voucher_id = f.id)
      GROUP BY f.tenant_id, f.source_no HAVING COUNT(*) > 1) g ON g.tenant_id = v.tenant_id AND g.source_no = v.source_no
WHERE v.source_type = 'FX' AND NOT EXISTS (SELECT 1 FROM ecom_payout p WHERE p.voucher_id = v.id)
ORDER BY v.tenant_id, v.source_no, v.id;
```

### 升级时自动清理的数据

- 同一条凭证分录勾对了多条银行流水的，只保留最早的一条，其余恢复为未勾对；
- 指向已删除凭证的银行勾对、回款差额凭证引用；
- 已删除物料的包装条码、已删除账号的钉钉 / 企业微信 / 飞书绑定；
- 只因本位币舍入而标为已核销、原币还有余额的外币应收应付，恢复为部分核销。

## 新增的定时任务

| 任务 | 默认时间 | 作用 |
| --- | --- | --- |
| 平台配送订单自动出库 `ecom.autoOutbound` | 每 30 分钟 | 平台已发货的订单从平台仓出库 |
| 发货回传自动重试 `ecom.shipRetry` | 每 5 分钟 | 网络错误、限流时按 5 分钟到 8 小时的间隔重试，最多 5 次 |
| 亚马逊结算报告拉取 `ecom.amzSettlementSync` | 每天 06:10 | 下载并导入结算报告 |
| 亚马逊流量数据同步 `ecom.amzTrafficSync` | 每天 07:30 | 取最近几天的访客与转化数据 |
| FBA 入库计划进度 `ecom.fbaInboundPoll` | 每分钟 | 查询装箱、分仓、运输等操作的结果 |
| FBA 入库接收数量 `ecom.fbaInboundReceipt` | 每天 05:40 | 同步亚马逊已接收的数量 |
| 收取亚马逊通知 `ecom.amzNotifyPoll` | 每分钟 | 从 SQS 队列收取通知，没有配置队列时不处理 |
| 清理亚马逊通知 `ecom.amzNotifyClean` | 每天 03:40 | 清理过期的通知记录 |
| 同步多渠道配送单 `ecom.mcfSync` | 每 15 分钟 | 取运单号并发货 |
| 上传 VAT 发票 `ecom.vatUpload` | 每 2 分钟 | 提交待上传的发票并查询结果 |
| 透明码余量预警 `ecom.transparencyWarn` | 每天 08:30 | 可用透明码不足时提醒 |
| A+ 审核结果 `ecom.aplusSync` | 每小时 | 查询 A+ 页面的审核状态 |
| 野莓销售报告拉取 `ecom.wbSettlementSync` | 每天 06:40 | 导入每周销售报告 |
| 野莓令牌到期提醒 `ecom.wbTokenRemind` | 每天 09:00 | 到期前 14、7、3、1 天和到期后提醒店铺负责人 |

多个实例连接同一数据库时，每个任务同一时刻只在一个实例上执行。
