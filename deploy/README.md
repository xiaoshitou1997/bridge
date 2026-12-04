# deploy — chat AI 平台三栈

bridge / open-webui / sub2api 三栈相辅相成（chat 前端 → /v1 换发网关 → 订阅额度网关），生产栈定义随本仓收录与演进。

```text
浏览器 ──► 边缘 nginx(apps-edge) ──► open-webui(chat 域) ── /v1/* ──► bridge-service ──► sub2api
            │                         │                                        (ai-edge 数据面总线)
            │                         └──► logto 栈（OIDC IdP）+ cap（验证码）
```

| 目录 | 栈 | 说明 |
|------|----|----|
| `bridge/` | bridge | 自研 /v1 换发网关（镜像 `bridge-service:<版本>`，仓库根 `Dockerfile.delivery` 出包） |
| `open-webui/` | open-webui | chat 前端 + postgres + searxng（联网搜索） |
| `sub2api/` | sub2api | 订阅额度分配网关 + postgres + redis；**声明创建 `ai-edge` 总线** |

## 网络与启动顺序

- 栈自有默认网 `{栈名}-net`；跨栈互访共享网：`ai-edge`（sub2api 声明创建，bridge / open-webui 以 external 挂载）与 `apps-edge`（边缘 nginx 反代面，由 proxy 栈提供）。
- 启动顺序：proxy（apps-edge）→ sub2api（创建 ai-edge）→ bridge → open-webui。
- 端口一律不发布，容器网络直连。

## 配置与凭据纪律

- 各目录 `.env.example` 为模板（公开仓不存真值）：`cp .env.example .env` 后填值；bridge 栈复用仓库根 `.env.example`。
- 真值不入仓：`.env` 由部署者自行填写，密钥类建议 `openssl rand -hex 32` 生成。
- **open-webui 卷名警告**：`openwebui-data` / `searxng-cache` 显式钉住既定卷名（`gaodehao-ai_*`）——改名 = 新空卷 = 数据不可见；任何操作禁 `down -v`。
