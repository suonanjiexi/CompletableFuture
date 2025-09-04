# CompletableFuture 与数据库事务回滚示例

本项目演示了如何在 Spring Boot 3 中使用 CompletableFuture 进行异步操作，并确保在异步操作中正确处理数据库事务回滚。

## 技术栈

- Spring Boot 3.2.3
- MyBatis-Plus 3.5.5
- JDK 21
- H2 数据库（用于演示）

## 项目结构

```
src/main/java/com/example/completablefuturedemo/
├── CompletableFutureDemoApplication.java  # 应用程序入口
├── config/                                # 配置类
│   ├── AsyncConfig.java                   # 异步配置
│   └── TransactionConfig.java             # 事务配置
├── controller/                            # 控制器
│   ├── OrderController.java               # 订单控制器
│   └── UserController.java                # 用户控制器
├── entity/                                # 实体类
│   ├── Order.java                         # 订单实体
│   └── User.java                          # 用户实体
├── mapper/                                # Mapper接口
│   ├── OrderMapper.java                   # 订单Mapper
│   └── UserMapper.java                    # 用户Mapper
├── service/                               # 服务层
│   ├── OrderService.java                  # 订单服务接口
│   ├── UserService.java                   # 用户服务接口
│   ├── TransactionDemoService.java        # 事务演示服务
│   └── impl/                              # 服务实现
│       ├── OrderServiceImpl.java          # 订单服务实现
│       └── UserServiceImpl.java           # 用户服务实现
└── util/                                  # 工具类
    └── TransactionUtil.java               # 事务工具类
```

## 关键概念

### 1. CompletableFuture 基础

CompletableFuture 是 Java 8 引入的用于异步编程的类，它提供了丰富的 API 来组合、链接和处理异步操作。在本项目中，我们使用 CompletableFuture 来实现异步服务调用。

### 2. 事务处理方式

本项目演示了三种在 CompletableFuture 中处理事务的方式：

#### 2.1 使用 @Transactional 注解

在服务方法上使用 `@Transactional` 注解，并在 CompletableFuture 中执行业务逻辑。这种方式简单，但需要注意事务传播和异常处理。

```java
@Transactional
public CompletableFuture<Order> createOrder(Long userId, BigDecimal amount) {
    return CompletableFuture.supplyAsync(() -> {
        // 业务逻辑
        // 如果出现异常，事务会回滚
    });
}
```

#### 2.2 使用 TransactionTemplate

使用 `TransactionTemplate` 在 CompletableFuture 中编程式地管理事务，这种方式更加灵活。

```java
public CompletableFuture<Order> createOrderWithTransaction(Long userId, BigDecimal amount) {
    return transactionUtil.executeInTransaction(() -> {
        // 业务逻辑
        // 如果出现异常，事务会回滚
    });
}
```

#### 2.3 处理多个 CompletableFuture 的事务

当需要在多个 CompletableFuture 之间共享事务时，可以使用 `executeAllInTransaction` 方法确保所有操作在同一个事务中执行。

```java
public CompletableFuture<Boolean> batchCreateOrdersWithTransaction(Long userId, BigDecimal amount, int count) {
    // 创建多个 CompletableFuture 任务
    List<CompletableFuture<?>> allFutures = new ArrayList<>();
    // ...
    
    // 确保所有任务在同一个事务中执行
    return transactionUtil.executeAllInTransaction(allFutures.toArray(new CompletableFuture[0]))
            .thenApply(v -> true)
            .exceptionally(e -> {
                // 处理异常
            });
}
```

## 如何运行

1. 克隆项目到本地
2. 确保已安装 JDK 21
3. 使用 Maven 构建项目：`mvn clean install`
4. 运行应用程序：`mvn spring-boot:run`
5. 访问 API 端点进行测试

## API 端点

### 用户 API

- `GET /api/users/{userId}` - 获取用户信息
- `PUT /api/users/{userId}/balance?amount={amount}` - 更新用户余额

### 订单 API

- `POST /api/orders?userId={userId}&amount={amount}` - 创建订单
- `POST /api/orders/batch?userId={userId}&amount={amount}&count={count}` - 批量创建订单
- `POST /api/orders/transaction?userId={userId}&amount={amount}` - 使用事务工具类创建订单
- `POST /api/orders/batch/transaction?userId={userId}&amount={amount}&count={count}` - 使用事务工具类批量创建订单

## 测试场景

1. **正常创建订单**：用户余额充足，订单创建成功
2. **余额不足**：用户余额不足，事务回滚，订单创建失败
3. **批量创建订单**：创建多个订单，如果任何一个订单创建失败，所有订单都会回滚
4. **模拟失败**：在 `parallelBatchCreateOrders` 和 `batchCreateOrdersWithTransaction` 方法中，当订单数量大于 5 时，最后一个订单会模拟失败，触发事务回滚

## 关键实现

### TransactionUtil

`TransactionUtil` 类是本项目的核心，它提供了在 CompletableFuture 中处理事务的工具方法：

```java
public <T> CompletableFuture<T> executeInTransaction(Supplier<T> supplier) {
    return CompletableFuture.supplyAsync(() -> {
        return transactionTemplate.execute(status -> {
            try {
                return supplier.get();
            } catch (Exception e) {
                status.setRollbackOnly();
                throw e;
            }
        });
    });
}
```

### 事务回滚示例

在 `OrderServiceImpl` 和 `TransactionDemoService` 类中，我们演示了如何在异步操作中处理事务回滚：

```java
// 扣减用户余额
try {
    userService.updateBalance(userId, amount.negate()).join();
    order.setStatus("COMPLETED");
    orderMapper.updateById(order);
} catch (CompletionException e) {
    log.error("Failed to update user balance: {}", e.getMessage());
    order.setStatus("FAILED");
    orderMapper.updateById(order);
    throw new RuntimeException("Failed to create order: " + e.getCause().getMessage());
}
```

## 注意事项

1. **事务传播**：在使用 CompletableFuture 时，需要注意事务的传播行为，确保异步操作在正确的事务上下文中执行。

2. **异常处理**：在 CompletableFuture 中，异常会被包装在 CompletionException 中，需要正确处理这些异常以确保事务回滚。

3. **线程池配置**：合理配置线程池大小，避免资源耗尽。

4. **死锁预防**：在使用 CompletableFuture 和事务时，需要注意避免死锁情况的发生。

## 总结

本项目演示了如何在 Spring Boot 3 中使用 CompletableFuture 进行异步操作，并确保在异步操作中正确处理数据库事务回滚。通过使用 `@Transactional` 注解、TransactionTemplate 和自定义的 TransactionUtil 工具类，我们可以在异步操作中安全地管理事务，确保数据一致性。