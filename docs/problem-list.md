# 禾野鲜选后端问题清单（Problem List）

本次整理的目标是让接手项目的人容易找到代码、看懂调用关系。采用按技术职责分层的单体结构，保留一个 Maven 工程。前端模板、静态资源、页面路由和现有数据库结构保持不变。

第 01–07 项已完成。下文保留重构前的问题描述和类名，链接指向对应的新实现。第 08 项已补齐 macOS 启动脚本和 Docker 启动方式，Windows 实机验证待完成。

## 当前结构

- [Controller](../src/main/java/cn/heye/controller/) 接收参数、组装页面数据。[GlobalExceptionHandler](../src/main/java/cn/heye/controller/GlobalExceptionHandler.java) 将业务错误转换为提示和跳转，处理 403、404。
- [Service](../src/main/java/cn/heye/service/) 管理业务规则和写事务。账号管理、统计计算分别归入 AccountService 和 DashboardService。服务直接使用具体类。
- [Repository](../src/main/java/cn/heye/repository/) 保留 7 个 JPA 接口，NotificationRepository 用 JdbcTemplate 执行通知 SQL。现有查询无需再引入 MyBatis。
- [Model](../src/main/java/cn/heye/model/) 封装实体字段和状态变化。[DTO](../src/main/java/cn/heye/dto/) 包含商品发布、收货表单及跨层通知数据。仅在一个服务中定义和组装的结果可以保留为嵌套 record。
- [升级脚本](../src/main/resources/db/migration/) 按缺失列分别执行，随后补齐付款期限、索引和历史通知。

## 数据库现状

主数据库是 **SQLite**。[应用配置](../src/main/resources/application.properties) 使用 `org.sqlite.JDBC` 和 Hibernate 的 `SQLiteDialect`，连接地址为：

```properties
spring.datasource.url=jdbc:sqlite:${HEYE_DB:./heye.db}?foreign_keys=on&busy_timeout=5000
```

- 默认文件为进程工作目录下的 `heye.db`。可用环境变量 `HEYE_DB` 指定其他路径。源码仓库忽略数据库文件。
- [schema.sql](../src/main/resources/db/schema.sql) 建表，[data.sql](../src/main/resources/db/data.sql) 提供演示数据，[DatabaseUpgrade](../src/main/java/cn/heye/database/DatabaseUpgrade.java) 负责旧库升级。Hibernate 自动建表已关闭。
- 大部分数据通过 Spring Data JPA 访问，通知使用 JdbcTemplate 操作同一个 SQLite 库。Redis 只缓存商品目录和溯源查询结果，可用 `HEYE_CACHE=false` 关闭缓存。

保留 SQLite。跨平台运行时要统一启动目录，否则从不同目录启动可能打开不同的库，看起来像数据丢失。

## 优先处理

### 01 · 所有 Java 类集中在一个包

[主源码目录](../src/main/java/cn/heye/) 下的 29 个 Java 文件都声明为 `package cn.heye`。启动类、控制器、服务、实体和数据库升级逻辑并列，查找功能时需要逐个判断文件职责。

建议保留根包中的启动类，其余按下表归类。表中使用现有类名，便于对照源码。

| 目标包 | 当前代码 |
| --- | --- |
| `cn.heye` | HeyeApplication |
| `config` | SecurityConfig、PaymentWindow |
| `controller` | 8 个 Controller、SharedView |
| `service` | Catalog、TradeService、ReviewService、Inbox，后续提取 AccountService |
| `repository` | Repositories.java 和 ReviewService.java 中的 7 个仓储接口 |
| `model` | Account、Product、Purchase、OrderLine、Favorite、Review、TraceEvent、TraceFlow |
| `session` | Basket，保留每个会话独立的购物车 |
| `cache` | MarketCache |
| `exception` | Problem |
| `database` | DatabaseUpgrade |

只在请求对象需要跨层复用或独立维护时引入 `dto` 包。仅在一个类内部使用的小型记录可以继续嵌套，服务也无需统一拆成接口和实现类。

### 02 · 包级访问权限阻碍直接拆包

[Product](../src/main/java/cn/heye/model/Product.java) 的字段使用包级访问权限。[TradeService.place](../src/main/java/cn/heye/service/OrderService.java) 直接读取 `p.owner.id`、`p.priceCents`，还直接写入订单和明细的字段。[ReviewService](../src/main/java/cn/heye/service/ReviewService.java) 中也有供控制器调用的包级方法。移动文件后，即使补齐 import，跨包访问仍会编译失败。

- 读取优先使用已有 getter。创建订单、添加明细等关联写入操作可集中到实体方法中，让明细和总金额一起更新。
- 仅开放确实需要跨包调用的类型和方法。不要把所有字段改成 public，也不要批量生成所有 setter。
- 同步检查测试中的直接字段访问、静态导入、嵌套类型和模板依赖的属性名。每次迁移后编译主代码和测试代码。

### 03 · 仓储接口分散，命名无法直接对应实体

[Repositories.java](../src/main/java/cn/heye/repository/) 集中定义了五个接口，另外两个藏在 [ReviewService.java](../src/main/java/cn/heye/service/ReviewService.java) 顶部。建议每个接口独立成文件，统一使用「实体名 + Repository」。

