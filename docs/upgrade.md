# 升级说明

## 升级步骤

1. **备份数据库**。升级会修改表结构，MySQL 的表结构变更不能回滚。
2. 暂停海外仓调拨并等待在途请求结束，停止旧版后端实例，再更新代码或镜像，重启后端。启动时自动执行 `db/upgrade` 中还没有执行过的脚本，执行记录在表 `sys_schema_upgrade`。
3. 查看启动日志确认升级完成。某个脚本失败时后端不会启动，按日志处理后重新启动会接着执行；升级中途被中断的，直接重新启动即可，已完成的表、列、索引变更自动跳过。
4. 同步更新 Web 和小程序，刷新已打开的页面，重新登录后检查新菜单和下面的事项。旧版取消弹窗未记录推送轮次和待核对单号。已重推或有迟到单时，请使用新版弹窗重新核对。

> **不要对已有的库重新执行 `sql/init.sql`**，它会删除并重建全部表，只用于新建的库。

多个实例同时启动时会自动排队，只有一个实例执行升级。数据库账号要有建表、改表权限；没有时设置 `LEMON_UPGRADE_ENABLED=false`，由管理员手工执行脚本并在 `sys_schema_upgrade` 中登记文件名。

10 号和 12 号脚本需要创建临时表的权限。手工升级时，每个脚本从头到尾都要在同一数据库连接中执行。旧库即使已登记 08、09 或 10，仍须依次执行后续脚本。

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

### 订单重编与历史单据

1. 升级前先处理审批中的订单变更，尤其是只新增明细或只调整整单优惠的申请。旧申请没有记录申请时的往来单位，这两类也没有原行可校验。升级后无法安全确认时，请驳回原申请，重新读取订单后再提交。待审变更处理前，不能反审核该订单，也不能把其往来单位合并到其他资料。
2. `20261229_11_scm_stock_cost.sql` 增加变更申请的往来单位快照、销售明细的实际库存成本和出入库明细的不含税优惠。旧单保留空值，报表按原有成本和优惠口径回退。检查存在历史缺失标记的单据。
3. `20261229_12_scm_revision_basis.sql` 继续修正可核实的旧单计价依据。覆盖单一正价行与零价行改量、旧价段全退后改价并连续扩量，以及已吸收超量后部分退款的可退均价。资料不完整、同秒顺序有歧义或多次改价时，不按估算值批量改账。请结合下方语句 12 至 14 核实旧单。
4. 同步更新客户端。提交订单变更时发送`expectedVersion`，值取订单详情的 `version`。保存修改后的草稿、合并往来单位或变更生效都会升版。重编或合并后缺少版本会被拒绝。审批已驳回时重新打开订单核查，再决定是否提交。
5. 历史已核销但本位币仍有余额的往来、已过账的税差和库存成本差额不会自动改写。先核实原单、退货、关单调整及相关凭证，按账期处理。不要重复提交已经成功的业务单据。

### 1688 下单和货源操作的接口变化

旧请求没有记录用户确认的内容。升级后请刷新已打开的预览及货源列表。第三方客户端应与后端同时更新。以下操作缺少参数或内容已变化时会被拒绝。

