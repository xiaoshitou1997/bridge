# sub2api

AI 订阅额度分配网关（用户面）：bridge 的数据面目标与控制面后端（用户/Key/计费/路由）；边缘 nginx `ai` 域反代（OIDC-only 收口，原生认证 API 由边缘 403）。

## 官方资料

- 仓库：<https://github.com/Wei-Shaw/sub2api>（[中文 README](https://github.com/Wei-Shaw/sub2api/blob/main/README_CN.md)）
- 镜像 `weishaw/sub2api`

## 部署要点

- `AUTO_SETUP=true` 必须保留（语义 = 用 env 全自动配置、跳过 setup 向导，非建库开关；对已装库幂等）
- 路由三道门排障口诀：订阅组须 `platform=openai`、模型走 `model_mapping` 白名单、Key 须挂 `group_id`；凭据 PUT 为高危语义：`base_url` 与 `model_mapping` 必须一起传
- 网络：`sub2api-net`（default，本栈存储）+ `ai-edge`（本栈声明创建的 chat AI 平台总线，bridge / open-webui 以 external 挂载）+ external `apps-edge`（边缘 ai 域反代）；端口不发布
- 官方健康端点未核实，暂不配探针（假红探针比没有探针更糟）；postgres/redis 均有探针，`depends_on` healthy 生效
