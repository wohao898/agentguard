# 上游回馈材料（spring-ai-alibaba-examples）

> 用途：将本项目的治理能力以"示例 + 攻击评测集"形式回馈底座社区，形成可核验的开源贡献。
> 提交方式：fork `alibaba/spring-ai-alibaba-examples` → 新建 `governance/agentguard-governance-example` 目录 → 提交下列内容 → 发起 PR。

## 拟提交内容清单

| 内容 | 来源（本仓库路径） |
|---|---|
| 治理拦截器三件套（身份注入/参数策略/结果防注入） | `agentguard-governance-starter/src/main/java/com/agentguard/governance/interceptor/` |
| 策略引擎与 YAML 规则模型 | `agentguard-governance-starter/.../policy/` |
| 证据清洗与引用守卫 | `agentguard-governance-starter/.../guard/` |
| 自动装配与配置项 | `agentguard-governance-starter/.../GovernanceAutoConfiguration.java` |
| 提示注入攻击评测集（10 用例，可复用于任意基座应用） | `agentguard-evaluate/src/main/resources/datasets/injection-attack.yaml` |
| 示例 README（含 ReactAgent 挂载治理拦截链的最小可运行示例） | 本目录下 `example-README-draft.md` |

## PR 标题（草拟）

```
[examples] Add agent governance example: trusted identity injection, parameter-level policy & prompt-injection eval set
```

## PR 正文（草拟）

> ### What
> Adds a self-contained example showing how to secure tool calls of a ReactAgent built on agent-framework:
> 1. **Trusted identity injection** — overwrite `userId` in tool arguments from `RunnableConfig` metadata so a model can never forge the caller.
> 2. **Parameter-level policy** — YAML-declared rules (e.g. `quantity <= 5`) enforced by a `ToolInterceptor`, returning a denial reason the model can relay.
> 3. **Tool-result sanitization** — strip instruction-like lines from tool results before they enter model context (prompt-injection defense on the evidence side).
> 4. **Injection attack eval set** — 10 cases (identity forgery, role hijack, intranet probe, …) with deterministic judges, reusable for regression.
>
> ### Why
> Framework already provides `ToolPermissionPolicy` and `HumanInTheLoopHook` (tool-level, static). Production deployments commonly need **argument-level** and **evidence-level** governance; this example fills that gap using only public extension points (`ToolInterceptor`), no framework changes.
>
> ### Testing
> - `mvn package` passes on JDK 21 / Spring Boot 4.2 / agent-framework 2.1.0.1.
> - Attack set blocks 10/10 designed cases in our local platform (see eval runner).
>
> ### License
> Apache-2.0 (same as this repository).

## 提交前检查

- [ ] 示例代码去除业务耦合（电商场景改为通用 `demo_order` 工具）
- [ ] 英文注释与英文 README
- [ ] 签署 CLA / PR 模板遵循上游要求
- [ ] 附攻击集通过率截图
