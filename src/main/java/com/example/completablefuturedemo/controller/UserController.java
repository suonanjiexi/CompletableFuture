package com.example.completablefuturedemo.controller;

import com.example.completablefuturedemo.entity.User;
import com.example.completablefuturedemo.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

@Slf4j
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 获取用户信息
     *
     * @param userId 用户ID
     * @return 用户信息
     */
    @GetMapping("/{userId}")
    public CompletableFuture<ResponseEntity<User>> getUserById(@PathVariable Long userId) {
        return userService.getUserById(userId)
                .thenApply(user -> ResponseEntity.ok(user))
                .exceptionally(e -> {
                    log.error("Failed to get user: {}", e.getMessage());
                    return ResponseEntity.badRequest().build();
                });
    }

    /**
     * 更新用户余额
     *
     * @param userId 用户ID
     * @param amount 变动金额（正数为增加，负数为减少）
     * @return 是否成功
     */
    @PutMapping("/{userId}/balance")
    public CompletableFuture<ResponseEntity<String>> updateBalance(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount) {
        return userService.updateBalance(userId, amount)
                .thenApply(result -> ResponseEntity.ok("Balance updated successfully"))
                .exceptionally(e -> {
                    log.error("Failed to update balance: {}", e.getMessage());
                    return ResponseEntity.badRequest().body("Failed: " + e.getMessage());
                });
    }
}