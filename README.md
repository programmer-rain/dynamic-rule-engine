# RuleCraft · 动态规则引擎实验室

一个用于**教学与课堂演示**的全栈动态规则引擎 Demo：运营在网页上拖拽配置规则、只读试算、灰度发布、秒级回滚，后端运行时热加载执行——**改规则不再需要改代码发版**。

- 前端：Vue 3 + TypeScript + Element Plus（可视化规则编排器）
- 后端：Java 17 + Spring Boot 3 + Aviator 表达式沙箱 + H2 内存库
- 零外部依赖：不需要 MySQL / Redis / MQ，克隆下来就能跑

## 功能亮点

| 模块 | 能力 |
|---|---|
| 可视化编排 | 树形规则编辑（AND / OR / NOT 分组嵌套，最大 5 层）、拖拽排序、撤销（30 步）、Ctrl+S 保存、脏检查 |
| 结构化 DSL | `GROUP / CONDITION / EXPR` 三种节点，14 种条件操作符，字段白名单 + 元数据驱动表单 |
| 只读试算 | Dry-Run 不写日志，返回**节点级命中轨迹**（TRUE / FALSE / SKIPPED），编辑器红绿高亮归因 |
| 表达式沙箱 | Aviator 独立实例：函数白名单 + 危险模式拦截，禁止反射 / IO / 线程 |
| 发布中心 | 乐观锁防并发覆盖、发布表只增不改（全量审计）、灰度按 `userId` 哈希分桶 |
| 热更新 | 事务提交后整包替换内存快照（`AtomicReference`），执行端零停机、无锁读取 |
| 版本管理 | 历史版本 JSON 并排对比、一键回滚 |
| 稳定性 | 条件预编译 + Caffeine 有界缓存、IN/REGEX 预编译、短路求值、按代价重排、超时降级（默认 200ms） |
| 执行审计 | 每次业务执行落日志，页面可查最近命中记录 |

## 技术栈

| 端 | 技术 | 许可证 |
|---|---|---|
| 前端 | Vue 3.5 / TypeScript 5.6 / Vite 6 / Element Plus 2.8 / Pinia 2.2 / vuedraggable 4.1 | MIT |
| 后端 | Java 17 / Spring Boot 3.3 / Caffeine / Aviator 5.4 / H2 2.x / JUnit 5 | Apache-2.0 / LGPL-3.0(Aviator) / EPL-MPL(H2) |

完整依赖许可清单见 [NOTICE](./NOTICE)。

## 快速开始

**环境要求**：JDK 17+、Maven 3.8+、Node.js 18+

### Windows 一键启动

```powershell
.\start-demo.ps1
```

脚本会自动安装前端依赖（首次），并开两个终端分别启动前后端。

### 手动启动（任意平台）

```bash
# 终端 1：后端（http://localhost:8080）
cd backend
mvn spring-boot:run

# 终端 2：前端（http://localhost）
cd frontend
npm install
npm run dev
```

两个服务就绪后，浏览器打开 **http://localhost**，看到右上角「引擎已连接」即成功。

> 前端开发服务器已配置代理：`/api` → `http://localhost:8080`，无需处理跨域。
> 前端固定使用 **80 端口**（`strictPort`），若被占用（如本机 IIS）请先释放，启动时会明确报错而不是静默换端口。

### 冒烟验证

```powershell
.\verify-demo.ps1    # 4 步：元数据 → 预置规则 → 只读试算 → 业务执行写日志
```

预期输出：`PASS: metadata=10, rules=3, dryRunNodes=..., executionHit=True`

## 项目结构

```
rule-engine-demo/
├── backend/                          # Spring Boot 后端
│   └── src/main/java/com/rain/ruleengine/
│       ├── engine/                   # 引擎核心
│       │   ├── RuleCompiler.java     #   条件树 → Predicate 编译（短路/预编译/重排）
│       │   ├── ExpressionSandbox.java#   Aviator 沙箱（白名单 + 危险拦截）
│       │   ├── RuleEngine.java       #   dryRun / execute + 超时降级 + trace 回填
│       │   ├── RuleSnapshotHolder.java#  AtomicReference 内存快照热替换
│       │   └── RuleValidator.java    #   DSL 校验（深度/白名单/NOT 约束）
│       ├── service/                  # 规则管理、发布/回滚、字段元数据目录
│       ├── repository/               # JdbcTemplate 实现（含乐观锁）
│       └── controller/               # REST API
├── frontend/                         # Vue 3 前端
│   └── src/
│       ├── stores/editor.ts          # 归一化节点 Store + 撤销栈 + DSL 序列化
│       ├── components/               # 规则树/条件/取值/动作编辑器、试算面板、版本抽屉
│       └── api/                      # REST 封装
├── start-demo.ps1                    # Windows 一键启动
├── verify-demo.ps1                   # 冒烟验证脚本
├── LICENSE                           # MIT
└── NOTICE                            # 第三方依赖许可清单
```

