package com.example.completablefuturedemo.service.impl;

import com.example.completablefuturedemo.entity.User;
import com.example.completablefuturedemo.mapper.UserMapper;
import com.example.completablefuturedemo.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final Executor taskExecutor;

    @Autowired
    public UserServiceImpl(UserMapper userMapper, Executor taskExecutor) {
        this.userMapper = userMapper;
        this.taskExecutor = taskExecutor;
    }

    @Override
    public CompletableFuture<User> getUserById(Long userId) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(() -> {
            // 在新线程中设置MDC上下文
            setMDCContext(contextMap);
            try {
                log.debug("Getting user with ID: {}", userId);
                return userMapper.selectById(userId);
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        }, taskExecutor);
    }

    @Override
    @Transactional
    public CompletableFuture<Boolean> updateBalance(Long userId, BigDecimal amount) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(() -> {
            // 在新线程中设置MDC上下文
            setMDCContext(contextMap);
            try {
                log.debug("Updating balance for user ID: {}, amount: {}", userId, amount);
                int result = userMapper.updateBalance(userId, amount);
                if (result <= 0) {
                    log.error("Failed to update balance for user ID: {}, amount: {}", userId, amount);
                    throw new RuntimeException("Failed to update balance. Insufficient funds or user not found.");
                }
                return true;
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