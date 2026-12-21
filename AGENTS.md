# AGENTS.md —— Agent 开发约定（AgentGuard）

每次任务开始前先读本文件与 `README.md`；改动代码前先看对应模块现有实现。

## 架构红线（不可违反）

1. **依赖方向只能自下而上**：console-web / 工具服务 → runtime → governance-starter → agent-framework。治理 starter 不得反向依赖 runtime；工具服务之间不得互调。
2. **身份信任链唯一**：userId 只允许出现于 `X-User-Id`（网关注入）与 `RunnableConfig.metadata`（TrustedContext）。任何"从模型参数读取 userId"的新代码都是缺陷；工具服务收到的 userId 由治理拦截器注入。
3. **图节点不做业务**：业务逻辑在工具服务与检索服务；图节点只做编排、记忆、治理、提交。新增编排能力优先实现为 starter 的节点/拦截器，而不是往 runtime 堆代码。
4. **MCP 是工具唯一通道**：runtime 不直连业务库；新增业务工具一律新建 MCP 服务并注册 Nacos（复用 `NacosRegistrar`），工具名与读写分类需同步到 `OrchestrationRegistry.WRITE_TOOLS` 与权限策略。
5. **治理失败必须可观测**：所有拦截/拒绝/篡改都要打 WARN 日志并发审计事件；审计写失败只告警不阻断主流程。

## 编码约定

- Java 21，Spring Boot 4.2 风格；不用 Lombok（与底座工程保持一致）。
- 工具方法返回 JSON 字符串：错误以 `{"error":true,"message":...}` 返回而非抛异常，提示模型如实转述。
- 图 state 一律字符串/列表等可 checkpoint 类型，KeyStrategy 用 ReplaceStrategy 显式注册。
- application.yaml 密钥一律走 `${ENV:default}`；新增配置项同步更新 docker-compose 与 README。
- 中文注释解释"为什么"，不解释"是什么"。

## 测试与验证

- 提交前：`mvn -B -ntp package`（全模块）必须通过；治理规则改动需跑 `agentguard-evaluate` 的 injection-attack 套件并保证通过率不下降。
- 前端：`npm run build:fast` 通过即可，样式从简。
- 每次功能提交附带 Issue 编号（`git commit -m "feat(runtime): xxx (#12)"`）。

## 提交与分支

- 分支名：`feat/<模块>-<主题>`；一个 Issue 一个分支一个 PR；PR 描述写清改动点与验证方式。
- 重建编排图的改动需在 PR 中说明对进行中会话（checkpoint）的兼容性。
