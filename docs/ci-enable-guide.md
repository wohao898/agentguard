# GitHub Actions CI 启用说明

由于仓库创建时使用的 Personal Access Token 仅具备 `repo` 权限，
不具备 `workflow` 权限，因此 CI 配置文件未随首次推送进入
`.github/workflows/` 目录，而是以 `docs/ci-workflow.yml` 形式保存。

## 启用步骤

1. 打开仓库网页，进入 `docs/ci-workflow.yml`，复制全文。
2. 新建文件 `.github/workflows/ci.yml`，粘贴全文并提交到 `main`。
3. 进入 Actions 标签页，确认 `ci` 工作流已出现。
4. 后续 push / PR 将自动触发后端 Maven 构建与前端 Vite 构建。

## CI 内容

- backend：Temurin JDK 21 + `mvn -B -ntp package`
- frontend：Node 22 + `npm install && npm run build:fast`

启用后本报告第 5.4 节所述“CI 在 GitHub Actions 上执行”即完全成立。
