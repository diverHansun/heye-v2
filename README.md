# 禾野鲜选 · 基于 Spring Boot 的农产品溯源与助农商城系统

面向消费者、农户和管理员的课程项目。消费者按批次查询农产品来源，跨店结算时系统按农户拆单。农户在工作台处理订单、查看库存预警，管理员负责账号、评价和销售统计。

## 从 GitHub 获取源码并启动

GitHub 仓库和 **Code → Download ZIP** 提供源码。请先安装 JDK 17 或 21。使用 IntelliJ IDEA 打开 `pom.xml`，加载 Maven 项目并运行 `cn.heye.HeyeApplication`。已有 Git 和 Maven 也可以在终端执行以下命令。

```sh
git clone https://github.com/tranishedhyx/heye-v2.git
cd heye-v2
mvn spring-boot:run
```

首次启动会在工作目录生成 SQLite 演示库。源码仓库不含个人数据库或预编译 JAR。需要 Redis 和可视化时，在项目目录打开另一个终端，按下文第二步启动 Docker 服务。仅体验商城时可以先使用 SQLite。

## 本机访问地址

**商城首页 [http://localhost:18080/](http://localhost:18080/)　｜　Redis 缓存可视化 [http://localhost:5540/](http://localhost:5540/)**

**Windows 完整包快速启动**　先装好 JDK 17 或 21 并打开 Docker Desktop。在解压后的 `heye-v2` 文件夹里执行 `docker compose --profile tools up -d`，再双击 `run.bat`，等商城启动后打开上面两个网址。`localhost` 指的是当前电脑。

| 要做什么 | 本机地址或端口 | 怎么用 |
| --- | --- | --- |
| 逛商城、查溯源 | [http://localhost:18080/](http://localhost:18080/) | 浏览器打开，首页无需登录 |
| 切换消费者、农户或管理员 | [http://localhost:18080/login](http://localhost:18080/login) | 点击演示账号自动填入，再点登录 |
| 查看 Redis 缓存 | [http://localhost:5540/](http://localhost:5540/) | 浏览器打开 Redis Insight，进入 Browser |
| Spring Boot 连接 Redis | `127.0.0.1:6380` | 本机程序连接用，浏览器无需打开 |
| Redis Insight 容器连接 Redis | `redis:6379` | 本项目 Compose 网络内的地址，选 DB 0 |

## 第一次运行

完整包自带 `heye.jar` 和演示数据库，安装 JDK 17 或 21 即可启动商城。SQLite 使用项目目录中的 `heye.db`，无需另装数据库服务。想同时看缓存，请先安装并打开 Docker Desktop。

### 第一步　进入项目目录

克隆仓库后进入 `heye-v2` 目录。下载 ZIP 的用户请先解压，进入能看到 `pom.xml`、`compose.yaml` 和 `run.bat` 的文件夹。Windows 下可以在文件夹地址栏输入 `powershell` 并回车。后面的命令都在这个目录执行。

### 第二步　启动 Redis 和可视化网页

如果这台电脑已有可用的 Redis（本机 6380）和 Redis Insight（网页 5540），直接沿用，跳到第三步。新电脑执行以下命令，首次运行需联网拉取镜像。

```powershell
docker compose --profile tools up -d
```

这条命令同时启动 Redis 和 Redis Insight，商城要在下一步单独启动。只需要 Redis 时，执行 `docker compose up -d redis` 即可。只想先看商城也可以跳过这一步，缓存不可用时系统会直接查询 SQLite。

### 第三步　启动商城

- **完整包**　Windows 双击 `run.bat`，或在 PowerShell 输入 `.\run.bat`。其他系统在项目目录运行 `java -jar heye.jar`。保留启动窗口。
- **源码包**　用 IntelliJ IDEA 打开 `pom.xml`，选择 JDK 17 或 21，加载 Maven 依赖，运行 `cn.heye.HeyeApplication`，工作目录选项目根目录。也可安装 Maven 后依次执行 `mvn clean package` 和 `java -jar target/heye-1.0.0.jar`。仅源码包没有预编译 JAR，首次启动会创建演示库。

看到 `Started HeyeApplication` 后，打开 [http://localhost:18080/](http://localhost:18080/)。已经启动的商城不用重复运行。若浏览器无法访问 localhost，可改用 [http://127.0.0.1:18080/](http://127.0.0.1:18080/)，同一轮登录请一直使用同一个主机名。

## 在 Redis Insight 里看到商城缓存

1. **生成缓存。** 打开[商城首页](http://localhost:18080/)，再打开[百花蜜溯源 HY202606](http://localhost:18080/trace?code=HY202606)。这两页分别读取商品目录和百花蜜的生产档案。
2. **选中数据库。** 打开 [http://localhost:5540/](http://localhost:5540/)，按页面提示完成首次设置，点击连接 **禾野鲜选**。原有环境如果显示 `local-redis:6379`，并已连接商城使用的 Redis，可直接点它。没有连接时按下表手动添加。
3. **查看缓存键。** 进入左侧 **Browser**，选择 **DB 0**，在键名筛选框输入 `heye:*`，回车并刷新列表。树形视图中展开 `heye` 和下一层版本号。
4. **读懂内容。** 点开末尾为 `catalog` 的键可以看商品列表，点开末尾为 `trace:HY202606` 的键可以看百花蜜档案。两者类型都是 String，右侧显示格式选 **JSON**，在溯源档案中展开 `steps` 就能看到生产环节。
5. **验证缓存命中。** 用 `admin` 登录[平台工作台](http://localhost:18080/admin/dashboard)，记下 Redis 命中次数。另开标签页连续访问同一个[百花蜜溯源页](http://localhost:18080/trace?code=HY202606)两次，再刷新工作台。缓存有效时命中次数会增加。如果之前已查过，两次都可能命中。

### 数据库列表为空时怎么填

在 Redis Insight 选择 **Add Redis Database**。以下两种连接方式按工具的运行位置选一种。项目默认使用 DB 0，用户名可用 `default`，密码留空。

| 工具运行位置 | Host | Port | 连接地址 |
| --- | --- | --- | --- |
| 上面用 Compose 启动的 Redis Insight 网页 | `redis` | `6379` | `redis://redis:6379/0` |
| 直接装在电脑上的 Redis 桌面客户端 | `127.0.0.1` | `6380` | `redis://127.0.0.1:6380/0` |

项目将电脑的 `6380` 映射到 Redis 容器内的 `6379`。电脑上另外安装的 `127.0.0.1:6379` 可能是另一套 Redis。上表第一行的主机名 `redis` 仅在同一个 Compose 网络内有效。

### 常见问题

| 现象 | 处理方法 |
| --- | --- |
| 商城能打开，5540 打不开 | 在项目目录执行 `docker compose --profile tools ps`。如果没有运行中的 `redisinsight`，执行 `docker compose --profile tools up -d`，等待启动后访问 [http://127.0.0.1:5540/](http://127.0.0.1:5540/)。 |
| Redis Insight 有连接却看不到键 | 先打开商城首页和一条溯源记录，确认选择 DB 0，再用 `heye:*` 刷新。缓存写入 5 分钟后过期，重新访问即可生成。用户、订单、评价保存在 SQLite。 |
| 工作台显示“已回退至 SQLite” | 使用本项目 Compose 时执行 `docker compose exec redis redis-cli ping`，正常应返回 `PONG`。确认应用连接的是本机 6380，等待约 15 秒后重新访问商城，再刷新工作台。 |
| 提示端口已占用 | 先确认原服务是否已在运行。商城需要改端口时，在同一 PowerShell 窗口执行 `$env:SERVER_PORT="18081"`，再运行 `.\run.bat`，浏览器地址相应改为 `http://localhost:18081/`。 |

停止商城时在启动窗口按 Ctrl+C。本次用 Compose 启动的 Redis 和可视化服务可以用 `docker compose --profile tools stop` 停止。Windows 启动脚本优先选择 `target/heye-1.0.0.jar`。已有其他 Redis 环境时，可在启动商城前设置 `REDIS_HOST`、`REDIS_PORT` 和 `REDIS_PASSWORD`。

参考 [Redis Insight 的 Docker 安装说明](https://redis.io/docs/latest/operate/redisinsight/install/install-on-docker/)和[预设数据库连接配置](https://redis.io/docs/latest/operate/redisinsight/configuration/)。

## 角色入口

在本机 [登录页](http://127.0.0.1:18080/login) 选择“用户”“商户”或“管理员”即可填入对应的演示账号和密码，再点击“登录”。“更多商户”可选择其他店铺。仅本机回环访问且服务绑定回环地址时显示，停用账号自动隐藏。设置环境变量 `HEYE_DEMO_ACCOUNTS=false` 后重启可关闭这个区域。

| 账号 | 密码 | 入口与职责 |
| --- | --- | --- |
| buyer | buyer123 | [我的订单](http://127.0.0.1:18080/orders) 和 [我的评价](http://127.0.0.1:18080/reviews)。每条已收货明细可以提交一次 1 至 5 星和文字评价 |
| farmer | farm1234 | 青禾果园，脐橙和蜂蜜 |
| field | farm1234 | 北溪家庭农场，草莓和蓝莓 |
| grain | farm1234 | 稻香合作社，大米、玉米和小米 |
| garden | farm1234 | 云岭小院，番茄和茶叶 |
| admin | admin123 | [平台工作台](http://127.0.0.1:18080/admin/dashboard)，管理用户、农户、商品批次、订单和评价，查看全站统计与 Redis 状态 |

四个农户账号从 [农户工作台](http://127.0.0.1:18080/farmer/dashboard) 进入，只展示自己经营的商品和销售订单。普通窗口与隐私窗口可同时演示买家、农户。请只使用虚构信息，支付为模拟操作，物流单号手工填写。程序默认仅监听本机。

## 看懂工作台

- 提交订单时预留库存，默认 30 分钟内付款。订单页显示付款截止时间，系统启动时及之后每隔 15 秒检查超时订单。超过截止时间无法付款，超时取消与手动取消都会返还库存并通知农户。启动前可设置环境变量 `HEYE_PAYMENT_TIMEOUT_MINUTES` 为正整数，已经记录的截止时间保持不变。
- 农户可以买其他店铺的商品，不能购买或评价自己店铺的商品。登录前加入购物车的自家商品需要移除后再结算。
- 修改销售设置时系统会核对商品版本。若打开页面后发生扣库存、返还库存或其他商品设置变更，保存会被拒绝，请核对最新数据再提交。
- 今日订单按运行电脑的本地日期和下单时间筛选，包含已取消订单。待发货卡片包含全部日期的已付款未发货订单。按下单日统计实付金额，包含待发货、待收货和已完成状态。原经营后台的已完成交易额仍只统计已确认收货的订单。
- 销售分析可切换 7 天或 30 天，包含每日实付、订单状态、按已售件数排序的商品榜。管理员可查看各农户实付金额排行。点击金额卡片或经营导航进入分析页。
- 农户在前台页面每 15 秒查询一次未读消息，切回标签页会立即查询。顶部铃铛提供未读数字和新消息提示，可查看详情、单条标记或全部已读。工作台的统计卡片和订单表在重新打开或刷新时更新。关闭浏览器期间消息保存在 SQLite，不发送短信或系统推送。
- 库存预警默认为 10 件，在“商品与库存 → 管理批次”单独设置。上架状态下库存小于或等于预警值会提醒一次。补货超过阈值后可再次触发。下架不影响历史订单和溯源。
- 账号停用后不能登录，已有会话下一次访问业务页面时失效。停用农户后商品暂停销售，管理员仍可处理存量订单。恢复账号后原有上架商品重新可售。管理员可隐藏或恢复评价，隐藏内容不计入平均分。

## 数据与升级

- 主库是当前工作目录下的 `heye.db`。个人使用的新版目录与旧项目使用不同的数据库文件，分别写入，互不自动同步。分享时只发送重新制作的完整包或源码包，两者均不含个人订单。个人备份含原始数据库，请勿发送给组员。
- 旧版本升级时保留原库，先把数据一致的备份副本放在独立目录中，用 `HEYE_DB` 指向副本，再启动新版。不要让两个应用实例同时写入同一个文件。新机没有数据库时会自动建表和初始化演示账号，无需安装独立数据库服务。
- [建表脚本](src/main/resources/schema.sql) 新增 reviews 和 notifications。账号启用状态、库存预警值由 [DatabaseUpgrade](src/main/java/cn/heye/DatabaseUpgrade.java) 在旧表缺少字段时补齐。通过唯一事件键为尚待付款、待发货的历史订单补消息，重启不重置已读状态。原商品与生产批次仍一一对应。
- Redis 只缓存公开目录与批次档案，TTL 为 5 分钟。商品、库存或农户信息变动提交后换用新缓存版本。两个进程的键空间各自独立。连接失败时直接查 SQLite，15 秒后下一次查询再尝试。可在管理员后台查看累计命中数，反复打开 [脐橙溯源](http://127.0.0.1:18080/trace?code=HY202602) 后刷新后台验证。
- 包含 16 项自动化测试。运行 `mvn test` 使用独立的内存 SQLite。更多信息见 [课程实验报告](docs/禾野鲜选-农产品溯源与助农商城系统实验报告.pdf)、[五人分工与验收](docs/team.md)、[只读验收 SQL](docs/queries.sql)、[演示数据](src/main/resources/data.sql)。

## 一批一码与生产档案

同一批次的包装和订单共用一个溯源码。相同品种的新批次要重新发布，系统生成新码。追加生产记录或调整价格、库存均不会换码。商品详情、订单中的溯源链接和二维码都指向该批次的档案。

在[溯源查询](http://127.0.0.1:18080/trace)切换示例批次，比较脐橙的糖度检测、大米的分仓烘干、百花蜜的离心取蜜和绿茶的杀青。9 个示例批次共有 70 条虚构的生产记录，日期仅用于课程演示。同日记录按添加顺序展示，具体时刻写在详情里。

发布时按分类和名称推荐环节，也可以选择通用记录。新批次只保存实际提交的首条记录，后续由农户或管理员按实际发生日期追加。原发布接口不传 `firstStage` 时仍使用“生产管理”。升级时仅替换与旧版四条示例记录完全一致的档案，已修改或追加的批次保留原样。

该项目以课程演示为目标。二维码默认指向当前访问地址，手机无法直接打开电脑回环地址。若在可信教学网络演示，需配置 `SERVER_ADDRESS` 和手机可访问的 `HEYE_PUBLIC_URL`。请勿将默认演示账号部署到公网。
