-- 回款差额凭证以前可以在「凭证」中单独删除：清除回款记录上已不存在的凭证，重新生成收款单时可以补生成
UPDATE ecom_payout SET voucher_id = NULL WHERE voucher_id IS NOT NULL AND voucher_id NOT IN (SELECT id FROM fin_voucher);