| 操作 | 客户端需提交的内容 |
| --- | --- |
| 创建 1688 采购单 | 先调用 `GET /ecom/1688/order/preview/{scmOrderId}`。用户确认后，将同一次响应里的 `previewKey` 和 `scmOrderId` 一起放进 `POST /ecom/1688/order` 的请求体。内容过期时重新展示预览，不自动重发 |
| 确认价格变动 | `POST /ecom/1688/offer/ack` 的请求体仍传 `ids`。只选有提醒的行，用查询参数 `expectedRevisions` 逐行传入所见的 `revision`，包括 0，按 ID 列表顺序用逗号分隔 |
| 删除货源 | `DELETE /ecom/1688/offer/{ids}` 同样传查询参数 `expectedRevisions`。任一行版本过期就整批撤回，包括相关价格日志的删除 |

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
| 扫码 | 物料编码、条码、包装条码不能互相重复。采购和销售切换物料后，未识别的条码仍会单独提醒，请重新扫描或确认跳过后再提交。切换仓库后请核对未完成的扫码 |
| 采购退货 | 入库时修改过订单优惠的，按实际入库净额退货。退货前用核对语句 1 检查历史明细。即使表头优惠差额为零，行间分摊也可能变化。只有唯一解才显示确定的差额，多解请与原单核对 |
| 订单改价与补货单价 | `20261229_08_scm_order_price_basis.sql` 增加当前计价段的起始数量、起始金额、可退及待补的加权单价。同价数量增减按该段累计数量计算。历史成交记录缺失、外币折算无法唯一还原或多次改价和退货交错时，历史字段可能使用估算值。请用核对语句 10 查看这类明细，再对照原单和价格记忆 |
| 分批结算与旧单复核 | 已跑过 08 的库也要执行 `20261229_09_scm_settlement_basis.sql`。脚本增加净额分摊起点，按有据可查的改价和执行记录恢复退款订单的计价信息，保留已过账的单据和价格记忆。旧单缺少逐次优惠分摊记录时，会保留当时已执行和待补的金额。请用语句 11 核对旧单，特别是已关单调差、超量后扩单、退款后改价及再补货的单据。新建库已包含这两次变更 |
| 历史订单重新核对 | 10 号脚本仅修正后续计价依据。能确认金额变更早于首次收发时从整行起算。单次改价前已全部退款且改价后退补的订单，从实际收发还原起点和可退、待补的约定单价。已扩量、无退货且全部执行价格可还原时，按数量重算可退均价。曾经调整优惠后归零，或在新价收发后再次改量的行，保留独立确认的结算起点。已有账款、历史单据和价格记忆不回写。核查范围见语句 12。 |
| 变更和开单 | 订单变化时保留未提交的输入，请核对后重新打开。首次取单失败重试会保留手选仓库。切换来源后自动取新来源的默认仓，等待期间手选的仓库优先。清空明细交期会恢复订单交期 |
| 扫码补录 | 补扫命中同名库位且仍有待确认的码时，先点选归属物料。仅在核实无需录入时跳过。保存成功后下一张单重新识别扫码 |
| 退货补收、补发 | 先按退补时冲回的订单金额补齐，再按变更后的单价执行剩余部分。升级时根据出入库记录恢复尚待补齐的数量和金额。历史已过账金额不自动改写，尤其是调过价或分批退补的订单，请按语句 8 核对。旧库缺少每次退补的原币依据时，待补金额和已退款部分按历史数据估算。请在后续变更、退补或关单前用语句 9 核查 |
| 分批退货 | 已退完实际可退金额的行再次退货时金额为零。已退金额超过原净额的历史记录请用语句 6 核查 |
| 辅助单位、供货价格 | 保存时检查读取的明细或价格版本，收到变更提示请重新打开并核对。旧页面不带版本参数，请同时更新 Web 并刷新已打开的表单 |
| 1688 货源 | 编辑须携带打开时的关联版本。重绑到相同商品、相同规格也会使旧编辑和旧同步失效。收到变更提示时请刷新后重新核对。历史记录若已混入其他商品的信息，请重新关联并检查试算 |
| 出入库草稿 | 引用订单的草稿合计按当前订单执行进度、待补余额和汇率逐行试算，覆盖升级前保存的草稿。来源失效或退货超量时合计显示为横线，请重新核对明细 |
| 防止重复发货 | 同一包裹在海外仓出库和亚马逊多渠道配送之间互斥；有推送失败的海外仓出库单时，先取消才能改用多渠道配送。推送请求已发出但结果没有确认的，包裹不能取消、改仓、拆分、合并，要先重推或取消出库单，由系统向服务商核实。**升级前推送失败、推送中的出库单都按未确认处理**。推送超时后服务商才返回受理的登记为「待核对」，处理后才能继续操作包裹 |
| 海外仓出库 | 同一 SKU 汇总后不是整件的不能推送，以前会逐行进位、可能多发 |
| 海外仓调拨 | 创建调拨出库前记录原服务商账号、仓码和首次请求时间。占用超过 10 分钟可接管。结果不明时仍须按原账号查单，不能直接重投、编辑、取消或更换相关映射。人工确认未受理时系统会再次查单，迟到单另行核对。旧版已取消但可能仍有在途请求的记录请用语句 7 排查 |
| 海外仓调账 | 生成出入库单后会在同一事务内复核 ERP 库存。若差异未对平，本次调整整批回滚，请刷新再核对 |
| 预收预付 | 多收或多付转出的预收预付请从来源收付款单联动撤销。历史失效引用可用核对语句 4 查出，先核实原收付金额、已冲抵记录和凭证 |
| 批量改价 / 改库存 | 修改任何设置后要重新预览；结果与预览不一致的不推送 |
| 银行对账 | 已勾对的凭证不能修改、删除，先取消勾对；余额调节表把跨期勾对的列为未达账项 |
| 期末调汇、账龄、未开票 | 按截止日期重算，查询历史日期的结果可能与以前不同；调汇凭证与冲回凭证成对删除，每个期间只能有一对。外币尾款折算后本位币为 0 的收付款无需凭证。关闭订单的原币尾差即使折算为零也生成应收应付调整单。历史缺单请用语句 5 排查 |
| 回款对账 | 差额凭证不能在凭证管理中单独删除，要撤销到账；同一流水号只能归属一笔到账，手工登记重复的流水号会被拒绝 |
| 已结账期间 | 折算后本位币为 0、没有凭证的预收预付，所在期间结账后也不能删除 |
| 固定资产 | 已处置的资产要先删除处置凭证才能删除 |
| 平台更换商品 | 平台没有返回金额时沿用原金额；商品或件数变了而没有金额的订单自动挂起，核对金额后再取消挂起 |
| 海外仓库存调整 | 确认之后差异又变了的不调整，要重新核对。接口 `/ecom/owh/stock/adjust` 的参数由 `ids` 改为 `lines`（每行的仓库、物料和差异） |
| 更换供应商、客户 | 自动带出的单价清空后重新取价，没有新价格的要重新填写；手工改过的保留 |

