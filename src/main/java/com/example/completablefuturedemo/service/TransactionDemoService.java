package com.example.completablefuturedemo.service;

import com.example.completablefuturedemo.entity.Order;
import com.example.completablefuturedemo.entity.User;
import com.example.completablefuturedemo.mapper.OrderMapper;
import com.example.completablefuturedemo.mapper.UserMapper;
import com.example.completablefuturedemo.util.TransactionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * 事务演示服务，展示如何在多个CompletableFuture中处理事务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionDemoService {

    private final UserMapper userMapper;
    private final OrderMapper orderMapper;
    private final TransactionUtil transactionUtil;

    /**
     * 使用工具类在事务中执行单个异步任务
     *
     * @param userId 用户ID
     * @param amount 订单金额
     * @return 创建的订单
     */
    public CompletableFuture<Order> createOrderWithTransaction(Long userId, BigDecimal amount) {
        return transactionUtil.executeInTransaction(() -> {
            log.debug("Creating order with transaction for user ID: {}, amount: {}", userId, amount);
            
            // 查询用户
            User user = userMapper.selectById(userId);
            if (user == null) {
                throw new RuntimeException("User not found: " + userId);
            }
            
            // 检查余额
            if (user.getBalance().compareTo(amount) < 0) {
                throw new RuntimeException("Insufficient balance");
            }
            
            // 创建订单
            Order order = new Order();
            order.setUserId(userId);
            order.setAmount(amount);
            order.setStatus("PENDING");
            order.setCreatedAt(LocalDateTime.now());
            order.setUpdatedAt(LocalDateTime.now());
            orderMapper.insert(order);
            
            // 扣减余额
            int result = userMapper.updateBalance(userId, amount.negate());
            if (result <= 0) {
                throw new RuntimeException("Failed to update balance");
            }
            
            // 更新订单状态
            order.setStatus("COMPLETED");
            orderMapper.updateById(order);
            
            return order;
        });
    }

    /**
     * 使用工具类在事务中执行多个异步任务
     *
     * @param userId 用户ID
     * @param amount 每个订单金额
     * @param count  订单数量
     * @return 是否成功
     */
    public CompletableFuture<Boolean> batchCreateOrdersWithTransaction(Long userId, BigDecimal amount, int count) {
        // 查询用户
        User user = userMapper.selectById(userId);
        if (user == null) {
            return CompletableFuture.failedFuture(new RuntimeException("User not found: " + userId));
        }
        
        // 计算总金额
        BigDecimal totalAmount = amount.multiply(BigDecimal.valueOf(count));
        
        // 检查余额
        if (user.getBalance().compareTo(totalAmount) < 0) {
            return CompletableFuture.failedFuture(new RuntimeException("Insufficient balance"));
        }
        
        // 扣减余额的任务
        CompletableFuture<Boolean> updateBalanceFuture = transactionUtil.executeInTransaction(() -> {
            int result = userMapper.updateBalance(userId, totalAmount.negate());
            return result > 0;
        });
        
        // 创建订单的任务列表
        List<CompletableFuture<Order>> orderFutures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final int orderIndex = i;
            CompletableFuture<Order> orderFuture = transactionUtil.executeInTransaction(() -> {
                Order order = new Order();
                order.setUserId(userId);
                order.setAmount(amount);
                order.setStatus("PENDING");
                order.setCreatedAt(LocalDateTime.now());
                order.setUpdatedAt(LocalDateTime.now());
                
                // 模拟可能的失败情况
                if (orderIndex == count - 1 && count > 5) {
                    throw new RuntimeException("Simulated failure for order " + orderIndex);
                }
                
                orderMapper.insert(order);
                order.setStatus("COMPLETED");
                orderMapper.updateById(order);
                return order;
            });
            orderFutures.add(orderFuture);
        }
        
        // 合并所有任务，确保全部成功或全部回滚
        List<CompletableFuture<?>> allFutures = new ArrayList<>();
        allFutures.add(updateBalanceFuture);
        allFutures.addAll(orderFutures);
        
        return transactionUtil.executeAllInTransaction(allFutures.toArray(new CompletableFuture<?>[0]))
                .thenApply(v -> true)
                .exceptionally(e -> {
                    log.error("Transaction failed: {}", e instanceof Throwable ? ((Throwable) e).getMessage() : e.toString());
                    throw new CompletionException(e instanceof Throwable ? (Throwable) e : new RuntimeException(e.toString()));
                });
    }
}