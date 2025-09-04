package com.example.completablefuturedemo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.completablefuturedemo.entity.User;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

public interface UserMapper extends BaseMapper<User> {
    
    /**
     * 更新用户余额
     * 
     * @param userId 用户ID
     * @param amount 变动金额（正数为增加，负数为减少）
     * @return 影响的行数
     */
    @Update("UPDATE user SET balance = balance + #{amount}, updated_at = CURRENT_TIMESTAMP WHERE id = #{userId} AND balance + #{amount} >= 0")
    int updateBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);
}