### 历史调拨的原推送信息

若原账号缺失连接信息，具有海外仓账号编辑、仓库映射和调拨取消权限的人员可在账号列表选择「更多 → 补齐原账号授权」。只能补空项。要先根据系统已保存的调拨或包裹回执，核实服务商单号、业务参考号、仓码并填写核实依据。完成后再到调拨详情核对原请求。没有可核实的历史回执时，先联系服务商核实，不能直接改绑其他账号。

递四方按参考号和单号核对调拨时共用查询时间段，最多向前查 12 段，每段不超过 30 天。三家服务商的查单列表和详情若在仓码、单号、参考号或出库状态上发生冲突，或分页总数与返回记录不符，请先核实再操作。无法识别的状态、万邑通异常状态（`EX`）和谷仓同一单号对应多个参考号的情况也要先核实。已出库的调拨请同步，不能撤单。万邑通作废中（`VOI`）须等待终态，列表已作废（`VO`）但详情仍为作废中时也不能另建调拨。

查询时间范围向前、向后各预留 10 分钟。递四方的 12 段查询仍不足以覆盖该范围时，系统会保留待核对状态。改仓重提沿用参考号时，历史作废单按各自的仓码核实，当前有效单仍须匹配本次调出仓。若按单号查到同参考号的其他有效单，请先确认是否存在重复委托。

若核对时服务商已返回出库信息，系统会保留出库待同步状态，后到的处理中结果不能继续撤单。查单页面出现同一参考号的其他有效单时，先向服务商核实。撤单期间请等待处理结果。提交结果不确定或出库同步失败时先重新同步。已受理的截单需要等待服务商终态，不能反复提交。

