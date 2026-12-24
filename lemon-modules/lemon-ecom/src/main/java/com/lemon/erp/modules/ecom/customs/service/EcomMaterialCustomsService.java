package com.lemon.erp.modules.ecom.customs.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.data.DetailLines;
import com.lemon.erp.modules.ecom.customs.dto.CustomsInfoForm;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustomsDest;
import com.lemon.erp.modules.ecom.customs.mapper.EcomMaterialCustomsDestMapper;
import com.lemon.erp.modules.ecom.customs.mapper.EcomMaterialCustomsMapper;
import com.lemon.erp.modules.fin.service.FinCurrencyService;
import com.lemon.erp.modules.wms.entity.WmsMaterial;
import com.lemon.erp.modules.wms.service.WmsMaterialService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 物料报关信息：每个物料一条，含各目的国 HS 编码与关税率；页面维护和 Excel 导入（按物料编码新增或更新，空单元格保留原值）
 */
@Service
@RequiredArgsConstructor
public class EcomMaterialCustomsService {

    private static final String DEFAULT_ORIGIN = "CN";
    private static final Pattern DEST_COUNTRY = Pattern.compile("[A-Z]{2,8}");
    private static final Pattern DEST_HS = Pattern.compile("\\d{6,12}");
    private static final Pattern DUTY_RATE = Pattern.compile("\\d{1,4}(\\.\\d{1,2})?");
    private static final BigDecimal MAX_DUTY = new BigDecimal("1000");
    private static final int MAX_DESTS = 50;

    private final EcomMaterialCustomsMapper customsMapper;
    private final EcomMaterialCustomsDestMapper destMapper;
    private final WmsMaterialService materialService;
    private final FinCurrencyService currencyService;

    public PageResult<EcomMaterialCustoms> page(long current, long size, String keyword, String hsCode) {
        Page<EcomMaterialCustoms> page = Page.of(current, size);
        customsMapper.selectPageList(page, keyword, hsCode);
        Map<Long, List<EcomMaterialCustomsDest>> dests = destsOf(page.getRecords().stream().map(EcomMaterialCustoms::getMaterialId).toList());
        page.getRecords().forEach(c -> fillDests(c, dests));
        return PageResult.of(page);
    }

    public EcomMaterialCustoms detail(Long id) {
        EcomMaterialCustoms c = get(id);
        fillDests(c, destsOf(List.of(c.getMaterialId())));
        WmsMaterial m = materialService.mapByIds(List.of(c.getMaterialId())).get(c.getMaterialId());
        if (m != null) {
            c.setMaterialCode(m.getCode());
            c.setMaterialName(m.getName());
            c.setMaterialSpec(m.getSpec());
            c.setMaterialUnit(m.getUnit());
        }
        return c;
    }

