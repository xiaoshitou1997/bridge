# bridge

自研 /v1 换发网关（无状态）：验 open-webui 用户 JWT（HS256, iss=open-webui）→ 按邮箱反查 sub2api 用户/Key → 无号无 Key 自动供给（代建号 → 派生密码代登录 → 代建 key「OpenWebUI 工作台」）→ 最小 id active key 换发。代码与镜像构建即本仓（`bridge-service/` 模块 + 仓库根 `Dockerfile.delivery`）；本目录为生产栈定义。

## 官方资料

- 自研服务：`bridge-service` 模块；配置键全集见其 `bridge-service/src/main/resources/application.yml`
- 镜像 `bridge-service:<版本>`：宿主出包 + 构建点 docker build（仓库根 `Dockerfile.delivery`）
- env 模板即仓库根 `.env.example`：`cp .env.example .env` 后填值（键集合由部署契约测试保证可绑定）

## 部署要点

- healthcheck：`/actuator/health/readiness`（探针工具 wget）
- 网络：`bridge-net`（default）+ external `ai-edge`（chat AI 平台总线，由 sub2api 栈声明创建：open-webui → bridge → sub2api 数据面单总线；挂载方要求 sub2api 栈先 up 过一次）
- 数据面响应超时 5m（`BRIDGE_OUTBOUND_DATA_RESPONSE_TIMEOUT` 默认），与边缘 nginx 300s 三层口径衔接
