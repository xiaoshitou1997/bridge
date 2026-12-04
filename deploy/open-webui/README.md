# open-webui

LLM Web 界面（chat 前端）：数据面走 bridge 栈（`OPENAI_API_BASE_URLS=http://bridge-service:8000/v1`），登录纯 OIDC（logto 栈，原生登录表单关闭），联网搜索走同栈 SearXNG。

## 官方资料

- [Open WebUI Docs](https://docs.openwebui.com/)
- 镜像 `openwebui/open-webui` · 搜索后端 `searxng/searxng`（[SearXNG Docs](https://docs.searxng.org/)）

## 部署要点

- **卷名警告**：`openwebui-data` 与 `searxng-cache` 显式钉住既定卷名（`gaodehao-ai_*`）——改名 = 新空卷 = 数据不可见；**任何操作禁 `down -v`**
- **管理员位**：首个 OIDC 登录者自动成为 OWUI 管理员——重建容器不删卷则不触发；owner 变更前先在控制台核对
- 网络：`open-webui-net`（default）+ external `ai-edge`（数据面：bridge/sub2api，由 sub2api 栈声明创建）+ external `apps-edge`（边缘 chat 域反代）；端口不发布
- healthcheck：官方 `/health`（curl，镜像内实测存在）；searxng 用 `/healthz`（wget）
- `searxng/settings.yml`（bind 随仓）模板中 `secret_key` 为占位值，部署前替换；`SEARXNG_SECRET` env 留空即以文件值为准（与原生产行为一致）
- env 模板：本目录 `.env.example`
