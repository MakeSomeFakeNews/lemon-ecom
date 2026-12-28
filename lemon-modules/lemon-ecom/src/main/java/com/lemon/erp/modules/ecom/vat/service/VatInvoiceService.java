package com.lemon.erp.modules.ecom.vat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomReturn;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomReturnMapper;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.TaxType;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomOrderTax;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.service.EcomTx;
import com.lemon.erp.modules.ecom.vat.dto.VatRequests;
import com.lemon.erp.modules.ecom.vat.dto.VatViews;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatProfile;
import com.lemon.erp.modules.ecom.vat.mapper.EcomVatInvoiceMapper;
import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import com.lemon.erp.modules.ecom.vat.model.VatUploadStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * VAT 发票：按已发货的订单开票，退款开贷项发票。金额、税率取订单上已有的税务字段（税种、税率、是否平台代扣代缴）——
 * 平台代扣代缴的由平台开票，这里不开；同一订单只开一张发票，贷项合计不能超过发票金额。
 * 发票号在开票事务中取连续流水；PDF 在事务之后生成，失败时下载或上传时补生成
 */
@Service
@RequiredArgsConstructor
public class VatInvoiceService {

    private static final int DESCRIPTION_MAX = 200;

    private final EcomVatInvoiceMapper invoiceMapper;
    private final VatProfileService profileService;
    private final VatInvoicePdf invoicePdf;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper orderItemMapper;
    private final EcomReturnMapper returnMapper;
    private final EcomStoreService storeService;
    private final EcomTx tx;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomVatInvoice> page(long current, long size, VatRequests.Query q) {
        Page<EcomVatInvoice> page = Page.of(current, size);
        invoiceMapper.selectPageList(page, q);
        return PageResult.of(page);
    }

    public PageResult<VatViews.PendingOrder> pending(long current, long size, Long storeId, String keyword, LocalDate from, LocalDate to) {
        Page<VatViews.PendingOrder> page = Page.of(current, size);
        invoiceMapper.selectPending(page, storeId, StringUtils.hasText(keyword) ? keyword.trim() : null, from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay());
        return PageResult.of(page);
    }

    public EcomVatInvoice detail(Long id) {
        EcomVatInvoice i = EcomStoreScope.require(() -> invoiceMapper.selectDetail(id), "ecom.error.vat.invoiceNotFound");
        i.setLines(HttpJson.MAPPER.readValue(i.getLinesJson(), new TypeReference<List<VatViews.Line>>() {
        }));
        return i;
    }

    /** 发票 PDF（第一次生成后存档，之后返回同一份） */
    public byte[] pdf(Long id) {
        return invoicePdf.read(detail(id));
    }

    // ---------------------------------------------------------------- 开票