旧记录若已有服务商单号，系统会先核实服务商单号、原参考号及仓库信息。若原推送信息仍不完整，请由同时具有调拨取消和仓库映射权限的人员，在调拨详情中选择「核实原推送信息」。依据原请求记录和服务商工单填写原账号、仓码、最早发出创建请求的时间及核实依据。若同步已核实原账号和仓码，这两项会锁定，只需补齐首次请求时间和核实依据。不要填写密钥，也不要用草稿创建时间或最近一次重试时间替代首次请求时间。

主请求和迟到受理记录分别核实。两者都缺少来源时先按弹窗所列单号逐笔核实迟到记录，再打开详情核实主请求。多个账号的同号回执按明细区分，核实时请确认原账号与仓码。保存后仍需按原参考号查单，不会自动解除待核对状态。查询不完整或实际请求已超出平台时间范围时，先联系服务商核实，避免另建单或直接清除标识。相关调拨处理期间不可更换原账号身份或服务商仓码。递四方的委托令牌可能改变委托方，更新前须先处理关联的在途请求。

### 可选设置

| 设置 | 说明 |
| --- | --- |
| 平台配送订单自动出库 | 已有店铺默认关闭，在店铺上开启后每 30 分钟处理一次。开启前先确认平台仓库存准确 |
| 平台授权密钥 `LEMON_CREDENTIAL_KEY` | 建议单独设置。设置后已保存的授权仍能使用；之后更换密钥时，把原来的密钥填在 `LEMON_CREDENTIAL_OLD_KEYS` |
| 定时任务线程数 `LEMON_JOB_POOL_SIZE` | 默认 6，店铺多时可以调大 |
| FBA 报告每日同步 | 从未执行过的会自动启用，只处理有授权的亚马逊店铺，不需要时在「定时任务」中停用 |

### 不会自动修正的历史数据

- 已经出库的订单中，因为同步问题金额为 0 或金额有误的
- 旧版本的失败重试队列若把旧价写入换货报文，请重新拉取原始订单，无法核实的先挂起核价
- 已经计入销售费用的预留金、代收代缴税凭证
- 已出库订单的头程成本
- 以前并发操作造成的重复冲销、重复扣减已开票金额，以及同一订单的多张 VAT 发票，需要人工核对
- 重复的回款流水号只由最早的一条占用；同一期间有多对调汇凭证的只登记最早的一对，其余要人工核对后逐张删除

升级后可以用下面的语句查出需要人工核对的数据：

