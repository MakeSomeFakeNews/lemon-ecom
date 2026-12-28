package com.lemon.erp.modules.fin.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.fin.dto.BankViews;
import com.lemon.erp.modules.fin.entity.FinBankStatement;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface FinBankStatementMapper extends BaseMapper<FinBankStatement> {

    /** 对账单（含勾对的凭证号） */
    List<FinBankStatement> selectStatements(@Param("accountId") Long accountId, @Param("begin") LocalDate begin, @Param("end") LocalDate end);

    /**
     * 银行科目的凭证分录（按凭证日期），matched 表示已勾对
     *
     * @param matchedAsOf 不为空时只有交易日期不晚于该日期的流水才算已勾对（余额调节表）
     * @return 分录，金额借正贷负
     */
    List<BankViews.BankEntry> selectEntries(@Param("accountId") Long accountId, @Param("begin") LocalDate begin, @Param("end") LocalDate end,
                                            @Param("matchedAsOf") LocalDate matchedAsOf);

    /** 锁定凭证的全部分录，返回分录 ID */
    List<Long> lockEntriesOfVouchers(@Param("voucherIds") java.util.Collection<Long> voucherIds);

    /** 锁定一条分录，已不存在时返回 null */
    Long lockEntry(@Param("entryId") Long entryId);

    /** 勾对了这些分录的流水 ID（加锁读取最新数据） */
    List<Long> lockMatched(@Param("entryIds") java.util.Collection<Long> entryIds);

    /** 截至日期的账面余额（含期初） */
    BigDecimal sumBookBalance(@Param("accountId") Long accountId, @Param("asOf") LocalDate asOf);
}
