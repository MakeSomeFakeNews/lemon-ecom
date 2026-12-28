package com.lemon.erp.modules.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ai.entity.AiConversation;
import org.apache.ibatis.annotations.Param;

public interface AiConversationMapper extends BaseMapper<AiConversation> {

    /** 锁定会话（到事务结束），已删除时返回 null：写入消息与删除会话互斥 */
    Long lockById(@Param("id") Long id);
}
