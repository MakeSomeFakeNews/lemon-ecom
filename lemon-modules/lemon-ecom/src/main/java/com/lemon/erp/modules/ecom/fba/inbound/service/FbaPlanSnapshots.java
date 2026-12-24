package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlacementOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PrepDetail;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.TransportOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.WindowOption;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOption;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanOptionMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOptionKind;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 从亚马逊取回的方案快照（备货要求、装箱 / 分仓 / 运输方案、送仓时间窗），以 JSON 保存，每个计划每种一份（时间窗每个货件一份）
 */
@Component
@RequiredArgsConstructor
class FbaPlanSnapshots {

    private static final String NO_REF = "";

    private final EcomFbaPlanOptionMapper mapper;

    void save(Long planId, FbaPlanOptionKind kind, Object content) {
        save(planId, kind, NO_REF, content);
    }

    /** 整体替换（在调用方的事务中执行） */
    void save(Long planId, FbaPlanOptionKind kind, String ref, Object content) {
        mapper.delete(Wrappers.<EcomFbaPlanOption>lambdaQuery().eq(EcomFbaPlanOption::getPlanId, planId).eq(EcomFbaPlanOption::getKind, kind)
                .eq(EcomFbaPlanOption::getRefKey, ref));
        EcomFbaPlanOption o = new EcomFbaPlanOption();
        o.setPlanId(planId);
        o.setKind(kind);
        o.setRefKey(ref);
        o.setContent(HttpJson.MAPPER.writeValueAsString(content));
        mapper.insert(o);
    }

    void remove(Long planId, FbaPlanOptionKind... kinds) {
        mapper.delete(Wrappers.<EcomFbaPlanOption>lambdaQuery().eq(EcomFbaPlanOption::getPlanId, planId).in(EcomFbaPlanOption::getKind, Arrays.asList(kinds)));
    }

    void removeAll(Long planId) {
        mapper.delete(Wrappers.<EcomFbaPlanOption>lambdaQuery().eq(EcomFbaPlanOption::getPlanId, planId));
    }

    List<PrepDetail> prep(Long planId) {
        return read(planId, FbaPlanOptionKind.PREP, PrepDetail[].class);
    }

    List<PackingOption> packing(Long planId) {
        return read(planId, FbaPlanOptionKind.PACKING, PackingOption[].class);
    }

    List<PlacementOption> placement(Long planId) {
        return read(planId, FbaPlanOptionKind.PLACEMENT, PlacementOption[].class);
    }

    List<TransportOption> transport(Long planId) {
        return read(planId, FbaPlanOptionKind.TRANSPORT, TransportOption[].class);
    }

    /** 送仓时间窗：货件 ID → 可选时间窗 */
    Map<String, List<WindowOption>> windows(Long planId) {
        Map<String, List<WindowOption>> out = new LinkedHashMap<>();
        for (EcomFbaPlanOption o : mapper.selectList(Wrappers.<EcomFbaPlanOption>lambdaQuery().eq(EcomFbaPlanOption::getPlanId, planId)
                .eq(EcomFbaPlanOption::getKind, FbaPlanOptionKind.WINDOW).orderByAsc(EcomFbaPlanOption::getId))) {
            out.put(o.getRefKey(), List.of(HttpJson.MAPPER.readValue(o.getContent(), WindowOption[].class)));
        }
        return out;
    }

    private <T> List<T> read(Long planId, FbaPlanOptionKind kind, Class<T[]> type) {
        EcomFbaPlanOption o = mapper.selectOne(Wrappers.<EcomFbaPlanOption>lambdaQuery().eq(EcomFbaPlanOption::getPlanId, planId)
                .eq(EcomFbaPlanOption::getKind, kind).eq(EcomFbaPlanOption::getRefKey, NO_REF));
        return o == null ? List.of() : List.of(HttpJson.MAPPER.readValue(o.getContent(), type));
    }
}
