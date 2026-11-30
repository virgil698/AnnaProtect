# NekoProtect

NekoProtect 是基于 CoreProtect 的服务器日志、查询与回滚分支。本分支保持 `net.coreprotect` 包名、原有数据库表前缀、`/co`、`/core` 与 `/coreprotect` 命令，便于从既有 CoreProtect 数据和权限体系迁移；所有插件展示名称、默认输出和配置说明使用 **NekoProtect**。

> 本文档记录 NekoProtect 分支的改动。上游功能说明、API 文档和完整命令语法仍可参阅 [README.md](README.md) 与 CoreProtect 官方文档。

## 运行环境

- 当前 Paper 26.3 API 对应 Java 25；构建和运行 26.3 服务端时使用 JDK/JRE 25。
- Bukkit、Spigot、Paper、Folia、MultiPaper 等 Bukkit API 服务端
- Minecraft API 基线：1.16
- 默认嵌入式数据库：DuckDB

插件描述文件声明了 Folia 支持。数据库工作在后台执行；向玩家发送异步查询结果时会切回玩家所在的 region 调度器。

## 安装与升级

1. 构建或取得 NekoProtect JAR，并放入服务器 `plugins` 目录。
2. 首次启动会生成 `plugins/NekoProtect/config.yml`。
3. 默认数据库为 DuckDB，数据库文件位于插件数据目录。已有 SQLite 数据库可使用本分支提供的 SQLite 到 DuckDB 迁移流程；迁移前务必完整备份插件数据目录。
4. 修改数据库类型、连接地址或并发查询配置后，重启服务器再生效。

从旧 AnnaProtect 版本直接升级时，若新目录尚未包含数据，插件会继续使用已有的 `plugins/AnnaProtect` 数据目录，无需手动移动数据库。

`database-type` 支持 `duckdb`、`sqlite`、`mysql` 和 `clickhouse`。默认值为 `duckdb`。

### 从 SQLite 迁移到 DuckDB

当前数据库类型为 `sqlite` 时，可在**服务器控制台**执行：

```text
co migrate-db duckdb
```

迁移要求 `database-lock: true`。流程会暂停持久化、等待活动数据库连接结束、对 SQLite 执行完整性检查，然后写入 `database.duckdb.migrating` 临时文件。每张表复制后都会校验行数，重建 DuckDB 空间索引，最后才原子切换配置到 DuckDB。目标 DuckDB 文件已存在时不会覆盖；切换失败时会尝试恢复 SQLite 配置，恢复也失败则停止持久化以防止继续写入不确定状态。

## NekoProtect 分支改动

### Issue 对照

