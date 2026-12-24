package com.lemon.erp.modules.ecom.transparency.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.message.MessageCategory;
import com.lemon.erp.framework.message.MessageSender;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.mapper.EcomListingMapper;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.transparency.dto.TransparencyRequests;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencyBatch;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencyCode;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencySku;
import com.lemon.erp.modules.ecom.transparency.mapper.EcomTransparencyBatchMapper;
import com.lemon.erp.modules.ecom.transparency.mapper.EcomTransparencyCodeMapper;
import com.lemon.erp.modules.ecom.transparency.mapper.EcomTransparencySkuMapper;
import com.lemon.erp.modules.ecom.transparency.model.TransparencyBatchType;
import com.lemon.erp.modules.ecom.transparency.model.TransparencyCodeStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 亚马逊透明计划（Transparency）：登记加入计划的 SKU，导入从亚马逊下载的透明码，按数量分配并打印标签。
 * <p>
 * 公开的 SP-API 没有申请、下载透明码的接口（只在订单、购买面单接口中可以提交或查看已贴的码），因此码由人工从亚马逊透明计划后台下载后导入。
 * 防止重复使用：码在租户内唯一，重复导入的跳过；分配时锁定 SKU，码从可用变为已使用后不会再次分配，补打只能按原批次重印同一批码
 */
@Service
@RequiredArgsConstructor
public class TransparencyService {

    static final String PRINT_PERM = "ecom:transparency:print";
    private static final int CHUNK = 500;
    private static final int SAMPLES = 5;
    private static final int RECENT_BATCHES = 50;

    private final EcomTransparencySkuMapper skuMapper;
    private final EcomTransparencyCodeMapper codeMapper;
    private final EcomTransparencyBatchMapper batchMapper;
    private final EcomListingMapper listingMapper;
    private final FbaSupport support;
    private final MessageSender messageSender;

    // ---------------------------------------------------------------- SKU

    public PageResult<EcomTransparencySku> page(long current, long size, Long storeId, String keyword, boolean lowOnly) {
        Page<EcomTransparencySku> page = Page.of(current, size);
        skuMapper.selectPageList(page, storeId, StringUtils.hasText(keyword) ? keyword.trim() : null, lowOnly);
        return PageResult.of(page);
    }

    private EcomTransparencySku get(Long id) {
        return EcomStoreScope.require(() -> skuMapper.selectById(id), "ecom.error.transparency.skuNotFound");
    }

    public Long create(TransparencyRequests.SkuSave req) {
        EcomListing l = EcomStoreScope.require(() -> listingMapper.selectById(req.listingId()), "ecom.error.listingNotFound");
        support.amazonStore(l.getStoreId());
        if (skuMapper.exists(Wrappers.<EcomTransparencySku>lambdaQuery().eq(EcomTransparencySku::getStoreId, l.getStoreId())
                .eq(EcomTransparencySku::getSellerSku, l.getSellerSku()))) {
            throw new BizException("ecom.error.transparency.skuExists", l.getSellerSku());
        }
        EcomTransparencySku s = new EcomTransparencySku();
        s.setStoreId(l.getStoreId());
        s.setListingId(l.getId());
        s.setSellerSku(l.getSellerSku());
        s.setAsin(l.getPlatformItemId());
        s.setGtin(StringUtils.hasText(req.gtin()) ? req.gtin() : null);
        s.setWarnQty(req.warnQty() == null ? 0 : req.warnQty());
        s.setStatus(req.status() == null ? EnableStatus.ENABLED : req.status());
        s.setRemark(req.remark());
        skuMapper.insert(s);
        return s.getId();
    }

    public void update(Long id, TransparencyRequests.SkuSave req) {
        get(id);
        skuMapper.update(Wrappers.<EcomTransparencySku>lambdaUpdate().set(EcomTransparencySku::getGtin, StringUtils.hasText(req.gtin()) ? req.gtin() : null)
                .set(EcomTransparencySku::getWarnQty, req.warnQty() == null ? 0 : req.warnQty())
                .set(req.status() != null, EcomTransparencySku::getStatus, req.status()).set(EcomTransparencySku::getRemark, req.remark())
                .eq(EcomTransparencySku::getId, id));
    }