| 现有接口 | 建议名称 |
| --- | --- |
| Accounts | AccountRepository |
| Products | ProductRepository |
| Events | TraceEventRepository |
| Favorites | FavoriteRepository |
| Purchases | PurchaseRepository |
| Lines | OrderLineRepository |
| Reviews | ReviewRepository |

拆分时原样保留查询、实体加载关系和更新条件。尤其要保留 `Products.reserve` 的库存和价格校验、版本号递增逻辑，验证并发购买最后一件商品和扣库存失败后的整单回滚。

### 04 · 账号业务分散在三个控制器

[AccountController.register](../src/main/java/cn/heye/controller/AccountController.java) 和 [DirectoryController.add](../src/main/java/cn/heye/controller/AdminAccountController.java) 各自校验密码、加密并保存账号。农户自行编辑资料时，[DashboardController.update](../src/main/java/cn/heye/controller/DashboardController.java) 还直接调用了 `DirectoryController.profile`。修改一条资料规则需要了解两个页面入口。

建议提取 `AccountService`，提供消费者注册、新增农户、启停账号、更新农户资料等操作。共享密码和资料校验，保留不同角色的权限与创建规则。把写入事务及相关缓存失效事件放到对应服务方法中。控制器保留参数绑定、提示和重定向。

验收时分别检查消费者注册、管理员编辑农户、农户编辑自己资料、停用账号后保留历史订单。控制器之间不再调用业务方法。

## 随分层一并整理

### 05 · 类名不能稳定表达职责

已有 `ReviewService`、`OrderController` 等清晰命名可以沿用。其余建议按职责统一，避免单纯追加后缀。

| 现有类名 | 建议类名 | 理由 |
| --- | --- | --- |
| Catalog | ProductService | 包含商品查询、发布、改价、库存和溯源操作 |
| TradeService | OrderService | 与 OrderController、OrderLine 使用同一业务词汇 |
| Inbox | NotificationService | 与 NotificationController 对应，处理通知写入和已读状态 |
| Basket | ShoppingCart | 明确表示会话购物车 |
| DirectoryController | AdminAccountController | 明确表示管理员的账号管理入口 |
| SharedView | GlobalViewAdvice | 通过 ControllerAdvice 注入公共页面数据并处理异常 |
| Problem | BusinessException | 明确表示可向用户提示的业务异常 |
| MarketCache | ProductCatalogCache | 覆盖商品列表及批次溯源缓存 |

保留 `Purchase` 实体名和 `purchases` 表名。类名调整时同步检查构造器、嵌套类型、事件监听器和测试引用，保持 URL、模板名和 Model 属性名不变。

### 06 · 统计计算与页面组装混在一起

[DashboardController.charts](../src/main/java/cn/heye/controller/DashboardController.java) 负责日期分组、排行和金额计算，[ManageController.dashboard](../src/main/java/cn/heye/controller/ManageController.java) 也直接计算订单统计。两个页面对订单状态的取值不同，例如已付款订单范围与已完成订单收入不能混用。

建议将复杂统计提取到 `DashboardService`，方法名明确标出统计口径。页面专用的简单属性赋值留在控制器。用同一组待付款、已付款、已发货、已完成和已取消订单核对重构前后的数字。

### 07 · 通知业务与 SQL 写在同一个类中

[Inbox](../src/main/java/cn/heye/repository/NotificationRepository.java) 同时拼装通知内容、监听事件、执行 SQL 和更新已读状态。查找通知的数据库操作时容易漏掉这个类。

建议将 SQL 和结果映射集中到 `NotificationRepository`，沿用 JdbcTemplate。服务保留事件处理、通知内容和事务边界。验证库存预警去重、事务回滚不留通知、用户只能读取自己的消息。

## 跨平台启动

### 08 · 源码启动和成品启动缺少对等入口

已保留 Windows 的 [run.bat](../run.bat)，新增 macOS 的 [run.command](../run.command)。两者切换到项目目录后直接运行 Java，源码构建可用 Maven Wrapper。macOS 首次启动找不到 JAR 时会自动构建，Windows 仍需先构建。

Docker 使用 [Compose](../compose.yaml) 启动商城与 Redis，SQLite 存放在独立数据卷中。详见 [README 启动说明](../README.md#快速启动)。macOS 已验证从源码构建、启动和重建容器，Windows 尚未实机验证。

## 验证顺序

1. 先在原始代码上运行 [HeyeApplicationTests](../src/test/java/cn/heye/HeyeApplicationTests.java) 和 [RoleWorkflowTests](../src/test/java/cn/heye/RoleWorkflowTests.java) 中现有的 16 个测试，记录结果。
2. 分批调整访问权限、分包和命名，每批运行测试。将业务逻辑迁移与纯文件移动分开，方便定位回归。
3. 用临时 SQLite 文件验证首次建库和重启，旧库升级只用副本。分别检查关闭缓存和启用 Redis 时的商品查询与溯源。
4. 核对主要页面、表单提交、角色权限和提示信息，确保前端无需配套修改。
