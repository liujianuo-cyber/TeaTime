# 茶语时光（Tea Time）

一套可运行、可演示、可讲解的智慧茶饮点单与高并发优惠券系统。

项目覆盖顾客点单、购物车、订单状态流转、门店制作工作台、限量券秒杀、优惠券核销及可靠消息处理。后端基于 Java 8 和 Spring Boot 2.3.12，前端为 Vue 2 静态页面，通过 Nginx 反向代理访问后端。


## 一、项目功能

### 顾客端

- 手机号验证码登录，Token 存入 Redis，支持持久登录和主动退出。
- 浏览门店在售饮品和杯型 SKU，选择糖度、冰量和数量。
- 购物车按照“用户 + 门店”隔离。
- 到店自取下单，生成 6 位取餐码；支持模拟支付和取消待支付订单。
- 查询本人订单列表与明细。
- 抢购限量优惠券并轮询异步结果。
- 结算时选择可用券，展示原价、优惠和实付金额。
- 用户中心展示脱敏手机号、昵称、注册时间和账号权限。

### 门店端

- 查询当前操作员有权限管理的门店，支持多门店切换。
- 查询门店全部订单并按状态筛选。
- 查看商品明细、取餐码、金额和下单时间。
- 执行开始制作、通知取餐和核销完成。
- 后端始终通过 `tb_shop_operator` 校验权限，不能靠修改前端参数越权。

### 订单状态

```text
待支付(10) → 已支付/待制作(20) → 制作中(30) → 待取餐(40) → 已完成(50)
     └──────────────────────→ 已取消(90)
```

每次修改都携带原状态条件，更新行数不为 1 时拒绝操作，从而防止重复支付、跳过制作、重复核销和并发状态覆盖。

## 二、技术栈

### 后端

- Java 8、Spring Boot 2.3.12、Spring MVC
- MyBatis-Plus 3.4.3、MySQL 8
- Redis、Spring Data Redis、Lettuce、Redis Lua、Redisson
- RabbitMQ、Spring AMQP
- Maven、JUnit 5、Mockito

### 前端

- Vue 2、Axios、HTML、CSS、JavaScript
- Nginx 1.18

## 三、系统架构

```text
浏览器
  │
  ▼
Nginx :8080
  │ /api
  ▼
Spring Boot :8081
  ├── MySQL：用户、门店、菜单、购物车、普通订单、券订单
  ├── Redis：登录态、ID、秒杀库存、购买资格、待投递事件
  └── RabbitMQ：秒杀订单异步削峰和可靠投递
         │
         ▼
      消费者事务落库
```

普通点单使用同步 MySQL 事务；限量券使用 Redis Lua + Redis Outbox + RabbitMQ + MySQL 幂等消费。

## 四、普通点单的数据一致性

客户端只提交门店、购物车项、请求号和可选的领券订单 ID，不提交可信价格。服务端下单时重新校验：

1. 购物车项属于当前用户和当前门店。
2. 饮品与 SKU 仍处于上架状态。
3. 数量处于 1～20，糖度与冰量属于允许集合。
4. 从数据库重新读取 SKU 单价并计算总额。
5. 保存名称、杯型、选项、单价、数量和小计快照。

金额统一以整数分存储。订单、明细、购物车清理及优惠券核销在一个 MySQL 事务中完成。数据库通过 `(user_id, request_no)` 唯一索引约束重复请求，同一请求号再次提交时返回已有订单。

18 位订单 ID 统一序列化为 JSON 字符串，避免超过 JavaScript `Number.MAX_SAFE_INTEGER` 后发生精度丢失。

## 五、优惠券使用闭环

秒杀成功后生成一条独立券订单，状态 1 表示可使用、状态 2 表示已使用。结算时前端只提交 `voucherOrderId`，后端通过 `SELECT ... FOR UPDATE` 锁定券记录，校验用户归属、门店和状态，然后计算：