    /** 已导入过透明码的不能删除（保留使用记录），可以停用 */
    public void delete(Long id) {
        EcomTransparencySku s = get(id);
        if (codeMapper.exists(Wrappers.<EcomTransparencyCode>lambdaQuery().eq(EcomTransparencyCode::getSkuId, id))) {
            throw new BizException("ecom.error.transparency.skuHasCodes", s.getSellerSku());
        }
        skuMapper.deleteById(id);
    }

    // ---------------------------------------------------------------- 导入

    /** 导入透明码：格式不正确、GTIN 不一致、已存在（含其他 SKU 的）的跳过并计数 */
    @Transactional
    public TransparencyRequests.ImportResult importCodes(TransparencyRequests.Import req) {
        EcomTransparencySku sku = get(req.skuId());
        // 同一 SKU 的导入、分配依次进行
        skuMapper.selectForUpdate(sku.getId());
        // 数据库的唯一约束不区分大小写，去重时也忽略大小写：小写 → 原码
        Map<String, String> codes = new LinkedHashMap<>();
        int invalid = 0;
        int duplicated = 0;
        List<String> samples = new ArrayList<>();
        for (String raw : req.codes()) {
            String code = TransparencyCodes.normalize(raw);
            if (code == null || TransparencyCodes.gtinMismatch(code, sku.getGtin())) {
                invalid++;
                if (samples.size() < SAMPLES) {
                    samples.add(raw == null ? "" : raw.length() <= 60 ? raw : raw.substring(0, 60));
                }
            } else if (codes.putIfAbsent(code.toLowerCase(Locale.ROOT), code) != null) {
                duplicated++;
            }
        }
        List<String> all = new ArrayList<>(codes.values());
        Set<String> existing = new HashSet<>();
        for (int i = 0; i < all.size(); i += CHUNK) {
            List<String> chunk = all.subList(i, Math.min(all.size(), i + CHUNK));
            // 唯一性要看全部店铺的码
            EcomStoreScope.unrestricted(() -> codeMapper.selectExisting(chunk)).forEach(c -> existing.add(c.toLowerCase(Locale.ROOT)));
        }
        List<String> fresh = all.stream().filter(c -> !existing.contains(c.toLowerCase(Locale.ROOT))).toList();
        duplicated += all.size() - fresh.size();
        if (!fresh.isEmpty()) {
            Long batchId = newBatch(sku, TransparencyBatchType.IMPORT, fresh.size(), req.fileName());
            List<EcomTransparencyCode> rows = fresh.stream().map(c -> {
                EcomTransparencyCode r = new EcomTransparencyCode();
                r.setSkuId(sku.getId());
                r.setStoreId(sku.getStoreId());
                r.setCode(c);
                r.setStatus(TransparencyCodeStatus.AVAILABLE);
                r.setImportBatchId(batchId);
                return r;
            }).toList();
            for (int i = 0; i < rows.size(); i += CHUNK) {
                codeMapper.insertBatch(rows.subList(i, Math.min(rows.size(), i + CHUNK)));
            }
        }
        return new TransparencyRequests.ImportResult(fresh.size(), duplicated, invalid, samples);
    }

    private Long newBatch(EcomTransparencySku sku, TransparencyBatchType type, int qty, String remark) {
        EcomTransparencyBatch b = new EcomTransparencyBatch();
        b.setSkuId(sku.getId());
        b.setStoreId(sku.getStoreId());
        b.setBatchType(type);
        b.setQty(qty);
        b.setRemark(StringUtils.hasText(remark) ? remark.trim() : null);
        b.setPrintCount(type == TransparencyBatchType.PRINT ? 1 : 0);
        b.setCreateBy(SecurityUtils.getUserIdOrNull());
        batchMapper.insert(b);
        return b.getId();
    }

    // ---------------------------------------------------------------- 分配与打印

    /** 分配 qty 个码用于打印；余量不够时不分配 */
    @Transactional
    public TransparencyRequests.Labels allocate(TransparencyRequests.Allocate req) {
        EcomTransparencySku sku = get(req.skuId());
        if (sku.getStatus() != EnableStatus.ENABLED) {
            throw new BizException("ecom.error.transparency.skuDisabled", sku.getSellerSku());
        }
        skuMapper.selectForUpdate(sku.getId());
        List<EcomTransparencyCode> codes = codeMapper.selectAvailable(sku.getId(), req.qty());
        if (codes.size() < req.qty()) {
            throw new BizException("ecom.error.transparency.notEnough", sku.getSellerSku(), codes.size());
        }
        Long batchId = newBatch(sku, TransparencyBatchType.PRINT, req.qty(), req.remark());
        int updated = 0;
        for (int i = 0; i < codes.size(); i += CHUNK) {
            updated += codeMapper.markUsed(codes.subList(i, Math.min(codes.size(), i + CHUNK)).stream().map(EcomTransparencyCode::getId).toList(), batchId);
        }
        if (updated != codes.size()) {
            throw new BizException("ecom.error.transparency.conflict");
        }
        warn(skuMapper.selectLow().stream().filter(s -> s.getId().equals(sku.getId())).toList());
        return labels(sku, batchId, 1, codes.stream().map(EcomTransparencyCode::getCode).toList());
    }

