package com.lemon.erp.modules.ecom.owh.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.owh.connector.OwhConnector;
import com.lemon.erp.modules.ecom.owh.connector.OwhContext;
import com.lemon.erp.modules.ecom.owh.connector.OwhData;
import com.lemon.erp.modules.ecom.owh.connector.TransferShipmentConflict;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.InboundCreateRequest;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.TransferLine;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.TransferOriginRequest;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.TransferOriginTarget;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.TransferRequest;
import com.lemon.erp.modules.ecom.owh.dto.OwhViews.SyncResult;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhAccount;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhInbound;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhTransfer;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhTransfer.LateOrigin;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhTransferItem;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhWarehouse;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhInboundMapper;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhTransferItemMapper;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhTransferMapper;
import com.lemon.erp.modules.ecom.owh.model.OwhDiffSource;
import com.lemon.erp.modules.ecom.owh.model.OwhInboundSource;
import com.lemon.erp.modules.ecom.owh.model.OwhInboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhTransferStatus;
import com.lemon.erp.modules.wms.dto.StockDocItemRequest;
import com.lemon.erp.modules.wms.dto.StockDocRequest;
import com.lemon.erp.modules.wms.entity.WmsStockDoc;
import com.lemon.erp.modules.wms.entity.WmsWarehouse;
import com.lemon.erp.modules.wms.model.StockBizType;
import com.lemon.erp.modules.wms.service.DocNoService;
import com.lemon.erp.modules.wms.service.WmsStockDocService;
import com.lemon.erp.modules.wms.service.WmsWarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 海外仓调拨：海外仓之间、海外仓 ↔ 本地仓（两个都是本地仓的用库存调拨）。按现有调拨单流程：
 * <ul>
 *   <li>提交：调出仓是海外仓时向调出服务商推送调拨出库单（B2B 出库，收件人为调入仓地址：海外仓取映射上的收货地址，本地仓取仓库地址）→ 调出仓处理中；
 *   调出仓是本地仓时直接生成 ERP 在途调拨单（库存调出）→ 在途；</li>
 *   <li>同步：调出服务商出库后生成 ERP 在途调拨单（运单号、出库日期）→ 在途；调入仓是海外仓时由在途调拨单生成海外仓入库单
 *   （调入账号开启自动同步时立即推送，否则草稿，同步调拨单时推送），
 *   入库单收货完成后调拨收货（在途转可用）→ 已收货；调入仓是本地仓时「确认收货」调拨收货；</li>
 *   <li>取消：草稿直接取消，调出仓处理中的取消调出服务商的出库单（服务商已开始作业时提示截单后再同步）。</li>
 * </ul>
 * 服务商接口在事务之外调用
 */
@Service
@RequiredArgsConstructor
public class EcomOwhTransferService {

    private static final int CLAIM_MINUTES = 10;
    /** OUT_PUSHED 下的非独占标识。已提交截单、撤单结果未知、已出库但尚未成功记账。 */
    private static final String INTERCEPTING = "intercepting";
    private static final String CHECK_CANCEL = "check-cancel";
    private static final String CHECK_SHIPMENT = "check-shipment";

    private final EcomOwhTransferMapper transferMapper;
    private final EcomOwhTransferItemMapper itemMapper;
    private final EcomOwhInboundMapper inboundMapper;
    private final EcomOwhAccountService accountService;
    private final EcomOwhInboundService inboundService;
    private final EcomOwhSkuService skuService;
    private final EcomOwhDiffService diffService;
    private final EcomOwhSupport support;
    private final WmsStockDocService stockDocService;
    private final WmsWarehouseService warehouseService;
    private final DocNoService docNoService;
    private final TransactionTemplate transactionTemplate;

    public PageResult<EcomOwhTransfer> page(long current, long size, Long warehouseId, OwhTransferStatus status, String keyword) {
        Page<EcomOwhTransfer> page = Page.of(current, size);
        transferMapper.selectPageList(page, warehouseId, status, keyword);
        loadLateOrigins(page.getRecords());
        return PageResult.of(page);
    }

    public Map<String, Long> statusCounts(Long warehouseId, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : transferMapper.countByStatus(warehouseId, keyword)) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomOwhTransfer detail(Long id) {
        EcomOwhTransfer t = id == null ? null : transferMapper.selectDetail(id);
        if (t == null) {
            throw new BizException("ecom.error.owh.transferNotFound");
        }
        t.setItems(itemMapper.selectByTransfer(id));
        loadLateOrigins(List.of(t));
        return t;
    }

    private void loadLateOrigins(List<EcomOwhTransfer> rows) {
        List<Long> ids = rows.stream().filter(t -> t.getLateOrderNo() != null).map(EcomOwhTransfer::getId).toList();
        if (!ids.isEmpty()) {
            Map<Long, List<LateOrigin>> entries = transferMapper.selectLateOrigins(ids).stream().collect(Collectors.groupingBy(LateOrigin::transferId));
            rows.forEach(t -> t.setLateOrigins(entries.get(t.getId())));
        }
    }

    // ---------------------------------------------------------------- 新建与修改

    @Transactional
    public Long create(TransferRequest req) {
        EcomOwhTransfer t = new EcomOwhTransfer();
        t.setTransferNo(docNoService.next(EcomOwhDocNos.TRANSFER));
        t.setStatus(OwhTransferStatus.DRAFT);
        fill(t, req);
        transferMapper.insert(t);
        saveItems(t.getId(), req.items());
        return t.getId();
    }

