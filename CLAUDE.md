# CLAUDE.md

本仓库的完整开发约定见 `AGENTS.md`（架构红线、编码约定、测试要求、提交规范），Claude Code/其它 Code Agent 请先阅读并遵守。

补充速记：

- 模块职责一句话：governance-starter=可复用治理件；runtime=编排与 MCP 工具目录；tool-order/tool-media=业务 MCP 工具；knowledge=RAG 检索；gateway=鉴权限流代理；evaluate=评测；console-web=控制台。
- 改工具集 → 同步三处：工具服务 @Tool、`OrchestrationRegistry.WRITE_TOOLS`、runtime application.yaml 的治理策略。
- 构建：`mvn -B -ntp package`；前端：`cd console-web && npm run build:fast`。
- 端口：runtime 8080、tool-order 8101、tool-media 8102、knowledge 8103、gateway 9000、evaluate 8200、web 8088。
