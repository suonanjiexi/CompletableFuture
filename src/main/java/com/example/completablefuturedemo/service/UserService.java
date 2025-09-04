package com.example.completablefuturedemo.service;

import com.example.completablefuturedemo.entity.User;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

public interface UserService {
    
    /**
     * 获取用户信息
     * 
     * @param userId 用户ID
     * @return 用户信息
     */
    CompletableFuture<User> getUserById(Long userId);
    
    /**
     * 更新用户余额
     * 
     * @param userId 用户ID
     * @param amount 变动金额（正数为增加，负数为减少）
     * @return 是否成功
     */
    CompletableFuture<Boolean> updateBalance(Long userId, BigDecimal amount);
}