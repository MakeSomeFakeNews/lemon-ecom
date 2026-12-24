package com.lemon.erp.modules.ecom.vat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatProfile;
import com.lemon.erp.modules.ecom.vat.mapper.EcomVatProfileMapper;
import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 卖家 VAT 信息：按站点（可细分到店铺）维护税号、开票抬头与发票号前缀，开票时在行锁中取连续的流水号
 */
@Service
@RequiredArgsConstructor
public class VatProfileService {

    private final EcomVatProfileMapper profileMapper;
    private final EcomStoreService storeService;
    private final DictLookup dictLookup;

    public List<EcomVatProfile> list() {
        return profileMapper.selectViews();
    }

    public EcomVatProfile get(Long id) {
        return EcomStoreScope.require(() -> profileMapper.selectById(id), "ecom.error.vat.profileNotFound");
    }

    @Transactional
    public Long create(EcomVatProfile p) {
        p.setId(null);
        normalize(p, null);
        profileMapper.insert(p);
        return p.getId();
    }

    /** 修改：流水号只能往大改，避免发票号重复 */
    @Transactional
    public void update(Long id, EcomVatProfile p) {
        get(id);
        EcomVatProfile old = profileMapper.selectForUpdate(id);
        normalize(p, id);
        if (p.getInvoicePrefix().equals(old.getInvoicePrefix()) && p.getInvoiceSeq() < old.getInvoiceSeq()
                || p.getCreditPrefix().equals(old.getCreditPrefix()) && p.getCreditSeq() < old.getCreditSeq()) {
            throw new BizException("ecom.error.vat.seqDecrease");
        }
        p.setId(id);
        profileMapper.updateById(p);
        profileMapper.update(Wrappers.<EcomVatProfile>lambdaUpdate().set(EcomVatProfile::getStoreId, p.getStoreId())
                .set(EcomVatProfile::getNote, p.getNote()).eq(EcomVatProfile::getId, id));
    }

    public void delete(Long id) {
        get(id);
        profileMapper.deleteById(id);
    }

    private void normalize(EcomVatProfile p, Long id) {
        dictLookup.check(EcomConstants.MARKETPLACE_DICT, p.getMarketplace(), "ecom.label.marketplace");
        if (p.getStoreId() != null) {
            EcomStore store = storeService.get(p.getStoreId());
            if (!p.getMarketplace().equals(store.getMarketplace())) {
                throw new BizException("ecom.error.vat.storeMarketplace", store.getName(), store.getMarketplace());
            }
        }
        p.setVatNo(p.getVatNo().trim().toUpperCase(Locale.ROOT));
        if (p.getStatus() == null) p.setStatus(EnableStatus.ENABLED);
        if (p.getInvoiceSeq() == null) p.setInvoiceSeq(0);
        if (p.getCreditSeq() == null) p.setCreditSeq(0);
        if (p.getInvoicePrefix().equals(p.getCreditPrefix())) {
            throw new BizException("ecom.error.vat.prefixSame");
        }
        // 站点 + 店铺只有一份；前缀不能与其他税号信息相同，否则各自取号会重复
        EcomStoreScope.unrestricted(() -> {
            for (EcomVatProfile o : profileMapper.selectList(Wrappers.<EcomVatProfile>lambdaQuery().ne(id != null, EcomVatProfile::getId, id))) {
                if (o.getMarketplace().equals(p.getMarketplace()) && java.util.Objects.equals(o.getStoreId(), p.getStoreId())) {
                    throw new BizException("ecom.error.vat.profileExists", p.getMarketplace());
                }
                for (String prefix : List.of(p.getInvoicePrefix(), p.getCreditPrefix())) {
                    if (prefix.equals(o.getInvoicePrefix()) || prefix.equals(o.getCreditPrefix())) {
                        throw new BizException("ecom.error.vat.prefixUsed", prefix);
                    }
                }
            }
            return null;
        });
    }

    /** 店铺适用的税号信息：店铺自己的优先，其次站点通用的 */
    public EcomVatProfile resolve(EcomStore store) {
        return EcomStoreScope.unrestricted(() -> profileMapper.selectList(Wrappers.<EcomVatProfile>lambdaQuery()
                        .eq(EcomVatProfile::getMarketplace, store.getMarketplace()).eq(EcomVatProfile::getStatus, EnableStatus.ENABLED)
                        .and(w -> w.isNull(EcomVatProfile::getStoreId).or().eq(EcomVatProfile::getStoreId, store.getId()))).stream()
                .min(Comparator.comparing((EcomVatProfile p) -> p.getStoreId() == null))
                .orElseThrow(() -> new BizException("ecom.error.vat.profileMissing", store.getMarketplace())));
    }

    /** 取下一个发票号（必须在开票的事务中调用：行锁保持到发票写入后，回滚时流水一起回退，不断号） */
    String nextNo(Long profileId, VatInvoiceType type) {
        EcomVatProfile p = EcomStoreScope.unrestricted(() -> profileMapper.selectForUpdate(profileId));
        boolean credit = type == VatInvoiceType.CREDIT_NOTE;
        int seq = (credit ? p.getCreditSeq() : p.getInvoiceSeq()) + 1;
        EcomStoreScope.unrestricted(() -> profileMapper.update(Wrappers.<EcomVatProfile>lambdaUpdate()
                .set(credit, EcomVatProfile::getCreditSeq, seq).set(!credit, EcomVatProfile::getInvoiceSeq, seq).eq(EcomVatProfile::getId, profileId)));
        return (credit ? p.getCreditPrefix() : p.getInvoicePrefix()) + String.format(Locale.ROOT, "%06d", seq);
    }
}
