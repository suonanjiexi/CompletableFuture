package com.example.completablefuturedemo.service.impl;

import com.example.completablefuturedemo.entity.Order;
import com.example.completablefuturedemo.mapper.OrderMapper;
import com.example.completablefuturedemo.service.OrderService;
import com.example.completablefuturedemo.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

@Slf4j
@Service
public class OrderServiceImpl implements OrderService {

    private final OrderMapper orderMapper;
    private final UserService userService;
    private final Executor taskExecutor;

    @Autowired
    public OrderServiceImpl(OrderMapper orderMapper, UserService userService, Executor taskExecutor) {
        this.orderMapper = orderMapper;
        this.userService = userService;
        this.taskExecutor = taskExecutor;
    }

    @Override
    @Transactional
    public CompletableFuture<Order> createOrder(Long userId, BigDecimal amount) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(() -> {
            // 在新线程中设置MDC上下文
            setMDCContext(contextMap);
            try {
                log.debug("Creating order for user ID: {}, amount: {}", userId, amount);
                
                // 创建订单
                Order order = new Order();
                order.setUserId(userId);
                order.setAmount(amount);
                order.setStatus("PENDING");
                order.setCreatedAt(LocalDateTime.now());
                order.setUpdatedAt(LocalDateTime.now());
                
                // 插入订单
                orderMapper.insert(order);
                
                // 更新订单状态
                order.setStatus("COMPLETED");
                orderMapper.updateById(order);
                
                return order;
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        }, taskExecutor);
    }

    @Override
    @Transactional
    public CompletableFuture<Boolean> batchCreateOrders(Long userId, BigDecimal amount, int count) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(() -> {
            // 在新线程中设置MDC上下文
            setMDCContext(contextMap);
            try {
                log.debug("Batch creating {} orders for user ID: {}, amount: {}", count, userId, amount);
                
                // 计算总金额
                BigDecimal totalAmount = amount.multiply(BigDecimal.valueOf(count));
                
                // 创建订单
                for (int i = 0; i < count; i++) {
                    Order order = new Order();
                    order.setUserId(userId);
                    order.setAmount(amount);
                    order.setStatus("PENDING");
                    order.setCreatedAt(LocalDateTime.now());
                    order.setUpdatedAt(LocalDateTime.now());
                    
                    // 插入订单
                    orderMapper.insert(order);
                    
                    // 更新订单状态
                    order.setStatus("COMPLETED");
                    orderMapper.updateById(order);
                }
                
                // 扣减余额
                userService.updateBalance(userId, totalAmount.negate()).join();
                
                return true;
            } catch (Exception e) {
                log.error("Failed to batch create orders: {}", e.getMessage());
                // 事务会自动回滚，无需手动处理
                throw new RuntimeException("Failed to batch create orders: " + e.getMessage());
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        }, taskExecutor);
    }
    
    @Override
    @Transactional
    public CompletableFuture<Boolean> parallelBatchCreateOrders(Long userId, BigDecimal amount, int count) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(() -> {
            // 在新线程中设置MDC上下文
            setMDCContext(contextMap);
            try {
                log.debug("Parallel batch creating {} orders for user ID: {}, amount: {}", count, userId, amount);
                
                // 计算总金额
                BigDecimal totalAmount = amount.multiply(BigDecimal.valueOf(count));
                
                try {
                    // 扣减余额
                    userService.updateBalance(userId, totalAmount.negate()).join();
                    
                    // 并行创建订单
                    List<CompletableFuture<Order>> futures = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        final int orderIndex = i;
                        // 捕获当前线程的MDC上下文
                        final Map<String, String> orderContextMap = MDC.getCopyOfContextMap();
                        
                        CompletableFuture<Order> future = CompletableFuture.supplyAsync(() -> {
                            // 在新线程中设置MDC上下文
                            setMDCContext(orderContextMap);
                            try {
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
                            } finally {
                                // 清理MDC上下文
                                MDC.clear();
                            }
                        }, taskExecutor);
                        futures.add(future);
                    }
                    
                    try {
                        // 等待所有订单创建完成
                        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
                        
                        // 获取所有订单
                        List<Order> orders = futures.stream()
                                .map(CompletableFuture::join)
                                .collect(Collectors.toList());
                        
                        log.debug("Successfully created {} orders", orders.size());
                        return true;
                    } catch (CompletionException e) {
                        log.error("Failed to create some orders: {}", e.getMessage());
                        // 事务会自动回滚，无需手动处理
                        throw new RuntimeException("Failed to create some orders: " + e.getCause().getMessage());
                    }
                } catch (Exception e) {
                    log.error("Failed to update user balance: {}", e.getMessage());
                    // 事务会自动回滚，无需手动处理
                    throw new RuntimeException("Failed to update user balance: " + e.getMessage());
                }
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        }, taskExecutor);
    }
    
    /**
     * 设置MDC上下文
     *
     * @param contextMap MDC上下文映射
     */
    private void setMDCContext(Map<String, String> contextMap) {
        if (contextMap != null) {
            MDC.setContextMap(contextMap);
        }
    }
}