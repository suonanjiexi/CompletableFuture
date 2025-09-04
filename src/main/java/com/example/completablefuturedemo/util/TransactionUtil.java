package com.example.completablefuturedemo.util;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 事务工具类，提供在异步环境中处理事务的工具方法
 * <p>
 * 主要功能：
 * 1. 在事务中执行异步任务（Supplier、Callable、Runnable）
 * 2. 处理已有的CompletableFuture，确保在事务中执行
 * 3. 批量处理数据，每批次在单独事务中执行
 * 4. 异步执行任务，不在事务中执行
 * 5. 自动处理MDC上下文的传递，确保日志上下文在异步环境中正确传递
 * </p>
 */
@Slf4j
@Component
public class TransactionUtil {
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolTaskExecutor taskExecutor;
    
    /**
     * 默认批处理大小
     */
    private static final int DEFAULT_BATCH_SIZE = 100;

    public TransactionUtil(TransactionTemplate transactionTemplate, ThreadPoolTaskExecutor taskExecutor) {
        this.transactionTemplate = transactionTemplate;
        this.taskExecutor = taskExecutor;
    }

    /**
     * 在事务中执行异步任务
     *
     * @param supplier 任务提供者
     * @param <T>      返回类型
     * @return CompletableFuture
     */
    /**
     * 在事务中执行异步任务（使用Supplier）
     *
     * @param supplier 任务提供者，不接受参数但返回结果
     * @param <T>      返回类型
     * @return 包含执行结果的CompletableFuture
     */
    public <T> CompletableFuture<T> executeInTransaction(Supplier<T> supplier) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> transactionTemplate.execute(status -> supplier.get()), contextMap),
            taskExecutor
        );
    }

    /**
     * 在事务中执行异步任务（使用Callable）
     *
     * @param callable 任务提供者，不接受参数但返回结果，可能抛出异常
     * @param <T>      返回类型
     * @return 包含执行结果的CompletableFuture
     */
    public <T> CompletableFuture<T> executeInTransaction(Callable<T> callable) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> transactionTemplate.execute(status -> {
                try {
                    return callable.call();
                } catch (Exception e) {
                    log.error("Transaction execution failed: {}", e.getMessage());
                    status.setRollbackOnly();
                    throw new RuntimeException("Transaction execution failed: " + e.getMessage(), e);
                }
            }), contextMap),
            taskExecutor
        );
    }
    /**
     * 在事务中执行异步任务（使用Runnable）
     *
     * @param runnable 任务执行者，不接受参数也不返回结果
     * @return 包含执行结果的CompletableFuture<Void>
     */
    public CompletableFuture<Void> runAsync(Runnable runnable) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> transactionTemplate.execute(status -> {
                runnable.run();
                return null;
            }), contextMap),
            taskExecutor
        );
    }
    
    /**
     * 将已有的CompletableFuture包装在事务中执行
     *
     * @param future 已有的CompletableFuture
     * @param <T>    返回类型
     * @return 包含执行结果的CompletableFuture
     */
    public <T> CompletableFuture<T> executeInTransaction(CompletableFuture<T> future) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return future.thenApplyAsync(
            wrapFunction(result -> transactionTemplate.execute(status -> result), contextMap),
            taskExecutor
        );
    }
    
    /**
     * 在事务中执行多个异步任务，并收集所有结果
     *
     * @param futures 多个CompletableFuture任务
     * @param <T>     返回类型
     * @return 包含所有结果列表的CompletableFuture
     */
    public <T> CompletableFuture<List<T>> executeAllAndCollect(List<CompletableFuture<T>> futures) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        CompletableFuture<Void> allFutures = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
        
        return allFutures.thenApplyAsync(
            wrapFunction(v -> transactionTemplate.execute(status -> 
                futures.stream()
                    .map(CompletableFuture::join)
                    .collect(Collectors.toList())
            ), contextMap),
            taskExecutor
        );
    }
    /**
     * 在事务中执行多个异步任务，全部成功或全部回滚
     *
     * @param tasks 任务列表
     * @param <T>   返回类型
     * @return CompletableFuture<Void>
     */
    @SafeVarargs
    public final <T> CompletableFuture<Void> executeAllInTransaction(CompletableFuture<T>... tasks) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> transactionTemplate.execute(status -> {
                CompletableFuture.allOf(tasks).join();
                return null;
            }), contextMap),
            taskExecutor
        );
    }
    
    /**
     * 在事务中执行自定义事务回调
     *
     * @param callback 事务回调
     * @param <T>      返回类型
     * @return 包含执行结果的CompletableFuture
     */
    public <T> CompletableFuture<T> executeWithCallback(TransactionCallback<T> callback) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> transactionTemplate.execute(callback), contextMap),
            taskExecutor
        );
    }
    
    /**
     * 批量处理集合数据，每批次在单独事务中执行
     *
     * @param items      需要处理的集合数据
     * @param batchSize  每批次处理的数量
     * @param processor  处理器函数
     * @param <T>        输入类型
     * @param <R>        返回类型
     * @return 包含所有处理结果的CompletableFuture
     */
    public <T, R> CompletableFuture<List<R>> processBatch(Collection<T> items, int batchSize, Function<List<T>, List<R>> processor) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(() -> {
                List<List<T>> batches = splitIntoBatches(items, batchSize);
                List<R> results = batches.stream()
                    .map(batch -> transactionTemplate.execute(status -> processor.apply(batch)))
                    .flatMap(Collection::stream)
                    .collect(Collectors.toList());
                return results;
            }, contextMap),
            taskExecutor
        );
    }
    
    /**
     * 批量处理集合数据，使用默认批次大小
     *
     * @param items     需要处理的集合数据
     * @param processor 处理器函数
     * @param <T>       输入类型
     * @param <R>       返回类型
     * @return 包含所有处理结果的CompletableFuture
     */
    public <T, R> CompletableFuture<List<R>> processBatch(Collection<T> items, Function<List<T>, List<R>> processor) {
        return processBatch(items, DEFAULT_BATCH_SIZE, processor);
    }
    
    /**
     * 将集合分割成指定大小的批次
     *
     * @param items     需要分割的集合
     * @param batchSize 批次大小
     * @param <T>       集合元素类型
     * @return 分割后的批次列表
     */
    private <T> List<List<T>> splitIntoBatches(Collection<T> items, int batchSize) {
        List<T> itemList = new java.util.ArrayList<>(items);
        List<List<T>> batches = new java.util.ArrayList<>();
        
        for (int i = 0; i < itemList.size(); i += batchSize) {
            batches.add(itemList.subList(
                i, Math.min(i + batchSize, itemList.size())
            ));
        }
        
        return batches;
    }
    
    /**
     * 异步执行任务，不在事务中执行
     *
     * @param task 任务
     * @param <T>  返回类型
     * @return 包含执行结果的CompletableFuture
     */
    public <T> CompletableFuture<T> executeAsync(Supplier<T> task) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.supplyAsync(
            wrapSupplier(task, contextMap),
            taskExecutor
        );
    }
    
    /**
     * 异步执行任务，不在事务中执行
     *
     * @param task 任务
     * @return 包含执行结果的CompletableFuture<Void>
     */
    public CompletableFuture<Void> executeAsync(Runnable task) {
        // 捕获当前线程的MDC上下文
        final Map<String, String> contextMap = MDC.getCopyOfContextMap();
        
        return CompletableFuture.runAsync(
            wrapRunnable(task, contextMap),
            taskExecutor
        );
    }
    
  /**
     * 包装Runnable，确保在执行时设置和清理MDC上下文
     *
     * @param runnable   原始Runnable
     * @param contextMap MDC上下文
     * @return 包装后的Runnable
     */
  private Runnable wrapRunnable(Runnable runnable, Map<String, String> contextMap) {
        return () -> {
            try {
                // 设置MDC上下文
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                runnable.run();
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        };
    }

   /**
     * 包装Callable，确保在执行时设置和清理MDC上下文
     *
     * @param callable   原始Callable
     * @param contextMap MDC上下文
     * @param <T>        返回类型
     * @return 包装后的Callable
     */
   private <T> Callable<T> wrapCallable(Callable<T> callable, Map<String, String> contextMap) {
        return () -> {
            try {
                // 设置MDC上下文
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                return callable.call();
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        };
    }

    /**
     * 包装Supplier，确保在执行时设置和清理MDC上下文
     *
     * @param supplier   原始Supplier
     * @param contextMap MDC上下文
     * @param <T>        返回类型
     * @return 包装后的Supplier
     */
    private <T> Supplier<T> wrapSupplier(Supplier<T> supplier, Map<String, String> contextMap) {
        return () -> {
            try {
                // 设置MDC上下文
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                return supplier.get();
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        };
    }
    
    /**
     * 包装Function，确保在执行时设置和清理MDC上下文
     *
     * @param function   原始Function
     * @param contextMap MDC上下文
     * @param <T>        输入类型
     * @param <R>        返回类型
     * @return 包装后的Function
     */
    private <T, R> Function<T, R> wrapFunction(Function<T, R> function, Map<String, String> contextMap) {
        return input -> {
            try {
                // 设置MDC上下文
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                return function.apply(input);
            } finally {
                // 清理MDC上下文
                MDC.clear();
            }
        };
    }

}