    /** 补打一个批次：重印同一批码（已作废的除外），记录打印次数 */
    @Transactional
    public TransparencyRequests.Labels reprint(Long batchId) {
        EcomTransparencyBatch b = EcomStoreScope.require(() -> batchMapper.selectById(batchId), "ecom.error.transparency.batchNotFound");
        if (b.getBatchType() != TransparencyBatchType.PRINT) {
            throw new BizException("ecom.error.transparency.batchNotFound");
        }
        int count = (b.getPrintCount() == null ? 0 : b.getPrintCount()) + 1;
        batchMapper.update(Wrappers.<EcomTransparencyBatch>lambdaUpdate().set(EcomTransparencyBatch::getPrintCount, count).eq(EcomTransparencyBatch::getId, batchId));
        List<String> codes = codeMapper.selectList(Wrappers.<EcomTransparencyCode>lambdaQuery().eq(EcomTransparencyCode::getPrintBatchId, batchId)
                .eq(EcomTransparencyCode::getStatus, TransparencyCodeStatus.USED).orderByAsc(EcomTransparencyCode::getId)).stream().map(EcomTransparencyCode::getCode).toList();
        return labels(get(b.getSkuId()), batchId, count, codes);
    }

    private TransparencyRequests.Labels labels(EcomTransparencySku sku, Long batchId, int printCount, List<String> codes) {
        EcomListing l = listingMapper.selectById(sku.getListingId());
        return new TransparencyRequests.Labels(batchId, sku.getSellerSku(), sku.getAsin(), l == null ? null : l.getTitle(), printCount, codes);
    }

    /** SKU 最近的导入、打印批次 */
    public List<EcomTransparencyBatch> batches(Long skuId) {
        get(skuId);
        return batchMapper.selectRecent(skuId, RECENT_BATCHES);
    }

    /** 作废（标签损坏、丢失，或亚马逊侧已停用），返回作废的数量；不存在、已作废的忽略 */
    public int voidCodes(TransparencyRequests.VoidCodes req) {
        List<String> codes = req.codes().stream().map(TransparencyCodes::normalize).filter(java.util.Objects::nonNull).distinct().toList();
        return codes.isEmpty() ? 0 : codeMapper.update(Wrappers.<EcomTransparencyCode>lambdaUpdate().set(EcomTransparencyCode::getStatus, TransparencyCodeStatus.VOID)
                .in(EcomTransparencyCode::getCode, codes).ne(EcomTransparencyCode::getStatus, TransparencyCodeStatus.VOID));
    }

    // ---------------------------------------------------------------- 余量预警

    /** 定时检查余量，返回低于预警数的 SKU 数 */
    public int warnLow() {
        List<EcomTransparencySku> low = skuMapper.selectLow();
        warn(low);
        return low.size();
    }

    /** 每个 SKU 每天只提醒一次，发给可以分配打印的用户 */
    private void warn(List<EcomTransparencySku> low) {
        for (EcomTransparencySku s : low) {
            messageSender.sendToPermission(PRINT_PERM, MessageSender.Message.of(MessageCategory.ALERT, "透明码余量不足：" + s.getSellerSku(), // i18n-ignore 站内消息存库
                    s.getStoreName() + " " + s.getSellerSku() + " 剩余 " + s.getAvailableQty() + " 个，低于预警数 " + s.getWarnQty() + "，请到亚马逊透明计划后台下载后导入", // i18n-ignore 站内消息存库
                    "/ecom/transparency?keyword=" + java.net.URLEncoder.encode(s.getSellerSku(), java.nio.charset.StandardCharsets.UTF_8))
                    .dedup("ecom-transparency:" + s.getId() + ":" + LocalDate.now()));
        }
    }
}