```text
优惠金额 = min(商品原价, 券面额)
实付金额 = 商品原价 - 优惠金额
```

订单创建成功后使用带原状态条件的更新核销优惠券，防止同一张券并发重复使用。前端不能传入优惠金额。

## 六、Lua 解决了什么问题

### 场景

限量券开抢时，大量请求会同时判断活动时间、库存和一人一单，并尝试扣减库存。如果 Java 分别执行多条 Redis 命令，命令之间可能被其他请求穿插，产生超卖、重复抢购或部分执行。

### 解决方案

[seckill.lua](src/main/resources/seckill.lua) 在 Redis 单线程中一次完成：

```text
检查活动时间
  → 检查库存
  → 检查一人一单
  → 库存减 1
  → 记录用户资格
  → 写 seckill:event:{orderId}
  → 加入 seckill:outbox:pending
```

Lua 主要解决：

- 库存检查与扣减非原子导致的超卖。
- 同一用户并发重复抢购。
- 多次 Redis 网络往返。
- Redis 已扣库存、应用却在记录待处理事件前崩溃的问题。

Lua 只负责 Redis 侧快速资格判断和预扣，不写 MySQL，也不能保证 RabbitMQ 一定收到消息。因此还需要 Redis Outbox 和 RabbitMQ 可靠投递。

## 七、RabbitMQ 解决了什么问题

### 场景

如果抢券请求同步访问 MySQL，瞬时流量会直接冲击数据库连接池并竞争同一库存行；请求线程还必须等待事务完成。原课程使用 JVM 内存队列，进程重启后尚未消费的订单会丢失。

### 解决方案

请求通过 Lua 获得资格后立即返回“已受理”和订单号，MySQL 落库交给 RabbitMQ 消费者：

```text
请求线程：Redis 快速校验 → 发布消息 → 返回 PROCESSING

消费者：消息 → 幂等检查 → MySQL 条件扣库存
      → 写券订单 → 提交事务 → 手动 ACK
```

RabbitMQ 主要解决：

- **削峰填谷**：把突发请求转化为消费者稳定处理的消息流。
- **请求解耦**：接口不等待数据库事务。
- **跨进程可靠传递**：不依赖单个 JVM 内存。
- **失败处理**：异常消息可延迟重试或进入死信队列。
- **水平扩展**：可增加消费者提升落库能力。

可靠性配置：

- 持久化交换机、队列和消息。
- publisher confirm 确认 Broker 是否接收。
- mandatory return 接收不可路由消息。
- 消费者手动 ACK，数据库提交后才确认。
- 异常消息有限重试 3 次，超过上限进入死信队列。
- 无法确定最终结果时标记为 `UNCERTAIN`，不贸然补偿。

核心代码：

- [RabbitConfig.java](src/main/java/com/hmdp/config/RabbitConfig.java)
- [SeckillConsumer.java](src/main/java/com/hmdp/mq/SeckillConsumer.java)

## 八、Redis Outbox 解决故障窗口

Redis Lua 与 RabbitMQ 发布无法放在同一个本地事务，存在窗口：

```text
Redis 已扣库存并记录资格
        ↓
应用在发送 RabbitMQ 前崩溃
```

项目在同一次 Lua 中写入事件详情 `seckill:event:{orderId}` 和待投递集合 `seckill:outbox:pending`。只有 confirm 成功且消息可路由后才移出 pending；confirm nack、发送异常或 mandatory return 都会保留事件。定时任务扫描超时事件重投，应用重启后仍可继续恢复。

confirm 丢失可能造成重复发送，因此系统按“至少一次投递”设计，而不是假设消息只出现一次。

## 九、重复消息与失败补偿

消费者先按订单 ID和 `(user_id, voucher_id)` 查重，再在一个事务中执行 `stock > 0` 条件扣库存和订单写入。数据库包含主键与 `uk_user_voucher` 唯一索引，所以重复消息不会重复扣库存或生成第二条订单。