    public void update(Long id, TransferRequest req) {
        changeDraft(id, null, t -> {
            fill(t, req);
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getFromWarehouseId, t.getFromWarehouseId())
                    .set(EcomOwhTransfer::getToWarehouseId, t.getToWarehouseId()).set(EcomOwhTransfer::getFromMappingId, t.getFromMappingId())
                    .set(EcomOwhTransfer::getToMappingId, t.getToMappingId()).set(EcomOwhTransfer::getProductCode, t.getProductCode())
                    .set(EcomOwhTransfer::getPushAccountId, null).set(EcomOwhTransfer::getPushOwhCode, null)
                    .set(EcomOwhTransfer::getFirstPushTime, null)
                    .set(EcomOwhTransfer::getRemark, t.getRemark()).set(EcomOwhTransfer::getTotalQty, t.getTotalQty()).eq(EcomOwhTransfer::getId, id));
            itemMapper.delete(Wrappers.<EcomOwhTransferItem>lambdaQuery().eq(EcomOwhTransferItem::getTransferId, id));
            saveItems(id, req.items());
        });
    }

    /** 校验调出 / 调入仓（不能相同，至少一个是海外仓），写入映射、物流产品与数量合计 */
    private void fill(EcomOwhTransfer t, TransferRequest req) {
        if (Objects.equals(req.fromWarehouseId(), req.toWarehouseId())) {
            throw new BizException("ecom.error.owh.transferSameWarehouse");
        }
        warehouseService.get(req.fromWarehouseId());
        warehouseService.get(req.toWarehouseId());
        EcomOwhWarehouse from = accountService.mappingOf(req.fromWarehouseId());
        EcomOwhWarehouse to = accountService.mappingOf(req.toWarehouseId());
        if (from == null && to == null) {
            throw new BizException("ecom.error.owh.transferNoOverseas");
        }
        t.setFromWarehouseId(req.fromWarehouseId());
        t.setToWarehouseId(req.toWarehouseId());
        t.setFromMappingId(from == null ? null : from.getId());
        t.setToMappingId(to == null ? null : to.getId());
        t.setProductCode(StringUtils.hasText(req.productCode()) ? req.productCode().trim() : from == null ? null : from.getDefaultProductCode());
        t.setRemark(StringUtils.hasText(req.remark()) ? req.remark().trim() : null);
        t.setTotalQty(Decimals.qty(req.items().stream().map(TransferLine::qty).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private void saveItems(Long transferId, List<TransferLine> lines) {
        Map<Long, BigDecimal> merged = new LinkedHashMap<>();
        lines.forEach(l -> merged.merge(l.materialId(), l.qty(), BigDecimal::add));
        List<EcomOwhTransferItem> items = new ArrayList<>();
        merged.forEach((m, q) -> {
            EcomOwhTransferItem it = new EcomOwhTransferItem();
            it.setTransferId(transferId);
            it.setMaterialId(m);
            it.setQty(Decimals.qty(q));
            items.add(it);
        });
        itemMapper.insertBatch(items);
    }

    /** 外部请求前以短事务占用草稿。等待期间不持有数据库行锁，进程退出留下的占用超时后先按原参考号核对。 */
    private EcomOwhTransfer claimDraft(Long id, boolean submit, String expectedPendingPushId) {
        return transactionTemplate.execute(s -> {
            EcomOwhTransfer t = transferMapper.selectForUpdate(id);
            if (t == null) {
                throw new BizException("ecom.error.owh.transferNotFound");
            }
            if (t.getStatus() != OwhTransferStatus.DRAFT) {
                throw new BizException("ecom.error.owh.transferNotDraft", t.getTransferNo());
            }
            LocalDateTime now = LocalDateTime.now();
            if (t.getLateOrderNo() != null || busy(t, now)) {
                throw new BizException("ecom.error.owh.transferBusy", t.getTransferNo());
            }
            if (expectedPendingPushId != null && !expectedPendingPushId.equals(t.getPendingPushId())) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            if (!submit && expectedPendingPushId == null && t.getPendingPushId() != null) {
                throw new BizException("ecom.error.owh.transferPending", t.getTransferNo());
            }
            // 仅新版准备阶段占用（含非十六进制前缀）且未登记创建时可以安全接管。未知旧标记不能视为未推送。
            if (t.getPushToken() != null && t.getPushToken().startsWith("p-") && t.getPendingPushId() == null
                    && t.getPushAccountId() == null && t.getFirstPushTime() == null && t.getErrorMsg() == null) {
                t.setPushTime(null);
                t.setPushToken(null);
            }
            boolean lookup = needsLookup(t);
            if (lookup) {
                requireOrigin(t);
            } else if (submit) {
                lockTransferMappings(t);
            }
            String token = UUID.randomUUID().toString().replace("-", "");
            t.setPushToken(lookup ? token : "p-" + token.substring(2));
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getPushToken, t.getPushToken())
                    .set(EcomOwhTransfer::getPushTime, now).eq(EcomOwhTransfer::getId, id));
            // 保留占用前的时间，准备失败时还原
            return t;
        });
    }

    private static boolean busy(EcomOwhTransfer t, LocalDateTime now) {
        String token = t.getPushToken();
        if (token == null || t.getStatus() == OwhTransferStatus.OUT_PUSHED
                && (INTERCEPTING.equals(token) || CHECK_CANCEL.equals(token) || CHECK_SHIPMENT.equals(token))) {
            return false;
        }
        LocalDateTime start = t.getStatus() == OwhTransferStatus.OUT_PUSHED ? t.getUpdateTime() : t.getPushTime();
        return start != null && start.plusMinutes(CLAIM_MINUTES).isAfter(now);
    }

    private static boolean needsLookup(EcomOwhTransfer t) {
        return t.getPendingPushId() != null || t.getFirstPushTime() != null || t.getPushAccountId() != null || t.getPushOwhCode() != null
                || t.getFromMappingId() != null && (t.getPushTime() != null || t.getPushToken() != null || t.getErrorMsg() != null);
    }

    private static void requireOrigin(EcomOwhTransfer t) {
        if (t.getFromMappingId() == null || t.getPushAccountId() == null || !StringUtils.hasText(t.getPushOwhCode())
                || t.getStatus() == OwhTransferStatus.DRAFT && t.getFirstPushTime() == null
                || t.getFirstPushTime() != null && t.getFirstPushTime().isAfter(LocalDateTime.now())) {
            throw new BizException("ecom.error.owh.transferOriginRequired", t.getTransferNo());
        }
    }

    /** 与映射修改、账号删除共用同一组行锁。两仓按主键顺序锁定，提交占用后由待处理标记保护。 */
    private void lockTransferMappings(EcomOwhTransfer t) {
        for (Long id : Arrays.asList(t.getFromMappingId(), t.getToMappingId()).stream().filter(Objects::nonNull).sorted().toList()) {
            EcomOwhWarehouse m = accountService.lockMapping(id);
            boolean from = id.equals(t.getFromMappingId());
            if (!m.getWarehouseId().equals(from ? t.getFromWarehouseId() : t.getToWarehouseId())) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            if (from) {
                t.setPushAccountId(m.getAccountId());
                t.setPushOwhCode(m.getOwhCode());
            }
        }
    }

    /** 失败只释放本次占用，不能覆盖接手操作的状态或错误。 */
    private void releaseClaim(EcomOwhTransfer t, RuntimeException failure) {
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getPushToken, null)
                .set(failure == null, EcomOwhTransfer::getPushTime, t.getPushTime())
                .set(failure != null, EcomOwhTransfer::getErrorMsg, failure == null ? null : EcomOwhSupport.abbreviate(failure.getMessage()))
                .eq(EcomOwhTransfer::getId, t.getId()).eq(EcomOwhTransfer::getStatus, OwhTransferStatus.DRAFT)
                .eq(EcomOwhTransfer::getPushToken, t.getPushToken()));
    }

    /** 取消或改写之前核对原仓库，避免丢失已受理但未回写的调拨单。 */
    private void changeDraft(Long id, String expectedPendingPushId, Consumer<EcomOwhTransfer> change) {
        EcomOwhTransfer draft = claimDraft(id, false, expectedPendingPushId);
        try {
            if (draft.getFirstPushTime() != null) {
                EcomOwhAccount a = accountService.get(draft.getPushAccountId());
                if (findVerifiedOrder(draft, support.connector(a.getProvider()), support.context(a), draft.getPushOwhCode(), draft.getFirstPushTime()) != null) {
                    throw new BizException("ecom.error.owh.transferAccepted", draft.getTransferNo());
                }
            }
            transactionTemplate.executeWithoutResult(s -> {
                EcomOwhTransfer locked = transferMapper.selectForUpdate(id);
                if (locked == null || locked.getStatus() != OwhTransferStatus.DRAFT || !draft.getPushToken().equals(locked.getPushToken())
                        || locked.getLateOrderNo() != null || !Objects.equals(expectedPendingPushId, locked.getPendingPushId())) {
                    throw new BizException("ecom.error.owh.transferStatusChanged", draft.getTransferNo());
                }
                change.accept(locked);
                transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getPushToken, null)
                        .set(EcomOwhTransfer::getPendingPushId, null)
                        // 人工确认时查无单仍可能是服务商尚未同步。保留推送时间，下次提交、修改或取消前再查一次。
                        .set(expectedPendingPushId == null, EcomOwhTransfer::getPushTime, null)
                        .set(EcomOwhTransfer::getErrorMsg, null).eq(EcomOwhTransfer::getId, id));
            });
        } catch (RuntimeException ex) {
            releaseClaim(draft, null);
            throw ex;
        }
    }

    public void cancelDraft(Long id) {
        changeDraft(id, null, t -> setStatus(id, OwhTransferStatus.CANCELLED));
    }

    /** 人工核实请求已结束且没有有效出库单后，再按参考号查单。只解除这次待核对标记，不自动重投。 */
    public void confirmNotAccepted(Long id, String expectedPendingPushId) {
        if (!StringUtils.hasText(expectedPendingPushId)) {
            throw new BizException("ecom.error.owh.transferStatusChanged", id);
        }
        changeDraft(id, expectedPendingPushId, t -> {});
    }

    // ---------------------------------------------------------------- 提交、同步、收货、取消

    /** 提交：调出仓是海外仓时推送调拨出库单，否则直接生成 ERP 在途调拨单（调入仓是海外仓时并推送入库单） */
    public OwhTransferStatus submit(Long id) {
        return submit(id, null);
    }

    /** 带待核对标识时只查这一笔，过期页面的查单请求不能触发新建。 */
    public OwhTransferStatus submit(Long id, String expectedPendingPushId) {
        EcomOwhTransfer t = claimDraft(id, true, expectedPendingPushId);
        boolean submitting = false;
        try {
            if (t.getFromMappingId() == null) {
                t.setItems(itemMapper.selectByTransfer(id));
                ship(t, LocalDateTime.now(), null, null);
                return detail(id).getStatus();
            }
            EcomOwhAccount a = accountService.get(t.getPushAccountId());
            OwhConnector connector = support.connector(a.getProvider());
            OwhContext ctx = support.context(a);
            if (t.getFirstPushTime() != null) {
                submitting = true;
                String existing = findVerifiedOrder(t, connector, ctx, t.getPushOwhCode(), t.getFirstPushTime());
                if (existing != null) {
                    markPushed(id, existing, t);
                    return OwhTransferStatus.OUT_PUSHED;
                }
                if (t.getPendingPushId() != null) {
                    throw new BizException("ecom.error.owh.transferPending", t.getTransferNo());
                }
            }
            // 旧映射已被改绑或删除时仍能按原账号查单，但不向其他账号重投。
            EcomOwhWarehouse from = accountService.mapping(t.getFromMappingId());
            if (!t.getFromWarehouseId().equals(from.getWarehouseId()) || !t.getPushAccountId().equals(from.getAccountId())
                    || !t.getPushOwhCode().equals(from.getOwhCode())) {
                throw new BizException("ecom.error.owh.transferOriginMismatch", t.getTransferNo());
            }
            if (!StringUtils.hasText(t.getProductCode())) {
                throw new BizException("ecom.error.owh.transferProductRequired", t.getTransferNo());
            }
            t.setItems(itemMapper.selectByTransfer(id));
            Map<Long, String> skus = skuService.skus(a.getId(), t.getItems().stream().map(EcomOwhTransferItem::getMaterialId).toList());
            List<OwhData.Line> lines = t.getItems().stream().map(it -> new OwhData.Line(skus.get(it.getMaterialId()), it.getMaterialName(), it.getQty())).toList();
            OwhData.OutboundDraft draft = new OwhData.OutboundDraft(t.getTransferNo(), from.getOwhCode(), t.getProductCode(), destination(t), lines, null,
                    null, null, t.getRemark());
            // 缺少必填授权时没有远端请求，不占用待核对标记，允许补填账号后再提交。
            var info = connector.info();
            if (info != null) {
                info.fields().stream().filter(f -> f.required()).forEach(f -> ctx.require(info, f.key()));
            }
            beginCreate(t);
            submitting = true;
            String no = createOutbound(t, connector, ctx, draft);
            markPushed(id, no, t);
            return OwhTransferStatus.OUT_PUSHED;
        } catch (RuntimeException e) {
            releaseClaim(t, submitting ? e : null);
            throw e;
        }
    }

    /** 查单和备货期间可能已被接管。仅当前占用者可续期并登记本次待核对请求，提交事务后才调服务商。 */
    private void beginCreate(EcomOwhTransfer t) {
        transactionTemplate.executeWithoutResult(s -> {
            LocalDateTime now = LocalDateTime.now().withNano(0);
            // 上一轮须先人工确认、再查空，才能到达这里。新一轮创建以实际发出时间为起点。
            t.setFirstPushTime(now);
            int changed = transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate()
                    .set(EcomOwhTransfer::getPushTime, now)
                    .set(EcomOwhTransfer::getFirstPushTime, t.getFirstPushTime())
                    .set(EcomOwhTransfer::getPushAccountId, t.getPushAccountId())
                    .set(EcomOwhTransfer::getPushOwhCode, t.getPushOwhCode())
                    .set(EcomOwhTransfer::getPendingPushId, UUID.randomUUID().toString().replace("-", ""))
                    .eq(EcomOwhTransfer::getId, t.getId()).eq(EcomOwhTransfer::getStatus, OwhTransferStatus.DRAFT)
                    .eq(EcomOwhTransfer::getPushToken, t.getPushToken())
                    .isNull(EcomOwhTransfer::getLateOrderNo).isNull(EcomOwhTransfer::getPendingPushId));
            if (changed != 1) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
        });
    }

    /** 创建回执丢失时立即追查，查空也可能仍在受理中，保留待核对标识。 */
    private String createOutbound(EcomOwhTransfer t, OwhConnector connector, OwhContext ctx, OwhData.OutboundDraft draft) {
        OwhData.OutboundResult result;
        try {
            result = connector.createTransferOut(ctx, draft);
        } catch (RuntimeException failure) {
            // 已收到冲突回执，不能用另一次查单掩盖冲突。
            if (failure instanceof BizException b && ("ecom.error.owh.transferOriginMismatch".equals(b.getMessageKey())
                    || "ecom.error.owh.findIncomplete".equals(b.getMessageKey()))) {
                throw failure;
            }
            String existing = findVerifiedOrder(t, connector, ctx, t.getPushOwhCode(), t.getFirstPushTime());
            if (existing == null) {
                throw failure;
            }
            return existing;
        }
        if (result != null && StringUtils.hasText(result.owhOrderNo())) {
            return result.owhOrderNo();
        }
        String existing = findVerifiedOrder(t, connector, ctx, t.getPushOwhCode(), t.getFirstPushTime());
        if (existing == null) {
            throw new BizException("ecom.error.owh.transferPending", t.getTransferNo());
        }
        return existing;
    }

    /** 补录调出服务商的出库单号（服务商回调、迁移、演示数据使用）：草稿记为调出仓处理中 */
    public void recordPushed(Long id, String owhNo) {
        markPushed(id, owhNo, null);
    }

    private void markPushed(Long id, String owhNo, EcomOwhTransfer request) {
        String token = request == null ? null : request.getPushToken();
        if (!StringUtils.hasText(owhNo)) {
            throw new BizException("ecom.error.owh.transferPending", id);
        }
        boolean accepted = Boolean.TRUE.equals(transactionTemplate.execute(s -> {
            if (request != null) {
                accountService.lockAccountIfPresent(request.getPushAccountId());
            }
            EcomOwhTransfer locked = transferMapper.selectForUpdate(id);
            if (locked.getStatus() != OwhTransferStatus.DRAFT || !Objects.equals(locked.getPushToken(), token)) {
                if (owhNo.equals(locked.getOwhOutNo()) && (request == null
                        || Objects.equals(request.getPushAccountId(), locked.getPushAccountId())
                        && Objects.equals(request.getPushOwhCode(), locked.getPushOwhCode()))) {
                    return true;
                }
                // 操作已被接手，调出仓可能已改为本地或另一账号。按旧请求单独登记，不动新操作的推送信息。
                recordLate(locked, request, owhNo);
                return false;
            }
            if (token == null && !needsLookup(locked)) {
                lockTransferMappings(locked);
                locked.setFirstPushTime(LocalDateTime.now().withNano(0));
            }
            requireOrigin(locked);
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getOwhOutNo, owhNo)
                    .set(EcomOwhTransfer::getPushAccountId, locked.getPushAccountId())
                    .set(EcomOwhTransfer::getPushOwhCode, locked.getPushOwhCode())
                    .set(EcomOwhTransfer::getFirstPushTime, locked.getFirstPushTime())
                    .set(EcomOwhTransfer::getStatus, OwhTransferStatus.OUT_PUSHED).set(EcomOwhTransfer::getPushTime, LocalDateTime.now())
                    .set(EcomOwhTransfer::getPushToken, null).set(EcomOwhTransfer::getPendingPushId, null)
                    .set(EcomOwhTransfer::getLateOrderNo, remainingLate(locked, owhNo))
                    .set(EcomOwhTransfer::getErrorMsg, null).eq(EcomOwhTransfer::getId, id));
            return true;
        }));
        if (!accepted) {
            throw new BizException("ecom.error.owh.transferStatusChanged", id);
        }
    }

    /** 只有同一账号、仓码下的同一张单才能去重。关联主单时也不能移除另一账号的同号单。 */
    private static boolean sameOrder(LateOrigin entry, EcomOwhTransfer request, String no) {
        return no.equals(entry.owhOutNo()) && entry.accountId().equals(request.getPushAccountId())
                && entry.owhCode().equals(request.getPushOwhCode());
    }

    private void recordLate(EcomOwhTransfer locked, EcomOwhTransfer request, String no) {
        Long id = locked.getId();
        String late = locked.getLateOrderNo();
        if (request != null) {
            accountService.lockMappingIfPresent(request.getFromMappingId());
            if (late != null && transferMapper.selectLateOrigins(List.of(id)).stream().anyMatch(e -> sameOrder(e, request, no))) {
                return;
            }
            transferMapper.insertLateOrigin(new LateOrigin(null, id, request.getPushAccountId(), request.getFromMappingId(),
                    request.getPushOwhCode(), request.getFirstPushTime(), no));
        } else if (late != null && Arrays.asList(late.split(",")).contains(no)) {
            return;
        }
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate()
                .set(EcomOwhTransfer::getLateOrderNo, late == null ? no : late + "," + no).eq(EcomOwhTransfer::getId, id));
    }

    private String remainingLate(EcomOwhTransfer locked, String main) {
        if (locked.getLateOrderNo() == null) {
            return null;
        }
        List<String> remaining = new ArrayList<>(Arrays.asList(locked.getLateOrderNo().split(",")));
        for (LateOrigin entry : transferMapper.selectLateOrigins(List.of(locked.getId()))) {
            if (sameOrder(entry, locked, main)) {
                transferMapper.deleteLateOrigin(entry.id());
                remaining.remove(main);
            }
        }
        return remaining.isEmpty() ? null : String.join(",", remaining);
    }

    @Transactional
    public void confirmLate(Long id, String expectedLateOrderNo) {
        confirmLate(id, expectedLateOrderNo, null);
    }

    /** 已在对应服务商后台核实并处理全部迟到单。校验单号和页面展示的原请求记录，不能清除另一个账号的同号单。 */
    @Transactional
    public void confirmLate(Long id, String expectedLateOrderNo, String expectedLateOriginIds) {
        EcomOwhTransfer locked = transferMapper.selectForUpdate(id);
        if (locked == null || busy(locked, LocalDateTime.now()) || !StringUtils.hasText(expectedLateOrderNo)
                || !expectedLateOrderNo.equals(locked.getLateOrderNo())) {
            throw new BizException("ecom.error.owh.transferStatusChanged", id);
        }
        List<LateOrigin> entries = transferMapper.selectLateOrigins(List.of(id));
        if (!Arrays.stream(expectedLateOrderNo.split(",")).sorted().toList().equals(entries.stream().map(LateOrigin::owhOutNo).sorted().toList())) {
            throw new BizException("ecom.error.owh.transferOriginRequired", locked.getTransferNo());
        }
        if (expectedLateOriginIds != null && !expectedLateOriginIds.equals(lateOriginIds(entries))) {
            throw new BizException("ecom.error.owh.transferStatusChanged", id);
        }
        entries.forEach(e -> transferMapper.deleteLateOrigin(e.id()));
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getLateOrderNo, null)
                .set(locked.getPushToken() != null && locked.getPushToken().startsWith("p-") && locked.getFirstPushTime() == null,
                        EcomOwhTransfer::getPushTime, null)
                .set(locked.getStatus() == OwhTransferStatus.DRAFT, EcomOwhTransfer::getPushToken, null).eq(EcomOwhTransfer::getId, id));
    }

    private static String lateOriginIds(List<LateOrigin> entries) {
        return entries == null ? "" : entries.stream().map(e -> String.valueOf(e.id())).collect(Collectors.joining(","));
    }

    private record ProcessingOrder(OwhConnector connector, OwhContext context, String code, OwhData.OutboundState state) {
    }

    private enum OrderQuery { SYNC, RECHECK, BEFORE_CANCEL }

    private static boolean missingOrigin(EcomOwhTransfer t) {
        return t.getPushAccountId() == null && t.getPushOwhCode() == null && t.getFirstPushTime() == null;
    }

    /** 旧版的当前映射仅是候选。同步使用已核实的同一条详情，撤单前还要按参考号排除冲突。 */
    private ProcessingOrder processingOrder(EcomOwhTransfer t, OrderQuery query) {
        boolean legacy = missingOrigin(t);
        String code = t.getPushOwhCode();
        Long accountId = t.getPushAccountId();
        if (legacy) {
            EcomOwhWarehouse from = accountService.mapping(t.getFromMappingId());
            if (!t.getFromWarehouseId().equals(from.getWarehouseId())) {
                throw new BizException("ecom.error.owh.transferOriginRequired", t.getTransferNo());
            }
            code = from.getOwhCode();
            accountId = from.getAccountId();
        } else {
            requireOrigin(t);
        }
        if (!StringUtils.hasText(code) || !StringUtils.hasText(t.getOwhOutNo())) {
            throw new BizException("ecom.error.owh.transferOriginRequired", t.getTransferNo());
        }
        EcomOwhAccount account = accountService.get(accountId);
        OwhConnector connector = support.connector(account.getProvider());
        OwhContext ctx = support.context(account);
        OwhData.OutboundState state;
        if (query == OrderQuery.BEFORE_CANCEL) {
            LocalDateTime since = t.getFirstPushTime() == null ? t.getCreateTime() : t.getFirstPushTime();
            OwhData.TransferOrder order;
            try {
                order = connector.lookupTransferOut(ctx, t.getTransferNo(), since, code);
            } catch (TransferShipmentConflict conflict) {
                if (t.getOwhOutNo().equals(conflict.orderNo())) {
                    rememberShipment(t, accountId, code);
                }
                throw conflict;
            }
            if (order == null || !t.getOwhOutNo().equals(order.orderNo())) {
                throw new BizException("ecom.error.owh.transferOriginMismatch", t.getTransferNo());
            }
            state = order.state();
            if (state.status() == OwhOutboundStatus.OUTBOUND) {
                rememberShipment(t, accountId, code);
            }
            if (state.status() != OwhOutboundStatus.PUSHED) {
                throw new BizException("ecom.error.owh.transferNotCancellable", t.getTransferNo());
            }
        } else if (query == OrderQuery.RECHECK) {
            state = connector.queryTransferOut(ctx, t.getOwhOutNo(), t.getTransferNo(), code, true);
        } else {
            state = connector.queryTransferOut(ctx, t.getOwhOutNo(), t.getTransferNo(), code);
        }
        if (legacy) {
            saveOrigin(t, account, code, null, null);
            t.setPushAccountId(account.getId());
            t.setPushOwhCode(code);
        }
        return new ProcessingOrder(connector, ctx, code, state);
    }

    /**
     * 查单次序可能与发起次序相反。即使这次核对已被另一查询接管，确认出库的事实仍须保留。
     * 和撤单发送前的认领共用行锁，作废尚未发出的撤单。库存由下一次同步或回调处理。
     */
    private void rememberShipment(EcomOwhTransfer observed, Long accountId, String code) {
        transactionTemplate.executeWithoutResult(s -> {
            EcomOwhTransfer locked = transferMapper.selectForUpdate(observed.getId());
            if (locked == null || locked.getStatus() != OwhTransferStatus.OUT_PUSHED
                    || !Objects.equals(observed.getOwhOutNo(), locked.getOwhOutNo())
                    || !Objects.equals(observed.getTransferNo(), locked.getTransferNo())
                    || !Objects.equals(observed.getFromMappingId(), locked.getFromMappingId())
                    || !Objects.equals(observed.getFirstPushTime(), locked.getFirstPushTime())) {
                return;
            }
            // 另一查询可能刚为旧单补齐来源。已登记的账号和仓码必须与这次查单相同。
            if (missingOrigin(locked) ? !missingOrigin(observed)
                    : !accountId.equals(locked.getPushAccountId()) || !code.equals(locked.getPushOwhCode())) {
                return;
            }
            String token = locked.getPushToken();
            if (token == null || ProcessingStep.VERIFY_CANCEL.owns(token) || ProcessingStep.SYNC.owns(token)
                    || CHECK_CANCEL.equals(token) || INTERCEPTING.equals(token)) {
                transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate()
                        .set(EcomOwhTransfer::getPushToken, CHECK_SHIPMENT)
                        .set(EcomOwhTransfer::getErrorMsg, Messages.get("ecom.text.owh.transferShipmentCheck"))
                        .set(EcomOwhTransfer::getUpdateTime, LocalDateTime.now())
                        .eq(EcomOwhTransfer::getId, locked.getId()));
            }
        });
    }

    /** 旧记录不能从现在的映射和占用时间反推原请求。操作员核实后只恢复查单依据，保留待核对和迟到标记。 */
    public void restoreOrigin(Long id, TransferOriginRequest req) {
        EcomOwhTransfer t = detail(id);
        // 旧迟到单的账号可能与当前单据无关，必须单独按原参考号和服务商单号核实。
        List<String> late = new ArrayList<>();
        if (t.getLateOrderNo() != null) {
            late.addAll(Arrays.asList(t.getLateOrderNo().split(",")));
            if (t.getLateOrigins() != null) {
                t.getLateOrigins().forEach(entry -> late.remove(entry.owhOutNo()));
            }
        }
        // 同一调拨的迟到单可能来自多个账号。一次只还原按原顺序排在最前的缺失单号。
        String lateNo = late.isEmpty() ? null : late.get(0);
        // 旧单先同步后，账号与仓码已经按单号核实，首次请求时间仍须凭原始记录补齐。
        boolean timeOnly = t.getStatus() == OwhTransferStatus.OUT_PUSHED && StringUtils.hasText(t.getOwhOutNo())
                && t.getPushAccountId() != null && StringUtils.hasText(t.getPushOwhCode()) && t.getFirstPushTime() == null;
        boolean missingMain = t.getFromMappingId() != null && (timeOnly || missingOrigin(t)
                && (t.getPendingPushId() != null || t.getStatus() == OwhTransferStatus.OUT_PUSHED));
        // 迟到单恢复成功但响应丢失时，旧弹窗的重试不能继续恢复主单。
        TransferOriginTarget target = lateNo == null ? TransferOriginTarget.MAIN : TransferOriginTarget.LATE;
        if (target != req.target() || !lateOriginIds(t.getLateOrigins()).equals(req.expectedLateOriginIds())
                || target == TransferOriginTarget.MAIN && !missingMain || busy(t, LocalDateTime.now()) || !StringUtils.hasText(req.evidence())
                || !Objects.equals(req.expectedPendingPushId(), t.getPendingPushId())
                || !Objects.equals(req.expectedLateOrderNo(), t.getLateOrderNo()) || !Objects.equals(req.expectedOwhOutNo(), t.getOwhOutNo())) {
            throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
        }
        if (req.firstPushTime() == null || req.firstPushTime().isAfter(LocalDateTime.now())
                || lateNo == null && t.getPushTime() != null && req.firstPushTime().isAfter(t.getPushTime())
                || t.getCreateTime() != null && req.firstPushTime().isBefore(t.getCreateTime())) {
            throw new BizException("ecom.error.owh.transferOriginTime", t.getTransferNo());
        }
        String code = req.owhCode().trim();
        if (lateNo == null && timeOnly && (!t.getPushAccountId().equals(req.accountId()) || !t.getPushOwhCode().equals(code))) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", t.getTransferNo());
        }
        EcomOwhAccount account = accountService.get(req.accountId());
        OwhConnector connector = support.connector(account.getProvider());
        OwhContext ctx = support.context(account);
        if (lateNo != null) {
            verifyOrder(t, connector, ctx, lateNo, code);
        } else if (t.getOwhOutNo() != null) {
            verifyOrder(t, connector, ctx, t.getOwhOutNo(), code);
        } else if (t.getPendingPushId() != null) {
            String existing = findVerifiedOrder(t, connector, ctx, code, req.firstPushTime());
            if (existing == null && connector.warehouses(ctx).stream().noneMatch(w -> code.equals(w.code()))) {
                throw new BizException("ecom.error.owh.transferOriginMismatch", t.getTransferNo());
            }
        }
        saveOrigin(t, account, code, req.firstPushTime(), lateNo);
    }

    private String findVerifiedOrder(EcomOwhTransfer t, OwhConnector connector, OwhContext ctx, String code, LocalDateTime since) {
        return connector.findTransferOut(ctx, t.getTransferNo(), since, code);
    }

    private void verifyOrder(EcomOwhTransfer t, OwhConnector connector, OwhContext ctx, String no, String code) {
        if (!connector.matchesTransferOut(ctx, no, t.getTransferNo(), code)) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", t.getTransferNo());
        }
    }

    /** 服务商调用期间不持锁。还原时复核查单使用的账号和同一批次，禁止覆盖其他人已经还原的信息。 */
    private void saveOrigin(EcomOwhTransfer t, EcomOwhAccount account, String code, LocalDateTime firstPushTime, String lateNo) {
        transactionTemplate.executeWithoutResult(s -> {
            EcomOwhAccount current = accountService.lockAccount(account.getId());
            EcomOwhTransfer locked = transferMapper.selectForUpdate(t.getId());
            if (locked == null || !Objects.equals(locked.getPushAccountId(), t.getPushAccountId())
                    || !Objects.equals(locked.getFirstPushTime(), t.getFirstPushTime())
                    || !Objects.equals(locked.getPushOwhCode(), t.getPushOwhCode()) || locked.getStatus() != t.getStatus()
                    || !Objects.equals(locked.getPushToken(), t.getPushToken()) || !Objects.equals(locked.getPendingPushId(), t.getPendingPushId())
                    || !Objects.equals(locked.getOwhOutNo(), t.getOwhOutNo()) || !Objects.equals(locked.getLateOrderNo(), t.getLateOrderNo())
                    || current.getProvider() != account.getProvider() || !Objects.equals(current.getSandbox(), account.getSandbox())
                    || !Objects.equals(current.getApiBaseUrl(), account.getApiBaseUrl())
                    || !Objects.equals(current.getCredentials(), account.getCredentials())) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            if (t.getLateOrderNo() != null && !lateOriginIds(transferMapper.selectLateOrigins(List.of(t.getId())))
                    .equals(lateOriginIds(t.getLateOrigins()))) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            if (lateNo != null) {
                transferMapper.insertLateOrigin(new LateOrigin(null, t.getId(), account.getId(), null, code, firstPushTime, lateNo));
                return;
            }
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate()
                    .set(missingOrigin(t), EcomOwhTransfer::getPushAccountId, account.getId())
                    .set(missingOrigin(t), EcomOwhTransfer::getPushOwhCode, code)
                    .set(EcomOwhTransfer::getFirstPushTime, firstPushTime)
                    .eq(EcomOwhTransfer::getId, t.getId()));
        });
    }

    /** 调入仓的收件信息：海外仓取映射上的收货地址（没有时取仓库地址），本地仓取仓库地址与联系人 */
    private OwhData.Receiver destination(EcomOwhTransfer t) {
        WmsWarehouse w = warehouseService.get(t.getToWarehouseId());
        EcomOwhWarehouse to = t.getToMappingId() == null ? null : accountService.mapping(t.getToMappingId());
        if (to != null) {
            return new OwhData.Receiver(firstText(to.getContact(), to.getOwhName(), w.getName()), firstText(to.getPhone(), w.getPhone()), null, to.getCountry(),
                    to.getState(), to.getCity(), to.getPostcode(), firstText(to.getAddress(), w.getAddress()));
        }
        return new OwhData.Receiver(firstText(w.getContact(), w.getName()), w.getPhone(), null, null, null, null, null, w.getAddress());
    }

    /** 同步全部需要同步的调拨单（定时任务） */
    public List<SyncResult> syncAll() {
        List<SyncResult> out = new ArrayList<>();
        for (Long id : transferMapper.selectSyncingIds()) {
            EcomOwhTransfer t = transferMapper.selectById(id);
            try {
                sync(id);
                out.add(new SyncResult(t.getTransferNo(), 1, null));
            } catch (BizException e) {
                recordError(id, t.getStatus(), e.getMessage());
                out.add(new SyncResult(t.getTransferNo(), 0, e.getMessage()));
            }
        }
        return out;
    }

    /**
     * 同步一张：调出仓处理中的查询调出服务商（已出库 → 生成在途调拨单，已取消 → 取消）；在途且调入仓是海外仓的同步入库单（没有推送成功的重推），
     * 入库单收货完成后为已收货
     */
    public OwhTransferStatus sync(Long id) {
        EcomOwhTransfer t = detail(id);
        if (t.getStatus() == OwhTransferStatus.OUT_PUSHED) {
            syncProcessing(t, null);
            return detail(id).getStatus();
        }
        if (t.getStatus() == OwhTransferStatus.IN_TRANSIT && t.getToMappingId() != null) {
            syncInbound(t);
            return detail(id).getStatus();
        }
        throw new BizException("ecom.error.owh.transferNotSyncable", t.getTransferNo());
    }

    /** 写入调出服务商的状态（同步、回调、补录使用）：已出库且有运单号时生成在途调拨单，已取消时取消调拨单 */
    public void applyOutState(Long id, OwhData.OutboundState state) {
        EcomOwhTransfer t = detail(id);
        if (t.getStatus() != OwhTransferStatus.OUT_PUSHED) {
            if (state.status() == OwhOutboundStatus.CANCELLED && t.getStatus() != OwhTransferStatus.CANCELLED
                    || state.status() == OwhOutboundStatus.OUTBOUND && t.getStatus() == OwhTransferStatus.CANCELLED) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            return;
        }
        syncProcessing(t, state);
    }

    /** 同步和回调均可接管尚未发出撤单的查询，接管后原查询不能再用于撤单。 */
    private void syncProcessing(EcomOwhTransfer t, OwhData.OutboundState callback) {
        String fallback = claimProcessing(t, ProcessingStep.SYNC);
        try {
            OwhData.OutboundState state = callback == null
                    ? processingOrder(t, fallback == null ? OrderQuery.SYNC : OrderQuery.RECHECK).state() : callback;
            if (state.status() == OwhOutboundStatus.OUTBOUND) {
                // 先单独提交已出库标识。库存事务回滚或进程中断，接管时都只接受出库结果。
                fallback = CHECK_SHIPMENT;
                if (!ProcessingStep.SHIP.owns(t.getPushToken())) {
                    String token = ProcessingStep.SHIP.newToken();
                    updateProcessing(t, Wrappers.<EcomOwhTransfer>lambdaUpdate()
                            .set(EcomOwhTransfer::getPushToken, token).set(EcomOwhTransfer::getUpdateTime, LocalDateTime.now()));
                    t.setPushToken(token);
                }
                ship(t, state.shipTime() == null ? LocalDateTime.now() : state.shipTime(), state.carrier(), state.trackingNo());
                return;
            }
            if (CHECK_SHIPMENT.equals(fallback)) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            boolean cancelled = state.status() == OwhOutboundStatus.CANCELLED;
            boolean waiting = !cancelled && (INTERCEPTING.equals(fallback) || state.status() == OwhOutboundStatus.INTERCEPTING);
            // 迟到的处理中回调不能证明前一次撤单失败，只有重新按号同步或终态回执才能解除待核对。
            boolean check = !cancelled && !waiting && callback != null && CHECK_CANCEL.equals(fallback);
            String hint = waiting ? Messages.get("ecom.text.owh.transferIntercepting")
                    : check ? Messages.get("ecom.text.owh.transferCancelCheck") : null;
            updateProcessing(t, Wrappers.<EcomOwhTransfer>lambdaUpdate()
                    .set(cancelled, EcomOwhTransfer::getStatus, OwhTransferStatus.CANCELLED)
                    .set(EcomOwhTransfer::getPushToken, waiting ? INTERCEPTING : check ? CHECK_CANCEL : null)
                    .set(EcomOwhTransfer::getOwhStatus, state.rawStatus()).set(EcomOwhTransfer::getSyncTime, LocalDateTime.now())
                    .set(EcomOwhTransfer::getErrorMsg, hint));
        } catch (RuntimeException e) {
            releaseProcessing(t, fallback);
            throw e;
        }
    }

    private enum ProcessingStep {
        SYNC("s-", null), VERIFY_CANCEL("v-", null), SEND_CANCEL("c-", CHECK_CANCEL),
        WAIT_INTERCEPT("i-", INTERCEPTING), SHIP("o-", CHECK_SHIPMENT);

        private final String prefix;
        private final String fallback;

        ProcessingStep(String prefix, String fallback) {
            this.prefix = prefix;
            this.fallback = fallback;
        }

        boolean owns(String token) {
            return token != null && token.startsWith(prefix);
        }

        String newToken() {
            return prefix + UUID.randomUUID().toString().replace("-", "").substring(2);
        }

        /** 接管后若进程再次中断，仍须能识别原本待核对的操作。 */
        static ProcessingStep resume(String token) {
            if (token == null || SYNC.owns(token) || VERIFY_CANCEL.owns(token)) {
                return SYNC;
            }
            if (INTERCEPTING.equals(token) || WAIT_INTERCEPT.owns(token)) {
                return WAIT_INTERCEPT;
            }
            if (CHECK_SHIPMENT.equals(token) || SHIP.owns(token)) {
                return SHIP;
            }
            return SEND_CANCEL;
        }
    }

    /**
     * 在短事务中核对查单的原始身份、状态和占用。服务商接口在提交后调用，不能持锁等待网络。
     * v- 仅标记撤单前的查单，允许被同步或新查询替换。旧查单必须失效，即使新操作已结束并清掉占用。
     * 其余占用超时只允许同步接管，按号核实后才能再次撤单。截单中断后仍须等终态，不能重发。
     * 返回本次失败时应恢复的标识。独占期用更新时间计时，保留原推送时间供旧单核实。
     */
    private String claimProcessing(EcomOwhTransfer t, ProcessingStep step) {
        return transactionTemplate.execute(s -> {
            EcomOwhTransfer locked = transferMapper.selectForUpdate(t.getId());
            if (locked == null || locked.getStatus() != OwhTransferStatus.OUT_PUSHED || !StringUtils.hasText(t.getOwhOutNo())
                    || !t.getOwhOutNo().equals(locked.getOwhOutNo()) || !t.getTransferNo().equals(locked.getTransferNo())
                    || !Objects.equals(t.getPushAccountId(), locked.getPushAccountId())
                    || !Objects.equals(t.getPushOwhCode(), locked.getPushOwhCode())
                    || !Objects.equals(t.getFirstPushTime(), locked.getFirstPushTime())) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            LocalDateTime now = LocalDateTime.now();
            String previous = locked.getPushToken();
            boolean verifying = ProcessingStep.VERIFY_CANCEL.owns(previous);
            if (step == ProcessingStep.SEND_CANCEL && (!verifying || !previous.equals(t.getPushToken()))) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            boolean blocked = step == ProcessingStep.SYNC ? busy(locked, now) : previous != null;
            if (blocked && !verifying || step != ProcessingStep.SYNC && locked.getLateOrderNo() != null) {
                throw new BizException("ecom.error.owh.transferBusy", t.getTransferNo());
            }
            ProcessingStep operation = step == ProcessingStep.SYNC ? ProcessingStep.resume(previous) : step;
            String token = operation.newToken();
            int changed = transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getPushToken, token)
                    .set(EcomOwhTransfer::getUpdateTime, now).eq(EcomOwhTransfer::getId, t.getId()));
            if (changed != 1) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            t.setPushToken(token);
            return operation.fallback;
        });
    }

    private void releaseProcessing(EcomOwhTransfer t, String fallback) {
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getPushToken, fallback)
                .set(CHECK_CANCEL.equals(fallback), EcomOwhTransfer::getErrorMsg, Messages.get("ecom.text.owh.transferCancelCheck"))
                .set(CHECK_SHIPMENT.equals(fallback), EcomOwhTransfer::getErrorMsg, Messages.get("ecom.text.owh.transferShipmentCheck"))
                .eq(EcomOwhTransfer::getId, t.getId()).eq(EcomOwhTransfer::getStatus, OwhTransferStatus.OUT_PUSHED)
                .eq(EcomOwhTransfer::getPushToken, t.getPushToken()));
    }

    /** 网络调用期间可能已出库、收货或更换了远端单号。与 ship 使用同一行锁，只允许原调出单仍在处理中的回执写入。 */
    private void updateProcessing(EcomOwhTransfer t, LambdaUpdateWrapper<EcomOwhTransfer> update) {
        transactionTemplate.executeWithoutResult(s -> {
            EcomOwhTransfer locked = transferMapper.selectForUpdate(t.getId());
            if (locked == null || locked.getStatus() != OwhTransferStatus.OUT_PUSHED
                    || !Objects.equals(t.getPushToken(), locked.getPushToken())
                    || !StringUtils.hasText(t.getOwhOutNo()) || !t.getOwhOutNo().equals(locked.getOwhOutNo())) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            int changed = transferMapper.update(update.eq(EcomOwhTransfer::getId, t.getId())
                    .eq(EcomOwhTransfer::getStatus, OwhTransferStatus.OUT_PUSHED).eq(EcomOwhTransfer::getOwhOutNo, t.getOwhOutNo()));
            if (changed != 1) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
        });
    }

    /**
     * 调出：生成并确认 ERP 在途调拨单（来源单号为调拨单号），调拨单为在途；调入仓是海外仓时由在途调拨单生成海外仓入库单并推送
     * （推送失败记录原因，同步时重推）
     */
    private void ship(EcomOwhTransfer t, LocalDateTime time, String carrier, String trackingNo) {
        Long inboundId = EcomOwhSupport.asSystem(() -> transactionTemplate.execute(s -> {
            EcomOwhTransfer locked = transferMapper.selectForUpdate(t.getId());
            if (locked == null || locked.getStatus() != t.getStatus() || !Objects.equals(locked.getPushToken(), t.getPushToken())
                    || !Objects.equals(locked.getOwhOutNo(), t.getOwhOutNo())
                    || locked.getStatus() != OwhTransferStatus.DRAFT && locked.getStatus() != OwhTransferStatus.OUT_PUSHED) {
                throw new BizException("ecom.error.owh.transferStatusChanged", t.getTransferNo());
            }
            List<StockDocItemRequest> items = t.getItems().stream()
                    .map(it -> new StockDocItemRequest(it.getMaterialId(), null, null, null, null, null, it.getQty(), null, null)).toList();
            WmsStockDoc doc = stockDocService.createConfirmed(StockBizType.TRANSFER, new StockDocRequest(null, t.getFromWarehouseId(), t.getToWarehouseId(),
                    time.toLocalDate(), Messages.get("ecom.text.owh.transferRemark", t.getTransferNo()), items, true, null), t.getTransferNo());
            Long ib = t.getToMappingId() == null ? null : inboundService.createFrom(new InboundCreateRequest(OwhInboundSource.TRANSFER, doc.getId()), false);
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getStatus, OwhTransferStatus.IN_TRANSIT)
                    .set(EcomOwhTransfer::getTransferDocId, doc.getId()).set(EcomOwhTransfer::getTransferDocNo, doc.getDocNo())
                    .set(EcomOwhTransfer::getInboundId, ib).set(EcomOwhTransfer::getShipTime, time)
                    .set(EcomOwhTransfer::getPushToken, null)
                    .set(StringUtils.hasText(carrier), EcomOwhTransfer::getCarrier, carrier)
                    .set(StringUtils.hasText(trackingNo), EcomOwhTransfer::getTrackingNo, trackingNo)
                    .set(locked.getPushTime() == null, EcomOwhTransfer::getPushTime, LocalDateTime.now())
                    .set(EcomOwhTransfer::getSyncTime, LocalDateTime.now()).set(EcomOwhTransfer::getErrorMsg, null).eq(EcomOwhTransfer::getId, t.getId()));
            if (ib != null && (StringUtils.hasText(carrier) || StringUtils.hasText(trackingNo))) {
                inboundMapper.update(Wrappers.<EcomOwhInbound>lambdaUpdate().set(EcomOwhInbound::getCarrier, carrier).set(EcomOwhInbound::getTrackingNo, trackingNo)
                        .eq(EcomOwhInbound::getId, ib));
            }
            return ib;
        }));
        // 调入海外仓的账号开启了自动同步时立即推送入库单；否则保持草稿，在「海外仓入库」中手工推送（或同步调拨单时推送）
        if (inboundId != null && accountService.autoSyncAccountIds().contains(accountService.mapping(t.getToMappingId()).getAccountId())) {
            try {
                inboundService.push(inboundId);
            } catch (BizException e) {
                recordError(t.getId(), OwhTransferStatus.IN_TRANSIT, e.getMessage());
            }
        }
    }

    /** 在途、调入海外仓：入库单还是草稿的重推；已推送的同步收货；入库单收货完成且 ERP 已签收后为已收货 */
    private void syncInbound(EcomOwhTransfer t) {
        if (t.getInboundId() == null) {
            return;
        }
        EcomOwhInbound in = inboundService.detail(t.getInboundId());
        if (in.getStatus() == OwhInboundStatus.CANCELLED) {
            // 入库单已在服务商处取消 / 作废：由同一张在途调拨单重新生成入库单并推送
            Long ib = inboundService.createFrom(new InboundCreateRequest(OwhInboundSource.TRANSFER, t.getTransferDocId()), false);
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getInboundId, ib).eq(EcomOwhTransfer::getId, t.getId()));
            inboundService.push(ib);
        } else if (in.getStatus() == OwhInboundStatus.DRAFT) {
            inboundService.push(in.getId());
        } else if (in.getStatus() != OwhInboundStatus.RECEIVED || in.getErpReceived() == null || in.getErpReceived() == 0) {
            inboundService.sync(in.getId());
        }
        refreshFromInbound(t.getId());
    }

    /** 调入海外仓的入库单 ERP 签收后，对应的调拨单为已收货 */
    @org.springframework.context.event.EventListener
    public void onInboundReceived(EcomOwhInboundService.InboundReceivedEvent e) {
        for (EcomOwhTransfer t : transferMapper.selectList(Wrappers.<EcomOwhTransfer>lambdaQuery().eq(EcomOwhTransfer::getInboundId, e.inboundId())
                .eq(EcomOwhTransfer::getStatus, OwhTransferStatus.IN_TRANSIT))) {
            refreshFromInbound(t.getId());
        }
    }

    /** 入库单已收货（ERP 已签收）时调拨单为已收货（内部，入库单同步后调用） */
    public void refreshFromInbound(Long id) {
        EcomOwhTransfer t = detail(id);
        if (t.getStatus() != OwhTransferStatus.IN_TRANSIT || t.getInboundId() == null) {
            return;
        }
        EcomOwhInbound in = inboundService.detail(t.getInboundId());
        if (in.getStatus() == OwhInboundStatus.RECEIVED && in.getErpReceived() != null && in.getErpReceived() == 1) {
            transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getStatus, OwhTransferStatus.RECEIVED)
                    .set(EcomOwhTransfer::getReceiveTime, in.getReceiveTime() == null ? LocalDateTime.now() : in.getReceiveTime())
                    .set(EcomOwhTransfer::getErrorMsg, null).eq(EcomOwhTransfer::getId, id));
        }
    }

    /** 确认收货（调入仓是本地仓），全部收到 */
    @Transactional
    public void receive(Long id, LocalDate date) {
        receive(id, date, null, null);
    }

    /**
     * 确认收货（调入仓是本地仓）：调拨收货，在途转为本地仓可用；填写了各物料实收数量且与调拨数量不一致时按实收收货——
     * 整单收货后短少的差异出库（调出方损耗，待处理）、溢收的其他入库，差异逐物料记录原因待处理
     *
     * @param actual 物料 → 实收数量，为空全部收到
     */
    @Transactional
    public void receive(Long id, LocalDate date, Map<Long, BigDecimal> actual, String reason) {
        EcomOwhTransfer t = transferMapper.selectForUpdate(id);
        if (t == null) {
            throw new BizException("ecom.error.owh.transferNotFound");
        }
        if (t.getStatus() != OwhTransferStatus.IN_TRANSIT || t.getToMappingId() != null) {
            throw new BizException("ecom.error.owh.transferNotReceivable", t.getTransferNo());
        }
        LocalDate d = date == null ? LocalDate.now() : date;
        if (t.getShipTime() != null && d.isBefore(t.getShipTime().toLocalDate())) {
            d = t.getShipTime().toLocalDate();
        }
        stockDocService.receiveBySource(t.getTransferDocId(), d);
        if (actual != null && !actual.isEmpty()) {
            List<EcomOwhDiffService.Line> lines = new ArrayList<>();
            for (EcomOwhTransferItem it : itemMapper.selectByTransfer(id)) {
                lines.add(new EcomOwhDiffService.Line(it.getMaterialId(), it.getMaterialCode(), it.getQty(), actual.getOrDefault(it.getMaterialId(), it.getQty())));
            }
            diffService.record(new EcomOwhDiffService.Source(OwhDiffSource.TRANSFER, id, t.getTransferNo(), t.getTransferDocNo(), null, t.getToWarehouseId()),
                    lines, d, true);
            if (StringUtils.hasText(reason)) {
                diffService.noteReason(OwhDiffSource.TRANSFER, id, reason.trim());
            }
        }
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getStatus, OwhTransferStatus.RECEIVED)
                .set(EcomOwhTransfer::getReceiveTime, d.atTime(LocalDateTime.now().toLocalTime())).eq(EcomOwhTransfer::getId, id));
    }

    /**
     * 取消：草稿直接取消；调出仓处理中的取消调出服务商的出库单（服务商已开始作业时为截单，状态保持调出仓处理中，之后同步结果）
     *
     * @return 取消后的状态
     */
    public OwhTransferStatus cancel(Long id) {
        EcomOwhTransfer t = detail(id);
        if (t.getStatus() == OwhTransferStatus.DRAFT) {
            cancelDraft(id);
            return OwhTransferStatus.CANCELLED;
        }
        if (t.getStatus() != OwhTransferStatus.OUT_PUSHED) {
            throw new BizException("ecom.error.owh.transferNotCancellable", t.getTransferNo());
        }
        claimProcessing(t, ProcessingStep.VERIFY_CANCEL);
        ProcessingOrder order;
        try {
            order = processingOrder(t, OrderQuery.BEFORE_CANCEL);
            claimProcessing(t, ProcessingStep.SEND_CANCEL);
        } catch (RuntimeException e) {
            releaseProcessing(t, null);
            throw e;
        }
        try {
            boolean done = order.connector().cancelTransferOut(order.context(), t.getOwhOutNo(), t.getTransferNo(), order.code());
            updateProcessing(t, Wrappers.<EcomOwhTransfer>lambdaUpdate()
                    .set(done, EcomOwhTransfer::getStatus, OwhTransferStatus.CANCELLED)
                    .set(EcomOwhTransfer::getPushToken, done ? null : INTERCEPTING)
                    .set(EcomOwhTransfer::getErrorMsg, done ? null : Messages.get("ecom.text.owh.transferIntercepting")));
            return done ? OwhTransferStatus.CANCELLED : OwhTransferStatus.OUT_PUSHED;
        } catch (RuntimeException e) {
            releaseProcessing(t, CHECK_CANCEL);
            throw e;
        }
    }

    private void setStatus(Long id, OwhTransferStatus status) {
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getStatus, status).eq(EcomOwhTransfer::getId, id));
    }

    private void recordError(Long id, OwhTransferStatus expected, String message) {
        transferMapper.update(Wrappers.<EcomOwhTransfer>lambdaUpdate().set(EcomOwhTransfer::getErrorMsg, EcomOwhSupport.abbreviate(message))
                .set(EcomOwhTransfer::getSyncTime, LocalDateTime.now()).eq(EcomOwhTransfer::getId, id).eq(EcomOwhTransfer::getStatus, expected)
                .isNull(EcomOwhTransfer::getPushToken));
    }

    private static String firstText(String... values) {
        for (String v : values) {
            if (StringUtils.hasText(v)) {
                return v.trim();
            }
        }
        return null;
    }
}