```sql
-- 1. 逐订单行核对采购入库和补收退货。即使表头优惠调整为零，各行也可能相互抵消。
-- 正金额按四舍五入折算。本位币为 b 分、汇率为 r 时，原币整数分 n 满足 b-0.5 <= n*r < b+0.5。
-- 先按明细取整，再按同张单据的原币合计收紧上下限。退款退货另记在 return_amount，不在此扣减。
-- MISMATCH 为确定存在差额，只有唯一解才显示 missing_adjust。AMBIGUOUS 表示多解，不能判定有错。
-- CHECK_DOCUMENT 表示汇率、明细或表头合计无效。以下结果仅用于核对原单，不可直接改账。
WITH line_bounds AS (
    SELECT di.tenant_id, d.order_id, di.order_item_id, d.id AS doc_id, d.doc_no, d.kind,
           d.amount_fc * 100 AS doc_cents,
           CASE WHEN d.exchange_rate > 0 AND di.amount >= 0
                THEN GREATEST(0, CEIL(CAST(di.amount * 100 - 0.5 AS DECIMAL(48,20)) / d.exchange_rate)) END AS lo,
           CASE WHEN d.exchange_rate > 0 AND di.amount >= 0
                THEN CEIL(CAST(di.amount * 100 + 0.5 AS DECIMAL(48,20)) / d.exchange_rate) - 1 END AS hi
    FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
    WHERE d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)
), item_bounds AS (
    SELECT tenant_id, order_id, order_item_id, doc_id, doc_no, kind, doc_cents,
           SUM(lo) AS lo, SUM(hi) AS hi, MAX(lo IS NULL OR lo > hi) AS invalid_line
    FROM line_bounds
    GROUP BY tenant_id, order_id, order_item_id, doc_id, doc_no, kind, doc_cents
), doc_bounds AS (
    SELECT b.*, SUM(lo) OVER w AS doc_lo, SUM(hi) OVER w AS doc_hi, MAX(invalid_line) OVER w AS invalid_doc
    FROM item_bounds b WINDOW w AS (PARTITION BY tenant_id, doc_id)
), constrained AS (
    SELECT tenant_id, order_id, order_item_id, kind, doc_no, doc_id,
           invalid_doc OR doc_cents IS NULL OR doc_cents NOT BETWEEN doc_lo AND doc_hi AS invalid,
           GREATEST(lo, doc_cents - (doc_hi - hi)) AS lo,
           LEAST(hi, doc_cents - (doc_lo - lo)) AS hi
    FROM doc_bounds
), movements AS (
    SELECT tenant_id, order_id, order_item_id, MAX(invalid) AS invalid,
           SUM(CASE WHEN kind = 'PURCHASE_IN' THEN lo ELSE -hi END) AS min_cents,
           SUM(CASE WHEN kind = 'PURCHASE_IN' THEN hi ELSE -lo END) AS max_cents,
           GROUP_CONCAT(CONCAT(doc_no, '(ID ', doc_id, ')') ORDER BY doc_id) AS documents
    FROM constrained
    GROUP BY tenant_id, order_id, order_item_id
    HAVING SUM(kind = 'PURCHASE_IN') > 0
), balances AS (
    SELECT x.*, o.order_no, o.currency, i.receipt_adjust,
           (i.done_amount - i.close_adjust + i.receipt_adjust) * 100 AS booked
    FROM movements x
    JOIN scm_order_item i ON i.id = x.order_item_id AND i.order_id = x.order_id AND i.tenant_id = x.tenant_id
    JOIN scm_order o ON o.id = x.order_id AND o.tenant_id = x.tenant_id
    WHERE o.kind = 'PURCHASE'
)
SELECT tenant_id, order_no, currency, order_item_id, receipt_adjust,
       CASE WHEN invalid THEN 'CHECK_DOCUMENT'
            WHEN booked NOT BETWEEN min_cents AND max_cents THEN 'MISMATCH' ELSE 'AMBIGUOUS' END AS reason,
       CASE WHEN NOT invalid AND min_cents = max_cents THEN ROUND((min_cents - booked) * 0.01, 2) END AS missing_adjust,
       CASE WHEN NOT invalid THEN ROUND((min_cents - booked) * 0.01, 2) END AS min_adjust,
       CASE WHEN NOT invalid THEN ROUND((max_cents - booked) * 0.01, 2) END AS max_adjust, documents
FROM balances
WHERE invalid OR min_cents <> booked OR max_cents <> booked
ORDER BY tenant_id, order_id, order_item_id;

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

-- 4. 收付款单仍引用已删除的预收预付。核查实际到账、付款和历史核销情况，不自动改动原单。
SELECT s.tenant_id, s.id, s.settle_no, s.advance_id, s.advance_amount
FROM fin_settlement s LEFT JOIN fin_advance a ON a.id = s.advance_id AND a.tenant_id = s.tenant_id
WHERE s.advance_id IS NOT NULL AND a.id IS NULL
ORDER BY s.tenant_id, s.id;

-- 5. 已关闭的外币订单有原币尾差，但未找到对应的应收应付调整单。核对关单日、账期和原始单据。
SELECT o.tenant_id, o.id, o.order_no, o.currency, o.close_adjust
FROM scm_order o
WHERE o.status = 'CLOSED' AND o.currency <> 'CNY' AND o.close_adjust <> 0
  AND NOT EXISTS (SELECT 1 FROM fin_bill b WHERE b.tenant_id = o.tenant_id
                  AND b.source_type = 'ORDER_ADJUST' AND b.source_id = o.id)
ORDER BY o.tenant_id, o.id;

-- 6. 剩余可退金额为负的订单行，含纯补发造成的负余额。核实分批退货、关单调整或未回填金额。
SELECT o.tenant_id, o.order_no, o.currency, i.id AS order_item_id,
       i.done_amount, i.receipt_adjust, i.return_amount
FROM scm_order_item i JOIN scm_order o ON o.tenant_id = i.tenant_id AND o.id = i.order_id
WHERE i.return_amount > i.done_amount + i.receipt_adjust
ORDER BY o.tenant_id, o.id, i.id;

-- 7. 已取消且未登记主单号的海外仓调拨，含正常取消的记录。按参考号向服务商核实，勿直接重新提交。
SELECT tenant_id, id, transfer_no, from_mapping_id, push_time, late_order_no
FROM ecom_owh_transfer
WHERE status = 'CANCELLED' AND from_mapping_id IS NOT NULL AND (owh_out_no IS NULL OR owh_out_no = '')
ORDER BY tenant_id, id;

-- 8. 历史退补后，未超量却执行金额超过行金额、补齐后仍不相等，或待补余额超出可用部分。
-- 按订单执行口径核对，入库另改的优惠记在 receipt_adjust，退款退货记在 return_amount，均不直接冲改本列。
SELECT o.tenant_id, o.order_no, o.currency, i.id AS order_item_id, i.qty, i.done_qty, i.replenish_qty,
       i.amount, i.done_amount, i.pending_replenish_qty, i.pending_replenish_amount
FROM scm_order_item i JOIN scm_order o ON o.id = i.order_id AND o.tenant_id = i.tenant_id
WHERE i.replenish_qty > 0 AND i.done_qty - i.replenish_qty <= i.qty
  AND (i.done_amount > i.amount
       OR (i.done_qty - i.replenish_qty = i.qty AND i.done_amount <> i.amount)
       OR i.pending_replenish_qty > i.qty - i.done_qty + i.replenish_qty
       OR i.done_amount + i.pending_replenish_amount > i.amount)
ORDER BY o.tenant_id, o.id, i.id;

-- 9. 旧单无法唯一还原的退款订单金额和待补余额。先核对变更、原入库及退款顺序，再办理退补、变更和关单。
-- 这是人工复核范围，含已正确回填的记录。不要按比例估算值直接改账。
SELECT o.tenant_id, o.order_no, o.currency, i.id AS order_item_id, i.receipt_adjust,
       i.return_amount, i.refund_order_amount, i.refund_order_share, i.pending_replenish_qty, i.pending_replenish_amount
FROM scm_order_item i JOIN scm_order o ON o.id = i.order_id AND o.tenant_id = i.tenant_id
JOIN sys_schema_upgrade u ON u.script = '20261229_07_scm_replenishment.sql'
WHERE (i.create_time IS NULL OR i.create_time <= u.execute_time)
  AND ((i.return_qty > i.replenish_qty AND (i.receipt_adjust <> 0 OR i.discount_share <> 0))
       OR (i.pending_replenish_qty > 0 AND (o.version > 1 OR i.discount_share <> 0)))
ORDER BY o.tenant_id, o.id, i.id;

-- 10. 升级前发生过调价、补货或订单优惠的行。以下是核对范围，不能据此直接改账或覆盖最近价。
SELECT o.tenant_id, o.order_no, o.currency, i.id AS order_item_id, i.material_id, i.qty, i.amount, i.done_amount,
       i.gross_unit_price, i.price_start_qty, i.price_start_amount, i.executed_gross_price, i.pending_gross_price
FROM scm_order_item i JOIN scm_order o ON o.id = i.order_id AND o.tenant_id = i.tenant_id
JOIN sys_schema_upgrade u ON u.script = '20261229_08_scm_order_price_basis.sql'
WHERE (i.create_time IS NULL OR i.create_time <= u.execute_time)
  AND (i.replenish_qty > 0 OR i.discount_share <> 0 OR o.version > 1)
ORDER BY o.tenant_id, o.id, i.id;

-- 11. 包含已执行 08 后新增的订单。先核对历史执行、变更、退货顺序，再核对应收应付和物料最近价。
-- 返回的是复核范围，包含正常订单。不要据此批量改写账单、单价或执行进度。
SELECT o.tenant_id, o.order_no, o.status, o.currency, i.id AS order_item_id, i.material_id,
       i.qty, i.done_qty, i.return_qty, i.replenish_qty, i.done_amount, i.return_amount, i.close_adjust,
       i.price_start_qty, i.price_start_amount, i.settlement_start_qty, i.settlement_start_amount,
       i.executed_gross_price, i.pending_gross_price
FROM scm_order_item i JOIN scm_order o ON o.id = i.order_id AND o.tenant_id = i.tenant_id
JOIN sys_schema_upgrade u ON u.script = '20261229_09_scm_settlement_basis.sql'
WHERE (i.create_time IS NULL OR i.create_time <= u.execute_time) AND i.done_qty > 0
  AND (i.close_adjust <> 0 OR (o.version > 1 AND
       (i.return_qty > 0 OR i.discount_share > 0 OR i.done_qty > i.qty OR i.price_start_qty > 0)))
ORDER BY o.tenant_id, o.id, i.id;

-- 12. 升级到 10 之前的已变更订单，核实收发、退补和审批顺序及可退单价。
-- 包括正常行。审批与入库同秒且无法唯一判定顺序、历史执行记录不全或汇率折算有多解时需核对原单。
SELECT o.tenant_id, o.order_no, o.status, o.currency, i.id AS order_item_id,
       i.qty, i.done_qty, i.return_qty, i.replenish_qty, i.pending_replenish_qty,
       i.price_start_qty, i.price_start_amount, i.settlement_start_qty, i.settlement_start_amount,
       i.executed_gross_price, i.pending_gross_price, i.done_amount, i.discount_share
FROM scm_order_item i JOIN scm_order o ON o.id = i.order_id AND o.tenant_id = i.tenant_id
JOIN sys_schema_upgrade u ON u.script = '20261229_10_scm_execution_history.sql'
WHERE (i.create_time IS NULL OR i.create_time <= u.execute_time) AND i.done_qty > 0 AND o.version > 1
  AND (i.discount_share > 0 OR i.replenish_qty > 0 OR i.price_start_qty > 0 OR EXISTS (
       SELECT 1 FROM scm_order_change c JOIN scm_order_change_item ci ON ci.tenant_id = c.tenant_id AND ci.change_id = c.id
       WHERE c.tenant_id = i.tenant_id AND c.order_id = i.order_id AND ci.order_item_id = i.id
         AND c.status = 'APPROVED' AND ci.new_qty > ci.old_qty))
ORDER BY o.tenant_id, o.id, i.id;

-- 13. 旧版待审批订单变更。没有快照且未引用既有行时，应驳回重提。
SELECT o.tenant_id, o.order_no, o.version, c.change_no, c.create_time, c.old_amount, o.total_amount
FROM scm_order_change c JOIN scm_order o ON o.tenant_id = c.tenant_id AND o.id = c.order_id
WHERE c.status = 'APPROVING' AND c.basis_partner_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM scm_order_change_item ci WHERE ci.tenant_id = c.tenant_id
                  AND ci.change_id = c.id AND ci.action IN ('MODIFY','REMOVE'))
ORDER BY o.tenant_id, o.id, c.id;

-- 14. 旧库已核销但仍有本位币差额的外币往来。核对折算、调整、汇兑损益及核销单，不直接改余额。
SELECT tenant_id, kind, bill_no, currency, amount_fc, settled_fc, amount, settled_amount,
       amount - settled_amount AS base_balance
FROM fin_bill
WHERE status = 'SETTLED' AND amount_fc = settled_fc AND amount <> settled_amount AND exchange_rate <> 1
ORDER BY tenant_id, id;
```

### 升级时自动清理的数据

- 外币应收应付原币尚未结清却被记为已核销的，按已核销原币金额恢复为未核销或部分核销，金额和凭证不变。
- 同一条凭证分录勾对了多条银行流水的，只保留最早的一条，其余恢复为未勾对。
- 指向已删除凭证的银行勾对、回款差额凭证引用。
- 已删除物料的包装条码、已删除账号的钉钉 / 企业微信 / 飞书绑定。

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