确定性失败且确认数据库没有目标订单后，执行 [seckill_compensate.lua](src/main/resources/seckill_compensate.lua)：

- 恢复 Redis 库存。
- 删除用户购买资格。
- 将事件标记为 `FAILED`。
- 从待投递集合移除。

数据库连接异常、事务结果未知等情况不会立即补偿，而是重试后进入 `UNCERTAIN` 和死信队列，避免把已经成功落库的订单错误补偿成可再次抢购。

## 十、秒杀结果查询

抢券接口返回 `PROCESSING` 和订单号，客户端轮询结果：

```text
PENDING / SENDING / PUBLISHED：处理中
SUCCESS：数据库订单已创建
FAILED：确定失败并已补偿
UNCERTAIN：进入死信队列，等待核对
```

结果查询优先检查 MySQL。即使订单已提交但 Redis 状态回写失败，也能返回 `SUCCESS`。

## 十一、数据模型

完整脚本：[tea_time.sql](src/main/resources/db/tea_time.sql)

| 表 | 作用 |
|---|---|
| `tb_user` | 用户基本信息 |
| `tb_shop` | 茶饮门店 |
| `tb_shop_operator` | 用户与可管理门店关系 |
| `tb_drink_category` | 饮品分类 |
| `tb_drink` | 饮品 |
| `tb_drink_sku` | 杯型 SKU 与价格 |
| `tb_cart_item` | 用户购物车 |
| `tb_tea_order` | 普通茶饮订单 |
| `tb_tea_order_item` | 订单明细快照 |
| `tb_voucher` | 优惠券定义 |
| `tb_seckill_voucher` | 秒杀时间与数据库库存 |
| `tb_voucher_order` | 用户领券记录 |

## 十二、快速启动

### 环境

- JDK 8+、Maven 3.6+
- MySQL 8、Redis、RabbitMQ
- Windows 前端目录：`D:\HmDianPing\nginx-1.18.0`

### 初始化数据库

只创建和使用 `tea_time`，不访问旧数据库：

```powershell
mysql -u root -p -e "source src/main/resources/db/tea_time.sql"
```

### 环境变量

示例见 [.env.example](.env.example)：

```powershell
$env:TEA_DB_NAME='tea_time'
$env:TEA_DB_USERNAME='root'
$env:TEA_DB_PASSWORD='你的密码'
$env:TEA_REDIS_HOST='127.0.0.1'
$env:TEA_REDIS_PORT='6379'
$env:TEA_REDIS_PASSWORD='你的密码或留空'
$env:TEA_RABBIT_HOST='127.0.0.1'
$env:TEA_RABBIT_PORT='5672'
$env:TEA_RABBIT_USERNAME='guest'
$env:TEA_RABBIT_PASSWORD='guest'
```

### 启动后端

```powershell
mvn clean package
java -jar target/tea-time-0.0.1-SNAPSHOT.jar
```

后端：`http://localhost:8081`

### 启动前端

```powershell
cd D:\HmDianPing\nginx-1.18.0
.\nginx.exe -t
start .\nginx.exe
```

前端：`http://localhost:8080`

## 十三、演示账号与流程

```text
用户 1：13686869696
用户 2：13838411438
门店操作员：用户 1 → 门店 1
演示秒杀券：1001
```

验证码以 DEBUG 日志输出，仅用于本地演示。

推荐演示：登录 → 选规格加购 → 到店自取下单 → 模拟支付 → 门店工作台制作/出餐/核销 → 抢券并轮询成功 → 再次加购并选择优惠券 → 查看原价、优惠和实付 → 用户中心退出。

## 十四、主要接口