    /**
     * 批量按订单开票，逐单一个事务
     *
     * @return 订单号 → 失败原因
     */
    public Map<String, String> generate(VatRequests.Generate req) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long orderId : req.orderIds()) {
            EcomOrder o = orderMapper.selectById(orderId);
            String no = o == null ? String.valueOf(orderId) : o.getPlatformOrderNo();
            try {
                Long id = tx.call(() -> issue(orderId, req.upload()));
                invoicePdf.read(detail(id));
            } catch (BizException e) {
                failures.put(no, e.getMessage());
            }
        }
        return failures;
    }

    private Long issue(Long orderId, boolean upload) {
        // 锁定订单后再检查是否已开票（读已提交，能看到其他请求刚提交的发票）
        EcomOrder o = orderMapper.selectByIdsForUpdate(List.of(orderId)).stream().findFirst()
                .orElseThrow(() -> new BizException("ecom.error.orderNotFound"));
        check(o);
        EcomStore store = storeService.get(o.getStoreId());
        EcomVatProfile profile = profileService.resolve(store);
        if (EcomStoreScope.unrestricted(() -> invoiceMapper.exists(Wrappers.<EcomVatInvoice>lambdaQuery().eq(EcomVatInvoice::getOrderId, orderId)
                .eq(EcomVatInvoice::getInvoiceType, VatInvoiceType.INVOICE)))) {
            throw new BizException("ecom.error.vat.invoiceExists", o.getPlatformOrderNo());
        }
        EcomVatInvoice i = new EcomVatInvoice();
        i.setInvoiceNo(profileService.nextNo(profile.getId(), VatInvoiceType.INVOICE));
        i.setUniqKey("O:" + orderId);
        i.setInvoiceType(VatInvoiceType.INVOICE);
        i.setStoreId(store.getId());
        i.setOrderId(orderId);
        i.setPlatformOrderNo(o.getPlatformOrderNo());
        i.setMarketplace(store.getMarketplace());
        i.setSellerName(profile.getLegalName());
        i.setSellerVatNo(profile.getVatNo());
        i.setSellerAddress(profile.getAddress());
        i.setNote(profile.getNote());
        i.setBuyerName(StringUtils.hasText(o.getShipName()) ? o.getShipName() : o.getBuyerName());
        i.setBuyerAddress(cut(Stream.of(o.getShipAddress(), o.getShipPostcode(), o.getShipCity(), o.getShipState(), o.getShipCountry())
                .filter(StringUtils::hasText).map(String::trim).collect(Collectors.joining(", ")), 500));
        i.setBuyerCountry(o.getShipCountry());
        i.setCurrency(o.getCurrency());
        BigDecimal gross = Decimals.money(o.getTotalAmount());
        BigDecimal vat = vatOf(o);
        i.setGrossAmount(gross);
        i.setVatAmount(vat);
        i.setNetAmount(gross.subtract(vat));
        i.setVatRate(Decimals.nz(o.getVatRate()));
        i.setInvoiceDate(LocalDate.now());
        i.setLinesJson(HttpJson.MAPPER.writeValueAsString(lines(orderItemMapper.selectByOrderId(orderId), gross, vat)));
        i.setUploadStatus(upload && uploadable(store) ? VatUploadStatus.PENDING : VatUploadStatus.NONE);
        i.setNextTime(i.getUploadStatus() == VatUploadStatus.PENDING ? java.time.LocalDateTime.now().minusSeconds(1) : null);
        i.setPollCount(0);
        i.setCreateBy(SecurityUtils.getUserIdOrNull());
        invoiceMapper.insert(i);
        return i.getId();
    }

    private static void check(EcomOrder o) {
        if (o.getStatus() != EcomOrderStatus.SHIPPED) {
            throw new BizException("ecom.error.vat.orderNotShipped", o.getPlatformOrderNo());
        }
        if (o.getTaxType() == null || o.getTaxType() == TaxType.SALES_TAX) {
            throw new BizException("ecom.error.vat.orderNoVat", o.getPlatformOrderNo());
        }
        if (Integer.valueOf(1).equals(o.getTaxFacilitator())) {
            throw new BizException("ecom.error.vat.facilitator", o.getPlatformOrderNo());
        }
        if (Decimals.nz(o.getTotalAmount()).signum() <= 0) {
            throw new BizException("ecom.error.vat.amountZero", o.getPlatformOrderNo());
        }
    }

    /** 整单的税额：口径同订单税务（{@link EcomOrderTax}），不扣退款（退款另开贷项发票） */
    static BigDecimal vatOf(EcomOrder o) {
        EcomOrder full = new EcomOrder();
        full.setTaxType(o.getTaxType());
        full.setVatRate(o.getVatRate());
        full.setTaxFacilitator(0);
        full.setTotalAmount(o.getTotalAmount());
        full.setTaxAmount(o.getTaxAmount());
        EcomOrderTax.apply(full);
        return Decimals.money(full.getVatAmount());
    }

    /** 明细：价税合计按各行（商品 + 运费 + 税 − 优惠）的比例分摊，尾差放在最后一行，合计与发票金额一致 */
    static List<VatViews.Line> lines(List<EcomOrderItem> items, BigDecimal gross, BigDecimal vat) {
        List<BigDecimal> weights = items.stream().map(i -> Decimals.nz(i.getAmount()).add(Decimals.nz(i.getShipping())).add(Decimals.nz(i.getTax()))
                .subtract(Decimals.nz(i.getDiscount())).max(BigDecimal.ZERO)).toList();
        BigDecimal total = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<VatViews.Line> out = new ArrayList<>();
        BigDecimal restGross = gross;
        BigDecimal restVat = vat;
        for (int k = 0; k < items.size(); k++) {
            EcomOrderItem it = items.get(k);
            boolean last = k == items.size() - 1;
            BigDecimal share = total.signum() > 0 ? weights.get(k).divide(total, 10, RoundingMode.HALF_UP)
                    : BigDecimal.ONE.divide(BigDecimal.valueOf(items.size()), 10, RoundingMode.HALF_UP);
            BigDecimal g = last ? restGross : Decimals.money(gross.multiply(share));
            BigDecimal v = last ? restVat : Decimals.money(vat.multiply(share));
            restGross = restGross.subtract(g);
            restVat = restVat.subtract(v);
            out.add(new VatViews.Line(cut(StringUtils.hasText(it.getTitle()) ? it.getTitle().trim() : it.getSellerSku(), DESCRIPTION_MAX), it.getSellerSku(),
                    it.getQty(), g.subtract(v), v, g));
        }
        return out;
    }

    // ---------------------------------------------------------------- 贷项发票

    /** 开贷项发票，税额按原发票比例计算 */
    public Long credit(VatRequests.Credit req) {
        EcomVatInvoice origin = detail(req.invoiceId());
        if (origin.getInvoiceType() != VatInvoiceType.INVOICE) {
            throw new BizException("ecom.error.vat.creditOfCredit");
        }
        Long id = tx.call(() -> issueCredit(origin, req));
        invoicePdf.read(detail(id));
        return id;
    }

    private Long issueCredit(EcomVatInvoice origin, VatRequests.Credit req) {
        EcomVatProfile profile = profileService.resolve(storeService.get(origin.getStoreId()));
        if (!profile.getVatNo().equals(origin.getSellerVatNo())) {
            throw new BizException("ecom.error.vat.vatNoChanged", origin.getSellerVatNo());
        }
        // 锁定订单，同一发票的贷项逐个计算剩余金额
        orderMapper.selectByIdsForUpdate(List.of(origin.getOrderId()));
        BigDecimal amount = Decimals.money(req.amount());
        BigDecimal credited = EcomStoreScope.unrestricted(() -> invoiceMapper.sumCredited(origin.getId()));
        BigDecimal rest = origin.getGrossAmount().subtract(credited);
        if (amount.compareTo(rest) > 0) {
            throw new BizException("ecom.error.vat.creditExceeds", origin.getInvoiceNo(), rest.toPlainString());
        }
        if (req.returnId() != null) {
            EcomReturn r = returnMapper.selectById(req.returnId());
            if (r == null || !origin.getOrderId().equals(r.getOrderId())) {
                throw new BizException("ecom.error.vat.returnMismatch");
            }
            if (EcomStoreScope.unrestricted(() -> invoiceMapper.exists(Wrappers.<EcomVatInvoice>lambdaQuery().eq(EcomVatInvoice::getReturnId, req.returnId())))) {
                throw new BizException("ecom.error.vat.returnCredited", r.getDocNo());
            }
        }
        // 税额按累计已贷比例计算后减去已贷税额：分次贷记也与原发票税额一致，全部贷完时正好结清
        BigDecimal creditedVat = EcomStoreScope.unrestricted(() -> invoiceMapper.sumCreditedVat(origin.getId()));
        BigDecimal vat = Decimals.money(origin.getVatAmount().multiply(credited.add(amount)).divide(origin.getGrossAmount(), 6, RoundingMode.HALF_UP))
                .subtract(creditedVat).max(BigDecimal.ZERO).min(amount);
        EcomVatInvoice c = new EcomVatInvoice();
        c.setInvoiceNo(profileService.nextNo(profile.getId(), VatInvoiceType.CREDIT_NOTE));
        c.setUniqKey(req.returnId() == null ? null : "R:" + req.returnId());
        c.setInvoiceType(VatInvoiceType.CREDIT_NOTE);
        c.setStoreId(origin.getStoreId());
        c.setOrderId(origin.getOrderId());
        c.setPlatformOrderNo(origin.getPlatformOrderNo());
        c.setOriginId(origin.getId());
        c.setReturnId(req.returnId());
        c.setMarketplace(origin.getMarketplace());
        c.setSellerName(origin.getSellerName());
        c.setSellerVatNo(origin.getSellerVatNo());
        c.setSellerAddress(origin.getSellerAddress());
        c.setBuyerName(origin.getBuyerName());
        c.setBuyerAddress(origin.getBuyerAddress());
        c.setBuyerCountry(origin.getBuyerCountry());
        c.setBuyerVatNo(origin.getBuyerVatNo());
        c.setCurrency(origin.getCurrency());
        c.setVatRate(origin.getVatRate());
        c.setGrossAmount(amount);
        c.setVatAmount(vat);
        c.setNetAmount(amount.subtract(vat));
        c.setInvoiceDate(LocalDate.now());
        c.setReason(StringUtils.hasText(req.reason()) ? req.reason().trim() : null);
        c.setNote(origin.getNote());
        // 发票内容固定为英文，面向买家和税务机关
        c.setLinesJson(HttpJson.MAPPER.writeValueAsString(List.of(new VatViews.Line("Refund for invoice " + origin.getInvoiceNo(), null, BigDecimal.ONE,
                amount.subtract(vat), vat, amount))));
        c.setTransactionId(StringUtils.hasText(req.transactionId()) ? req.transactionId().trim() : null);
        c.setUploadStatus(VatUploadStatus.NONE);
        c.setPollCount(0);
        c.setCreateBy(SecurityUtils.getUserIdOrNull());
        invoiceMapper.insert(c);
        return c.getId();
    }

    /** 补充贷项发票的亚马逊交易号（上传前） */
    public void supplement(Long id, VatRequests.Supplement req) {
        EcomVatInvoice i = detail(id);
        if (i.getUploadStatus() == VatUploadStatus.SUBMITTED || i.getUploadStatus() == VatUploadStatus.DONE) {
            throw new BizException("ecom.error.vat.alreadyUploaded", i.getInvoiceNo());
        }
        invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate()
                .set(EcomVatInvoice::getTransactionId, StringUtils.hasText(req.transactionId()) ? req.transactionId().trim() : null)
                .eq(EcomVatInvoice::getId, id));
    }

    /** 可以上传到亚马逊：有授权的亚马逊欧洲站店铺（UPLOAD_VAT_INVOICE 只在欧洲站可用） */
    boolean uploadable(EcomStore store) {
        return store.getPlatform() == EcomPlatform.AMAZON && !store.demoStore() && "EU".equalsIgnoreCase(storeService.credentials(store).get("region"));
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
