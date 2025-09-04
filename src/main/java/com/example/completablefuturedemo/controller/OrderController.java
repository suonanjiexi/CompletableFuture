package com.example.completablefuturedemo.controller;

import com.example.completablefuturedemo.entity.Order;
import com.example.completablefuturedemo.service.OrderService;
import com.example.completablefuturedemo.service.TransactionDemoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final TransactionDemoService transactionDemoService;

    /**
     * 创建订单
     *
     * @param userId 用户ID
     * @param amount 订单金额
     * @return 创建的订单
     */
    @PostMapping
    public CompletableFuture<ResponseEntity<Order>> createOrder(
            @RequestParam Long userId,
            @RequestParam BigDecimal amount) {
        return orderService.createOrder(userId, amount)
                .thenApply(ResponseEntity::ok)
                .exceptionally(e -> {
                    log.error("Failed to create order: {}", e.getMessage());
                    return ResponseEntity.badRequest().build();
                });
    }

    /**
     * 批量创建订单
     *
     * @param userId 用户ID
     * @param amount 每个订单金额
     * @param count  订单数量
     * @return 是否成功
     */
    @PostMapping("/batch")
    public CompletableFuture<ResponseEntity<String>> batchCreateOrders(
            @RequestParam Long userId,
            @RequestParam BigDecimal amount,
            @RequestParam int count) {
        return orderService.batchCreateOrders(userId, amount, count)
                .thenApply(result -> ResponseEntity.ok("Successfully created " + count + " orders"))
                .exceptionally(e -> {
                    log.error("Failed to batch create orders: {}", e.getMessage());
                    return ResponseEntity.badRequest().body("Failed: " + e.getMessage());
                });
    }

    /**
     * 使用事务工具类创建订单
     *
     * @param userId 用户ID
     * @param amount 订单金额
     * @return 创建的订单
     */
    @PostMapping("/transaction")
    public CompletableFuture<ResponseEntity<Order>> createOrderWithTransaction(
            @RequestParam Long userId,
            @RequestParam BigDecimal amount) {
        return transactionDemoService.createOrderWithTransaction(userId, amount)
                .thenApply(ResponseEntity::ok)
                .exceptionally(e -> {
                    log.error("Failed to create order with transaction: {}", e.getMessage());
                    return ResponseEntity.badRequest().build();
                });
    }

    /**
     * 使用事务工具类批量创建订单
     *
     * @param userId 用户ID
     * @param amount 每个订单金额
     * @param count  订单数量
     * @return 是否成功
     */
    @PostMapping("/batch/transaction")
    public CompletableFuture<ResponseEntity<String>> batchCreateOrdersWithTransaction(
            @RequestParam Long userId,
            @RequestParam BigDecimal amount,
            @RequestParam int count) {
        return transactionDemoService.batchCreateOrdersWithTransaction(userId, amount, count)
                .thenApply(result -> ResponseEntity.ok("Successfully created " + count + " orders with transaction"))
                .exceptionally(e -> {
                    log.error("Failed to batch create orders with transaction: {}", e.getMessage());
                    return ResponseEntity.badRequest().body("Failed: " + e.getMessage());
                });
    }
}