| 上游 Issue | NekoProtect 处理结果 |
| --- | --- |
| [#537](https://github.com/PlayPro/CoreProtect/issues/537) | 记录玩家丢出物自然消失。 |
| [#461](https://github.com/PlayPro/CoreProtect/issues/461) | 支持依据记录 ID 精确回滚或恢复单条记录。 |
| [#433](https://github.com/PlayPro/CoreProtect/issues/433) | 提供非阻塞的 PlaceholderAPI 最近修改记录占位符。 |
| [#419](https://github.com/PlayPro/CoreProtect/issues/419) | 提供按权限限制半径、时间和全局操作的能力。 |
| [#468](https://github.com/PlayPro/CoreProtect/issues/468) | 查询结果中的玩家名可点击复制。 |
| [#667](https://github.com/PlayPro/CoreProtect/issues/667) | 记录 `ItemDisplay`、`BlockDisplay` 和 `TextDisplay`。 |
| [#719](https://github.com/PlayPro/CoreProtect/issues/719) | 改进 TNT 及投射物相关爆炸的来源归因。 |
| [#390](https://github.com/PlayPro/CoreProtect/issues/390) | 增加第三方自定义方块 metadata API，不依赖 NMS 或新增数据库表。 |
| [#373](https://github.com/PlayPro/CoreProtect/issues/373) | 增加实体击杀记录模式，可只保留命名实体或重要实体。 |
| [#355](https://github.com/PlayPro/CoreProtect/issues/355) | 控制台可只指定世界执行全局回滚或恢复，不再强制填写用户。 |
| [#344](https://github.com/PlayPro/CoreProtect/issues/344) | 回滚、恢复操作全局互斥，并在状态命令中显示进行中状态。 |
| [#335](https://github.com/PlayPro/CoreProtect/issues/335) | 矿车及带容器矿车通过实体放置监听进入既有生成和回滚链路。 |
| [#333](https://github.com/PlayPro/CoreProtect/issues/333) | 容器查询支持 `#highlight` 纯客户端临时标记。 |
| [#331](https://github.com/PlayPro/CoreProtect/issues/331) | API v14 支持自定义附加数据，并在回滚后发送 `CustomBlockRollbackEvent`。 |
| [#303](https://github.com/PlayPro/CoreProtect/issues/303) | 龙蛋点击传送与相关方块变化进入既有日志链路。 |
| [#298](https://github.com/PlayPro/CoreProtect/issues/298) | 增加单次实体回滚数量保护和 `#force-entities` 显式覆盖。 |
| [#248](https://github.com/PlayPro/CoreProtect/issues/248) | 可隐藏检查器和查询结果中的坐标与传送组件。 |
| [#238](https://github.com/PlayPro/CoreProtect/issues/238) | 村民回滚保留职业、配方、记忆、声望与 gossip 数据。 |
| [#288](https://github.com/PlayPro/CoreProtect/issues/288) | 唱片机放入和取出唱片记录为容器事务。 |
| [#209](https://github.com/PlayPro/CoreProtect/issues/209) | Frost Walker 生成霜冰会记录实际触发玩家，不再只留下匿名自然变化。 |
| [#155](https://github.com/PlayPro/CoreProtect/issues/155) | 刷怪笼放置、破坏、检查器与容器查询显示保存的实体类型；未知旧数据按猪处理。 |
| [#74](https://github.com/PlayPro/CoreProtect/issues/74) | 生物装桶记录为玩家实体移除，倒出桶通过 `BUCKET` 生成原因归因到玩家，均进入实体回滚链路。 |
| [#201](https://github.com/PlayPro/CoreProtect/issues/201) | 增加按玩家聚合的最后登录与长期未登录查询，支持用户筛选、页码和行数。 |

[#198](https://github.com/PlayPro/CoreProtect/issues/198) 的“盗窃”判定仍未实现。它依赖容器跨时间的所有权定义；现有日志没有可靠的容器所有者字段，直接按最后放置者推断会误报共用容器、搬迁和 WorldEdit 场景，因此不会写入不可靠判定。

### 品牌、消息与本地化

- 插件展示名称由 CoreProtect 改为 NekoProtect，不改 Java 包名和数据库兼容标识。
- 聊天、配置与语言输出支持 MiniMessage 颜色和常用装饰标签，同时兼容传统 `&` 颜色代码。
- MiniMessage 兼容层支持命名颜色、十六进制颜色、`<color:...>`、常用文字装饰、重置、换行、渐变和彩虹标签；未知标签原样保留，反斜杠可转义字面标签。
- 启用与关闭日志改为 CMI 风格的固定宽度状态块：分隔线、插件名和字段名使用蓝紫渐变，项目、数据存储、作者及状态说明使用灰色；不再输出旧 Discord 推广文案。
- 物品和方块查询显示名称支持服务端本地化；有自定义物品名时优先显示自定义名称。
- 内置 Minecraft 26.2 的英文 `block`、`item`、`entity` 精确词条，以及刷怪笼所需的中文实体词条；英文和简体中文客户端均不依赖翻译组件即可看到正确名称。
- 刷怪笼以“僵尸刷怪笼”或“Zombie Monster Spawner”等形式显示其保存的实体类型，容器记录可从物品 metadata 读取同一信息。
- 保留现有 CoreProtect 命令和权限节点，避免现有脚本、权限组和数据表失效。
- 将 Bukkit、Spigot 与 Paper 的平台实现集中到 `net.coreprotect.platform`，减少平台专有代码与通用逻辑混杂。

### 平台兼容与调度边界

- 主业务逻辑优先使用 Bukkit/Paper API，不把版本强绑定的 NMS 代码散落在查询、回滚和监听器中。
- 服务端差异集中在 `platform.bukkit`、`platform.spigot` 与 `platform.paper`；仅在功能存在时通过类检测或反射注册现代/旧版 Paper 事件，从而保留较低版本兼容路径。
- 查询线程只做数据库计算。`Chat`、富文本组件、插件通道消息及检查器的玩家反馈均通过统一分发器回到 Folia 玩家所属 region，避免跨 region 调用 Bukkit 实体 API。
- 查询池是固定大小加有界队列：超出队列容量会快速返回“数据库忙”，不会在高峰期持续堆积任务；PAPI 的异步读取也复用同一上限。

### 数据库与性能

- DuckDB 为默认数据库，保留 SQLite、MySQL 和 ClickHouse 选项。
- ClickHouse 使用独立的列式存储实现：启动时校验数据库能力，创建并验证带 `table-prefix` 的表和视图；写入批次带有稳定存储身份、单调递增记录 ID 和高水位状态，重启后会协调未完成批次。
- ClickHouse 要求 25.6+ 服务端和支持持久 UUID 的数据库引擎（自建环境通常使用 `Atomic`）。单个数据库和表前缀只允许一个活动 NekoProtect 写入端；必须保留插件目录下的 `.clickhouse-writer`，不支持复制该文件、多个活动写入端或 Replicated/Distributed 表。
- ClickHouse 按时间清理时会删除完整覆盖的月分区；部分覆盖或带筛选条件时执行精确 mutation。手动 `#optimize` 会额外执行昂贵的 `OPTIMIZE TABLE ... FINAL`，通常不需要。
- DuckDB 使用独立根连接、事务边界处理和空间分段索引，按区块与坐标缩小大范围查询的扫描行数。
- DuckDB 在运行期间会周期性 checkpoint；停服时批量提交已加载实体的位置快照，避免为每个实体单独提交事务并把全部刷盘工作堆到关服阶段。
- DuckDB 查询对区块数、实体键数、所需记录 ID 和过滤器探测量设有上限；超出可安全优化的范围时退化为普通表查询，避免生成失控 SQL。
- DuckDB 的内存、线程数和临时目录容量可配置；初次安装且本机 DuckDB 原生库不可用时，会回退到 SQLite 并更新配置，避免空目录首次启动失败。
- SQLite 连接设置 `busy_timeout` 和 WAL 自动 checkpoint；遇到锁竞争时事务会有限重试，并以限频诊断日志输出暂停、事务、重载和连接状态。
- 数据库重载会取得维护锁并等待活动连接排空，超时后中止重载，而不是在仍有查询时切换连接目标。
- 普通查询、检查器查询与交互检查统一使用有界线程池，避免多人同时查询时无限创建线程或连接。
- 同一发送者的查询会进行节流；分页查询保留游标状态，降低 DuckDB 大结果集翻页时的重复扫描。
- Folia 下异步查询完成后的玩家消息会切回玩家所在 region。
- 物品元数据序列化会对不受支持的类型做定向清理和诊断，避免单条异常物品中断整个消费批次。
- 自动清理可按天在后台执行，`auto-purge` 支持 `7d`、`12w`、`6mo` 等保留周期，`auto-purge-time` 支持服务器本地时间的 `HH:mm` 调度；默认关闭。SQLite、MariaDB/MySQL 与 DuckDB 使用 `auto-purge-batch-size` 和 `auto-purge-batch-delay` 分批清理，避免长时间独占数据库；清理、手动 purge、数据库迁移/转换和消费者暂停之间会互相协调，服务器停止时会取消未完成的自动任务。

配置文件中的查询并发参数：

```yml
# 同时执行的数据库查询数量，默认 2
lookup-max-threads: 2

# 等待中的查询数量，默认 32；队列满时会提示数据库忙
lookup-queue-size: 32
```

应按数据库性能调整这两个值。DuckDB 通常保持较小并发更稳定；远程 MySQL/ClickHouse 可以在监控连接池、CPU 和响应时间后逐步上调。

DuckDB 资源参数也可按主机资源调整：

```yml
duckdb-memory-limit: 512MB
duckdb-threads: 3
duckdb-max-temp-directory-size: 10GB
```

内存上限控制 DuckDB 缓冲区，临时目录上限用于溢写数据，不代表预先分配的磁盘空间。

### 查询与回滚增强

- 新增长期未登录查询，聚合每个玩家最后一条登录记录，不扫描到 Java 内存后再去重：

```text
/co lookup a:lastlogin inactive:30d
/co lookup a:lastlogin inactive:30d u:Anna,Virgil rows:20
```

  `inactive:` 必填，支持 `y`、`mo`、`w`、`d`、`h`、`m`、`s` 与组合格式，例如 `1w2d`。没有任何登录记录的玩家也会列出。查询按“最后登录最早”排序，可继续使用结果下方按钮或 `/co l <页码>` 翻页；需要 `coreprotect.lookup.session` 权限。

- 日志中的玩家名称可点击复制，覆盖普通查询、检查器、容器、交互和告示牌记录；旧客户端会退化为普通文本或建议命令。
- 方块检查结果会显示记录 ID，例如 `[12345]`。
- 支持精确处理单条方块/实体生成记录：

```text
/co rb record:12345
/co restore record:12345
```

  此操作只处理该 ID 对应记录，不会扩展为同时间段的关联物品回滚。执行前请先通过检查器确认记录 ID。

- 新增可选的细粒度权限上限，适合为管理组限制高开销操作：

```text
coreprotect.lookup.radius.<半径>
coreprotect.lookup.time.<秒数>
coreprotect.lookup.global

coreprotect.rollback.radius.<半径>
coreprotect.rollback.time.<秒数>
coreprotect.rollback.global

coreprotect.restore.radius.<半径>
coreprotect.restore.time.<秒数>
coreprotect.restore.global
```

  `nekoprotect.` 前缀也可用于上述细粒度节点，旧 `annaprotect.` 前缀作为兼容别名继续可用。未授予任何数值限制节点时，行为与原有 CoreProtect 权限一致；授予了数值节点后，`#global` 还需要对应的 `.global` 权限。

- 基于 DuckDB 的方块、容器、交互和实体查询复用空间索引与游标分页；非 DuckDB 后端继续使用已有索引与查询逻辑。
- 回滚批处理会依据 tick 时长调整处理预算并让出 tick；实体回滚保留生成记录和当前位置关联，降低大量实体恢复对单 tick 的压力。
- 查询、回滚、数据库重载、数据清理和数据库迁移之间使用操作状态协调；互斥操作会给出明确的忙碌提示，而不是并发修改同一数据库状态。
- 同一时刻只允许一个正式回滚或恢复任务运行；`/co status` 会显示当前存在活动任务。
- 控制台可使用 `w:<世界>` 与时间参数执行该世界的全局回滚，不必再补 `u:#global`。

回滚和检查器安全参数：

```yml
# 0 表示关闭保护；超过正数阈值时需在命令中附加 #force-entities
rollback-entity-limit: 0

# 隐藏检查器、容器、交互和告示牌结果中的坐标/传送组件
hide-inspector-coordinates: false

# all、named 或 important
entity-kill-mode: all

# /co l ... a:container #highlight 的显示秒数和单次最大标记数量
container-highlight-duration: 5
container-highlight-max: 32
```

容器标记只向发起查询的玩家发送临时方块变化，不会修改服务端世界；Folia 下读取方块和发送玩家数据分别切到对应 region/entity 调度器。

### 自定义方块数据 API

API 版本提升到 14。第三方插件可把自定义方块关联到一个原版宿主方块：

```java
api.logPlacement(user, blockState, "itemsadder.furniture", jsonPayload);
api.logRemoval(user, blockState, "itemsadder.furniture", jsonPayload);
```

集成 ID 只接受小写字母、数字、点、下划线和连字符，最长 64 字符；payload 使用 UTF-8，最大 8 KiB。数据写入现有方块 metadata 列，不保存任意 Java/Bukkit 对象。

实际回滚或恢复完成宿主方块修改后会发送 `net.coreprotect.event.CustomBlockRollbackEvent`。监听方可通过 `getIntegrationId()`、`getPayload()`、`getLocation()`、`getOperation()` 和 `shouldBePresent()` 恢复自己的数据；事件可能在异步或 Folia region 线程触发，监听方不应假定它始终位于 Bukkit 主线程。

### 日志前置事件 API

`net.coreprotect.event.CoreProtectPreLogEvent` 在日志写入前触发并可取消。API v14 在保留旧版构造方法的同时提供动作上下文：`getAction()`、`getActionId()`、`getMaterial()`、`getEntityType()`、`getMessage()`，并允许插件通过 `setUser()` 和 `setLocation()` 修正归因。事件覆盖方块放置/破坏、玩家交互、实体击杀/生成、容器和物品事务、命令、告示牌及实体交互等动作；取消事件即可阻止对应记录写入。设置用户或位置时会拒绝空值，监听器仍应遵守 Bukkit/Folia 的线程边界。

### Networking API

NekoProtect 保留并实现 Networking protocol 1，供客户端模组通过 Bukkit Plugin Messaging 接收查询结果。客户端先在 `coreprotect:handshake` 发送模组版本、模组 ID 和协议号；协议匹配且玩家拥有 `coreprotect.networking` 后，服务端返回注册确认，并允许通过 `coreprotect:data` 接收四类数据包：普通方块/容器/物品数据、信息/登录数据、聊天或告示牌消息、用户名变更。数据包包含时间、玩家、目标、数量、坐标、世界，以及回滚状态、容器标记等字段。

只有完成握手且拥有权限的玩家会收到数据；玩家退出时会移除注册状态。开启 `network-debug: true` 后，拥有权限的玩家可使用 `/co network-debug [2|3|4]` 发送测试包并在控制台查看协议字段，协议版本不匹配时不会建立连接。

### PlaceholderAPI

安装 PlaceholderAPI 后，NekoProtect 会以软依赖方式注册内部扩展。PAPI 未安装时插件仍可正常运行。

占位符以玩家当前准星 5 格内方块的最近一条记录为准，首次读取异步加载并返回空值，随后 1.5 秒内复用缓存，不会在主线程执行数据库查询。

| 占位符 | 说明 |
| --- | --- |
| `%nekoprotect_lastmodified%` | 最近修改者名称 |
| `%nekoprotect_lastmodified_user%` | 最近修改者名称 |
| `%nekoprotect_lastmodified_break%` | 最近操作是否为破坏，`yes` 或 `no` |
| `%nekoprotect_lastmodified_action%` | `break`、`place` 或 `interaction` |
| `%nekoprotect_lastmodified_time%` | 最近记录的 Unix 时间戳 |
| `%nekoprotect_lastmodified_exists%` | 是否找到记录，`yes` 或 `no` |

旧 `%annaprotect_lastmodified...%` 与 `%coreprotect_lastmodified...%` 前缀作为兼容别名继续可用。构建时 PlaceholderAPI 以 `provided` 依赖引入，不会被打包进 NekoProtect。

### 日志覆盖补充

- 玩家丢出的物品自然消失会记录为销毁事件，可通过下列配置关闭：

```yml
item-despawns: true
```

- `ItemDisplay`、`BlockDisplay` 和 `TextDisplay` 会记录生成与移除，并进入既有回滚链路。
- TNT 爆炸会优先保留其点燃来源：玩家来源记录玩家名，实体来源记录实体类型；苦力怕、火球、恶魂、凋灵等既有爆炸归因继续保留。
- 生物装桶和倒出桶需要保留默认开启的 `buckets`、`entity-kills` 与 `entity-spawns`，以完整记录移除和重新放置两个方向。

## 构建

项目使用 Maven，产物名为 `NekoProtect`。当前依赖的 Paper 26.3 API 由 Java 25 编译，因此本地构建需使用 JDK 25；源码仍保持 `--release 11`。安装 Maven 后执行：

```powershell
mvn package
```

本地验证应至少包含主源码编译和测试。当前测试覆盖 MiniMessage 兼容、物品展示、本地 SQLite/DuckDB 行为、SQLite 到 DuckDB 迁移、容器快照、有界查询线程池和细粒度权限限制。

## 兼容性说明

- 数据库表和包名仍使用 `coreprotect`，这是刻意保留的兼容边界。
- `coreprotect.*` 保持为主要权限前缀；仅新增的细粒度限制同时接受 `nekoprotect.*`，并兼容旧 `annaprotect.*`。
- 配置中原有的 `CoreProtect` 文案会在输出阶段替换为 NekoProtect。
- 升级、转换数据库、执行全局回滚或执行 `record:<id>` 回滚前，请先备份 `plugins/NekoProtect` 数据目录。

## 上游与许可

NekoProtect 基于 CoreProtect 源码维护，遵循仓库中的 [LICENSE](LICENSE)。上游项目链接、完整命令参考和 API 资料见 [README.md](README.md)。
