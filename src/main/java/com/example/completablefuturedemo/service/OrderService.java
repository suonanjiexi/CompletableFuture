package com.example.completablefuturedemo.service;

import com.example.completablefuturedemo.entity.Order;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

public interface OrderService {
    
    /**
     * 创建订单并扣减用户余额
     * 
     * @param userId 用户ID
     * @param amount 订单金额
     * @return 创建的订单
     */
    CompletableFuture<Order> createOrder(Long userId, BigDecimal amount);
    
    /**
     * 批量创建订单并处理事务
     * 
     * @param userId 用户ID
     * @param amount 每个订单金额
     * @param count 订单数量
     * @return 是否成功
     */
    CompletableFuture<Boolean> batchCreateOrders(Long userId, BigDecimal amount, int count);
}