```text
# 登录
POST /user/code?phone=手机号
POST /user/login
GET  /user/me
POST /user/logout

# 菜单和购物车
GET    /tea-menu/shops/{shopId}
POST   /cart
GET    /cart?shopId={shopId}
PUT    /cart/{id}?quantity={quantity}
DELETE /cart/{id}

# 顾客订单
POST /tea-orders
GET  /tea-orders
GET  /tea-orders/{id}
POST /tea-orders/{id}/pay
POST /tea-orders/{id}/cancel

# 门店工作台
GET  /merchant/shops
GET  /merchant/orders?shopId=1&status=20
GET  /merchant/orders/{id}
POST /merchant/orders/{id}/making
POST /merchant/orders/{id}/ready
POST /merchant/orders/{id}/complete

# 优惠券
GET  /voucher/list/{shopId}
POST /voucher-order/seckill/{voucherId}
GET  /voucher-order/{orderId}/result
GET  /voucher-order/mine?status=1
```

## 十五、测试与压测

普通测试：

```powershell
mvn test
```

秒杀压测默认不随普通测试运行：

```powershell
mvn '-Dtest=SeckillBenchmarkTest' '-Dtea.benchmark=true' test
```

本机实测：

```text
请求数 / 并发数：1000 / 100
成功受理 / 成功落库：1000 / 1000
受理耗时 / QPS：0.809 秒 / 1236.6
全部消费落库耗时 / 端到端 QPS：2.761 秒 / 362.1
```

受理指标包含 Redis ID、Lua 原子校验与预扣、Redis Outbox 和 RabbitMQ 发布；端到端还包含消费者幂等检查、MySQL 条件扣库存、事务写订单和手动 ACK。

这是本机单次测试，不代表生产容量，也不包含公网、Nginx、HTTP 鉴权和多实例部署开销。压测使用临时券与虚拟用户，结束后自动清理数据。

## 十六、已验证与边界

已验证：

- `mvn clean test package` 构建通过。
- 全新脚本创建 12 张表和示例数据。
- 普通下单、订单明细及完整取餐状态链路。
- 重复请求号幂等、非法状态拒绝、用户和门店越权拒绝。
- 18 位订单 ID 前端无精度丢失。
- 秒杀受理、RabbitMQ 消费及结果查询 `SUCCESS`。
- 优惠券选择、锁定、计算、核销和金额快照。
- 退出后旧 Token 返回 HTTP 401。
- Nginx 配置和前端访问。

未完成生产级故障注入和多机压测，例如 RabbitMQ 集群故障、Redis 主从切换、网络分区和长时间稳定性测试。项目按至少一次投递和幂等消费设计，但本地验证不等同于生产 SLA。

## 十七、简历描述

- 基于 Spring Boot、MyBatis-Plus 和 MySQL 实现茶饮菜单、SKU、购物车、优惠券及到店自取订单，通过服务端价格重算、订单快照、事务和唯一索引保证金额可信与重复提交幂等。
- 设计订单状态机和多门店操作员权限模型，使用带原状态条件的 SQL 防止非法流转，实现顾客隔离及门店制作、出餐、核销工作台。
- 使用 Redis Lua 原子完成活动时间、库存、一人一单和 Outbox 写入，避免高并发超卖、重复抢购以及预扣库存后无可恢复事件。
- 使用 RabbitMQ 异步削峰，结合持久化、publisher confirm、mandatory return、手动 ACK、有限重试、死信队列、幂等消费和补偿 Lua 构建至少一次可靠投递链路。
- 本机完成 1000 请求、100 并发秒杀测试，成功受理及落库均为 1000，受理 QPS 约 1236，消费与 MySQL 落库端到端 QPS 约 362。

## 十八、安全说明

- MySQL、Redis、RabbitMQ 地址及凭证均通过环境变量配置。
- `tokens.txt`、`.env`、`application-local.yaml` 已加入 `.gitignore`。
- 不提交真实 Token、本机密码或第三方 AppSecret。
- 若凭证曾进入 Git 历史，应轮换密码并清理历史，仅添加 `.gitignore` 不能消除泄露。