## 课堂演示路线（推荐）

1. **认识 DSL**：打开页面，切换左侧 3 条预置规则（风控 / 发券 / 打标），讲树形结构与字段白名单
2. **试算归因**：右侧「只读试算」切换 3 组示例 facts（命中 / 未命中 / 风控场景），观察节点红绿高亮，讲短路求值与 SKIPPED
3. **热更新**：改一个条件 → 保存（版本号 +1）→ 发布 → 场景模拟，讲"事务提交后刷快照"
4. **灰度发布**：再次修改并发布，灰度拉到 30%，用不同 `userId` 执行观察分桶命中
5. **回滚与审计**：打开版本抽屉，JSON 对比两个版本，一键回滚，讲"发布表只增不改"

## 核心设计速览

### DSL 契约（前后端共用）

```json
{
  "type": "GROUP",
  "op": "AND",
  "children": [
    { "type": "CONDITION", "field": "order.amount", "op": "GTE", "value": 200 },
    { "type": "GROUP", "op": "NOT", "children": [
      { "type": "CONDITION", "field": "user.isVip", "op": "EQ", "value": true }
    ]},
    { "type": "EXPR", "expr": "math.max(amount, 0) >= 100" }
  ]
}
```

### 执行链路

```mermaid
flowchart LR
  UI[可视化编辑器] -->|保存/发布| SVC[规则服务<br/>校验+乐观锁]
  SVC --> DB[(H2<br/>rule_def / rule_published)]
  SVC -->|事务提交后| SNAP[内存快照<br/>AtomicReference 整包替换]
  BIZ[业务执行请求] --> ENG[执行引擎<br/>灰度选版本 → 编译缓存 → 超时降级]
  ENG --> SNAP
  ENG -->|命中结果 + 节点轨迹| BIZ
```

### 关键决策

| 决策 | 为什么 |
|---|---|
| 树形 DSL 而非字符串 | 可校验、可视化、可灰度对比，前后端共用一份模型 |
| 编译为 `Predicate` 而非逐次解释 | 一次编译多次执行；IN 预编译 HashSet、REGEX 预编译 Pattern |
| 快照整包替换 | 读取端无锁、无中间态，天然避免"改到一半"的脏读 |
| 发布表只增不改 | 全量审计 + 秒级回滚，回滚只是"指回旧版本" |
| 灰度按 userId 哈希分桶 | 同一用户体验一致，无需额外存储分桶结果 |

## API 一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/meta?scene=` | 字段元数据（类型/操作符/控件） |
| GET / POST | `/api/rules` | 规则列表 / 保存草稿 |
| GET / DELETE | `/api/rules/{id}` | 规则详情 / 删除 |
| POST | `/api/rules/{id}/publish` | 发布（`expectedVersion` 乐观锁 + `grayRatio`） |
| POST | `/api/rules/{id}/rollback/{version}` | 回滚到指定版本 |
| GET | `/api/rules/{id}/versions` | 历史版本快照 |
| POST | `/api/rules/dry-run` | 只读试算（不写日志，返回节点轨迹） |
| POST | `/api/rules/execute` | 业务执行（写执行日志） |
| GET | `/api/traces?limit=` | 最近执行日志 |

## 测试

```bash
cd backend
mvn test    # 6 个用例：编译短路、数值归一化、沙箱拦截、NOT 约束、试算/执行隔离、发布回滚快照替换
```

## 注意事项

- 数据库为 **H2 内存库**（`jdbc:h2:mem:rule_demo`），后端重启后数据重置为 3 条预置教学规则
- H2 控制台：`http://localhost:8080/h2-console`（JDBC URL `jdbc:h2:mem:rule_demo`，用户 `sa`，空密码），仅用于教学观察
- 动作执行（发券 / 拦截 / 打标等 9 种）在 Demo 中返回**模拟结果**，接入真实系统时替换为对应执行器即可
- 超时与嵌套上限可配：`app.rule.execute-timeout-ms`（默认 200）、`app.rule.max-depth`（默认 5）

## 许可证

项目源码基于 [MIT License](./LICENSE) 开源，可自由用于教学、学习与二次开发。
第三方依赖均为宽松开源许可（MIT / Apache-2.0 / EPL / MPL / LGPL-3.0），详见 [NOTICE](./NOTICE)；
其中 Aviator 为 LGPL-3.0，若将本代码用于闭源商业产品，请保持 Aviator 以动态链接（Maven 依赖）方式引入。
