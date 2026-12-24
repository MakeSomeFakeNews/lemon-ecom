package com.lemon.erp.modules.ecom.freight.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.tenant.TenantContext;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfq;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfqSupplier;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightQuoteMapper;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightRfqMapper;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightRfqSupplierMapper;
import com.lemon.erp.modules.ecom.freight.model.FreightQuoteSource;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqStatus;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 物流商免登录报价：只凭链接中的令牌确定租户、询价单和物流商，所有读写都限定在该物流商自己的数据内。
 * 令牌格式不对、不存在、过期、已撤销、租户停用一律返回同样的提示，不泄露具体原因
 */
@Service
@RequiredArgsConstructor
public class EcomFreightPortalService {

    private static final String CARGO_NATURE_DICT = "ecom_cargo_nature";

    private final EcomFreightRfqMapper rfqMapper;
    private final EcomFreightRfqSupplierMapper supplierMapper;
    private final EcomFreightQuoteMapper quoteMapper;
    private final EcomFreightQuoteService quoteService;
    private final DictLookup dictLookup;

    /** 查看询价内容与自己已提交的报价 */
    @Transactional
    public FreightViews.PublicRfq view(String token) {
        return withToken(token, ref -> {
            EcomFreightRfq r = rfqMapper.selectById(ref.rfqId());
            EcomFreightRfqSupplier s = supplierMapper.selectById(ref.rfqSupplierId());
            if (r == null || s == null) {
                throw invalid();
            }
            supplierMapper.update(Wrappers.<EcomFreightRfqSupplier>lambdaUpdate().set(EcomFreightRfqSupplier::getLastViewTime, LocalDateTime.now())
                    .eq(EcomFreightRfqSupplier::getId, s.getId()));
            return toPublic(r, s);
        });
    }

    /** 提交 / 修改报价：截止前整体替换自己的报价 */
    @Transactional
    public void submit(String token, List<FreightRequests.Quote> quotes) {
        withToken(token, ref -> {
            EcomFreightRfq r = rfqMapper.lockById(ref.rfqId());
            EcomFreightRfqSupplier s = supplierMapper.selectById(ref.rfqSupplierId());
            if (r == null || s == null) {
                throw invalid();
            }
            if (!editable(r)) {
                throw new BizException("ecom.error.freight.quoteClosed");
            }
            quoteService.replace(s, FreightQuoteSource.PORTAL, FreightTokens.hash(token), quotes);
            return null;
        });
    }

    /** 按令牌进入所属租户执行；访问者即使带着登录状态，也不受其店铺权限影响 */
    private <T> T withToken(String token, Function<FreightViews.TokenRef, T> action) {
        FreightViews.TokenRef ref = FreightTokens.wellFormed(token) ? supplierMapper.selectByToken(FreightTokens.hash(token), LocalDateTime.now()) : null;
        if (ref == null) {
            throw invalid();
        }
        return TenantContext.callAs(ref.tenantId(), () -> EcomStoreScope.unrestricted(() -> action.apply(ref)));
    }

    private static BizException invalid() {
        return new BizException("ecom.error.freight.linkInvalid");
    }

    private static boolean editable(EcomFreightRfq r) {
        return r.getStatus() == FreightRfqStatus.INQUIRING && r.getDeadline().isAfter(LocalDateTime.now());
    }

    private FreightViews.PublicRfq toPublic(EcomFreightRfq r, EcomFreightRfqSupplier s) {
        Map<String, String> natures = dictLookup.options(CARGO_NATURE_DICT);
        List<FreightViews.Option> cargo = r.getCargoNature() == null ? List.of() : Arrays.stream(r.getCargoNature().split(","))
                .map(v -> new FreightViews.Option(v, natures.getOrDefault(v, v))).toList();
        List<FreightViews.Option> modes = dictLookup.options(EcomConstants.TRANSPORT_MODE_DICT).entrySet().stream()
                .map(e -> new FreightViews.Option(e.getKey(), e.getValue())).toList();
        // 内部代录的报价可能带有内部备注，不显示给物流商
        List<FreightViews.PublicQuote> quotes = quoteMapper.selectList(Wrappers.<EcomFreightQuote>lambdaQuery()
                        .eq(EcomFreightQuote::getRfqSupplierId, s.getId()).eq(EcomFreightQuote::getSource, FreightQuoteSource.PORTAL)
                        .orderByAsc(EcomFreightQuote::getId)).stream().map(FreightViews.PublicQuote::of).toList();
        return new FreightViews.PublicRfq(r.getRfqNo(), s.getSupplierName(), r.getShipFrom(), r.getDestCountry(), r.getDestWarehouse(), r.getDestPostcode(),
                r.getBoxCount(), r.getWeight(), r.getVolume(), r.getVolumeDivisor(), cargo, r.getCargoDesc(), r.getExpectDays(), r.getReadyDate(),
                r.getNote(), r.getDeadline(), editable(r), FreightRequests.MAX_QUOTES, modes, quoteService.currencies(), quotes);
    }
}
