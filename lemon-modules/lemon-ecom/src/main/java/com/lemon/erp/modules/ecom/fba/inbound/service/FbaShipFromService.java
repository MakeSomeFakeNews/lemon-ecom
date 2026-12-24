package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Address;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaShipFrom;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaShipFromMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.wms.service.WmsWarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * FBA 发货地址：可维护多个，最多一个默认；计划提交到亚马逊时保存地址快照，之后修改、删除地址不影响已提交的计划
 */
@Service
@RequiredArgsConstructor
public class FbaShipFromService {

    private final EcomFbaShipFromMapper mapper;
    private final EcomFbaPlanMapper planMapper;
    private final WmsWarehouseService warehouseService;

    public List<EcomFbaShipFrom> list() {
        return mapper.selectList(Wrappers.<EcomFbaShipFrom>lambdaQuery().orderByDesc(EcomFbaShipFrom::getIsDefault).orderByAsc(EcomFbaShipFrom::getId));
    }

    public EcomFbaShipFrom get(Long id) {
        EcomFbaShipFrom a = id == null ? null : mapper.selectById(id);
        if (a == null) {
            throw new BizException("ecom.error.fbaIn.addressNotFound");
        }
        return a;
    }

    /** 发货仓对应的地址，没有时取默认地址，都没有时为 null */
    public EcomFbaShipFrom defaultFor(Long warehouseId) {
        List<EcomFbaShipFrom> all = list().stream().filter(a -> a.getStatus() == EnableStatus.ENABLED).toList();
        return all.stream().filter(a -> warehouseId != null && warehouseId.equals(a.getWarehouseId())).findFirst()
                .orElseGet(() -> all.stream().findFirst().orElse(null));
    }

    @Transactional
    public Long create(EcomFbaShipFrom a) {
        a.setId(null);
        normalize(a, null);
        mapper.insert(a);
        return a.getId();
    }

    @Transactional
    public void update(Long id, EcomFbaShipFrom a) {
        get(id);
        a.setId(id);
        normalize(a, id);
        mapper.updateById(a);
        // 可空字段清空时 updateById 不更新，单独写一次
        mapper.update(Wrappers.<EcomFbaShipFrom>lambdaUpdate().set(EcomFbaShipFrom::getCompanyName, a.getCompanyName())
                .set(EcomFbaShipFrom::getEmail, a.getEmail()).set(EcomFbaShipFrom::getState, a.getState())
                .set(EcomFbaShipFrom::getDistrict, a.getDistrict()).set(EcomFbaShipFrom::getAddressLine2, a.getAddressLine2())
                .set(EcomFbaShipFrom::getWarehouseId, a.getWarehouseId()).eq(EcomFbaShipFrom::getId, id));
    }

    public void delete(Long id) {
        EcomFbaShipFrom a = get(id);
        boolean used = EcomStoreScope.unrestricted(() -> planMapper.exists(Wrappers.<EcomFbaPlan>lambdaQuery().eq(EcomFbaPlan::getShipFromId, id)
                .eq(EcomFbaPlan::getStatus, FbaPlanStatus.DRAFT)));
        if (used) {
            throw new BizException("ecom.error.fbaIn.addressInUse", a.getAlias());
        }
        mapper.deleteById(id);
    }

    private void normalize(EcomFbaShipFrom a, Long id) {
        a.setAlias(a.getAlias().trim());
        if (mapper.exists(Wrappers.<EcomFbaShipFrom>lambdaQuery().eq(EcomFbaShipFrom::getAlias, a.getAlias()).ne(id != null, EcomFbaShipFrom::getId, id))) {
            throw new BizException("ecom.error.fbaIn.addressExists", a.getAlias());
        }
        if (a.getWarehouseId() != null) {
            warehouseService.get(a.getWarehouseId());
        }
        if (a.getStatus() == null) {
            a.setStatus(EnableStatus.ENABLED);
        }
        a.setIsDefault(Integer.valueOf(1).equals(a.getIsDefault()) ? 1 : 0);
        if (a.getIsDefault() == 1) {
            mapper.update(Wrappers.<EcomFbaShipFrom>lambdaUpdate().set(EcomFbaShipFrom::getIsDefault, 0).eq(EcomFbaShipFrom::getIsDefault, 1)
                    .ne(id != null, EcomFbaShipFrom::getId, id));
        }
    }

    static Address snapshot(EcomFbaShipFrom a) {
        return new Address(a.getContactName(), a.getCompanyName(), a.getPhone(), a.getEmail(), a.getCountryCode(), a.getState(), a.getCity(),
                a.getDistrict(), a.getAddressLine1(), a.getAddressLine2(), a.getPostcode());
    }
}