    /** 按物料批量读取（含目的国编码），没有维护的物料不在结果中 */
    public Map<Long, EcomMaterialCustoms> mapByMaterials(Collection<Long> materialIds) {
        if (materialIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<EcomMaterialCustomsDest>> dests = destsOf(materialIds);
        List<EcomMaterialCustoms> list = customsMapper.selectList(Wrappers.<EcomMaterialCustoms>lambdaQuery()
                .in(EcomMaterialCustoms::getMaterialId, materialIds));
        list.forEach(c -> fillDests(c, dests));
        return list.stream().collect(Collectors.toMap(EcomMaterialCustoms::getMaterialId, c -> c));
    }

    @Transactional
    public Long create(CustomsInfoForm form) {
        if (form.getMaterialId() == null) {
            throw new BizException("ecom.error.customs.materialRequired");
        }
        materialService.get(form.getMaterialId());
        if (findByMaterial(form.getMaterialId()) != null) {
            throw new BizException("ecom.error.customs.infoExists");
        }
        EcomMaterialCustoms c = new EcomMaterialCustoms();
        c.setMaterialId(form.getMaterialId());
        apply(c, form, false);
        customsMapper.insert(c);
        saveDests(c.getMaterialId(), form.getDests());
        return c.getId();
    }

    /** 修改：物料不能改，其余字段整体替换 */
    @Transactional
    public void update(Long id, CustomsInfoForm form) {
        EcomMaterialCustoms c = get(id);
        apply(c, form, false);
        customsMapper.updateById(c);
        saveDests(c.getMaterialId(), form.getDests());
    }

    @Transactional
    public void delete(List<Long> ids) {
        List<EcomMaterialCustoms> list = customsMapper.selectByIds(ids);
        if (list.isEmpty()) {
            return;
        }
        destMapper.delete(Wrappers.<EcomMaterialCustomsDest>lambdaQuery().in(EcomMaterialCustomsDest::getMaterialId,
                list.stream().map(EcomMaterialCustoms::getMaterialId).toList()));
        customsMapper.deleteByIds(ids);
    }

    /** 导入一行（在 ImportExecutor 的事务中执行）：物料按编码识别，已有资料时只更新填写了的单元格 */
    public void importRow(CustomsInfoForm row) {
        if (!StringUtils.hasText(row.getMaterialCode())) {
            throw new BizException("ecom.error.customs.materialRequired");
        }
        String code = row.getMaterialCode().trim();
        WmsMaterial m = materialService.mapByCodes(List.of(code)).get(code);
        if (m == null) {
            throw new BizException("ecom.error.materialCodeNotFound", code);
        }
        List<CustomsInfoForm.Dest> dests = StringUtils.hasText(row.getDestText()) ? parseDests(row.getDestText()) : null;
        EcomMaterialCustoms c = findByMaterial(m.getId());
        boolean create = c == null;
        if (create) {
            c = new EcomMaterialCustoms();
            c.setMaterialId(m.getId());
        }
        apply(c, row, !create);
        if (create) {
            customsMapper.insert(c);
        } else {
            customsMapper.updateById(c);
        }
        if (dests != null) {
            saveDests(m.getId(), dests);
        }
    }

    /** 目的国编码文本：国家:HS 编码:关税率（关税率可省略），多个用分号或换行分隔 */
    static List<CustomsInfoForm.Dest> parseDests(String text) {
        List<CustomsInfoForm.Dest> out = new ArrayList<>();
        for (String part : text.split("[;；\\n]")) {
            if (part.isBlank()) {
                continue;
            }
            String[] f = part.trim().split("[:：]", -1);
            String country = f[0].trim().toUpperCase(Locale.ROOT);
            String hs = f.length > 1 ? digits(f[1]) : "";
            String duty = f.length > 2 ? f[2].trim().replace("%", "") : "";
            if (f.length < 2 || f.length > 3 || !DEST_COUNTRY.matcher(country).matches() || !DEST_HS.matcher(hs).matches()
                    || !duty.isEmpty() && (!DUTY_RATE.matcher(duty).matches() || new BigDecimal(duty).compareTo(MAX_DUTY) > 0)) {
                throw new BizException("ecom.error.customs.destTextInvalid", part.trim());
            }
            out.add(new CustomsInfoForm.Dest(country, hs, duty.isEmpty() ? null : new BigDecimal(duty)));
        }
        if (out.size() > MAX_DESTS) {
            throw new BizException("ecom.valid.customs.tooManyDests");
        }
        return out;
    }

    static String destText(List<EcomMaterialCustomsDest> dests) {
        return dests.stream().map(d -> d.getCountry() + ":" + d.getHsCode()
                + (d.getDutyRate() == null ? "" : ":" + d.getDutyRate().stripTrailingZeros().toPlainString())).collect(Collectors.joining(";"));
    }

    private void apply(EcomMaterialCustoms c, CustomsInfoForm f, boolean keepBlank) {
        set(keepBlank, text(f.getNameCn()), c::setNameCn);
        set(keepBlank, text(f.getNameEn()), c::setNameEn);
        set(keepBlank, StringUtils.hasText(f.getHsCode()) ? digits(f.getHsCode()) : null, c::setHsCode);
        set(keepBlank, text(f.getDeclareElements()), c::setDeclareElements);
        set(keepBlank, text(f.getTexture()), c::setTexture);
        set(keepBlank, text(f.getPurpose()), c::setPurpose);
        set(keepBlank, f.getBrandType(), c::setBrandType);
        set(keepBlank, f.getExportPreference(), c::setExportPreference);
        set(keepBlank, upper(f.getOriginCountry()), c::setOriginCountry);
        set(keepBlank, f.getDeclarePrice(), c::setDeclarePrice);
        String currency = upper(f.getCurrency());
        checkCurrency(currency);
        set(keepBlank, currency, c::setCurrency);
        set(keepBlank, text(f.getCustomsUnit()), c::setCustomsUnit);
        set(keepBlank || f.getUnitRatio() == null, f.getUnitRatio(), c::setUnitRatio);
        set(keepBlank, f.getNetWeight(), c::setNetWeight);
        set(keepBlank, f.getGrossWeight(), c::setGrossWeight);
        set(true, f.getHasBattery(), c::setHasBattery);
        set(true, f.getHasMagnet(), c::setHasMagnet);
        set(keepBlank, f.getRefundRate(), c::setRefundRate);
        set(keepBlank, text(f.getRemark()), c::setRemark);
        if (c.getOriginCountry() == null) {
            c.setOriginCountry(DEFAULT_ORIGIN);
        }
        if (c.getUnitRatio() == null) {
            c.setUnitRatio(BigDecimal.ONE);
        }
        if (c.getNetWeight() != null && c.getGrossWeight() != null && c.getNetWeight().compareTo(c.getGrossWeight()) > 0) {
            throw new BizException("ecom.error.customs.netExceedsGross");
        }
    }

    private static <T> void set(boolean keepBlank, T value, Consumer<T> setter) {
        if (value != null || !keepBlank) {
            setter.accept(value);
        }
    }

    void checkCurrency(String currency) {
        if (currency != null && currencyService.currencies().stream().noneMatch(x -> x.getCode().equals(currency))) {
            throw new BizException("ecom.error.currencyNotFound", currency);
        }
    }

    private void saveDests(Long materialId, List<CustomsInfoForm.Dest> dests) {
        List<EcomMaterialCustomsDest> list = new ArrayList<>();
        Set<String> countries = new HashSet<>();
        for (CustomsInfoForm.Dest d : dests == null ? List.<CustomsInfoForm.Dest>of() : dests) {
            EcomMaterialCustomsDest e = new EcomMaterialCustomsDest();
            e.setCountry(upper(d.country()));
            e.setHsCode(digits(d.hsCode()));
            e.setDutyRate(d.dutyRate());
            if (!countries.add(e.getCountry())) {
                throw new BizException("ecom.error.customs.destDuplicate", e.getCountry());
            }
            list.add(e);
        }
        DetailLines.replace(destMapper, EcomMaterialCustomsDest::getMaterialId, materialId, list, EcomMaterialCustomsDest::setMaterialId,
                destMapper::insertBatch);
    }

    private Map<Long, List<EcomMaterialCustomsDest>> destsOf(Collection<Long> materialIds) {
        if (materialIds.isEmpty()) {
            return Map.of();
        }
        return destMapper.selectList(Wrappers.<EcomMaterialCustomsDest>lambdaQuery().in(EcomMaterialCustomsDest::getMaterialId, materialIds)
                .orderByAsc(EcomMaterialCustomsDest::getCountry)).stream().collect(Collectors.groupingBy(EcomMaterialCustomsDest::getMaterialId));
    }

    private static void fillDests(EcomMaterialCustoms c, Map<Long, List<EcomMaterialCustomsDest>> dests) {
        c.setDests(dests.getOrDefault(c.getMaterialId(), List.of()));
        c.setDestText(destText(c.getDests()));
    }

    private EcomMaterialCustoms findByMaterial(Long materialId) {
        return customsMapper.selectOne(Wrappers.<EcomMaterialCustoms>lambdaQuery().eq(EcomMaterialCustoms::getMaterialId, materialId));
    }

    private EcomMaterialCustoms get(Long id) {
        EcomMaterialCustoms c = customsMapper.selectById(id);
        if (c == null) {
            throw new BizException("ecom.error.customs.infoNotFound");
        }
        return c;
    }

    static String text(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    static String upper(String s) {
        return StringUtils.hasText(s) ? s.trim().toUpperCase(Locale.ROOT) : null;
    }

    private static String digits(String s) {
        return s.replaceAll("[.\\s]", "");
    }
}
