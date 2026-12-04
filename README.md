# bridge

OpenWebUI 与 Sub2API 之间的**无状态 /v1 数据面换发网关**。
认证已统一收敛到 Logto（OIDC）：OpenWebUI 与 Sub2API 均以 OIDC 接入，账号开通归各自系统，
Bridge 只做一件事——让聊天流量按用户计费地流向 Sub2API：

1. 每个请求校验 OpenWebUI 签名用户 JWT（`X-OpenWebUI-User-Jwt`）；
2. 按邮箱经 Sub2API 管理端 API **无状态反查**该用户第一把 active API Key（进程内短 TTL 缓存）；
3. 无号/无 Key 自动供给：代建号（role=user、0 余额）→ 以派生密码代登录 → 代建固定名 Key「OpenWebUI 工作台」；
4. 以该 Key 换发 Sub2API `/v1/*`（流式/SSE 透传；上游 401 失效缓存重试一次）。

## 模块结构

- `bridge-common`：横切骨架（库）——`Result` 统一包络、`ErrorCode`/`ServiceException`/`CommonErrorCodeEnum`/`Asserts` 错误契约、`LocaleKeys` 键派生、`GlobalExceptionHandler`、requestId 过滤器、`@Sensitive` 脱敏、`JacksonConfig`（`JsonMapper` 容器单例）、i18n 装配。不依赖任何业务模块。
- `bridge-service`：唯一可运行入口（`cn.bridge.BridgeServiceApplication`）——`/v1` 换发网关、Sub2API/Logto 防腐层客户端（`integration/logto`、`integration/sub2api`，线格式件不出包）、语言资源；全部测试位于两个模块内。

包根：`bridge-common` → `cn.bridge.common`；`bridge-service` → `cn.bridge.service`（启动类在 `cn.bridge`）。
五名同串：服务名 = Maven 模块名 = 目录名 = `finalName` = `spring.application.name` = `bridge-service`。

## 架构位置

```text
浏览器 ──► nginx ──► OpenWebUI(chat) ── /v1/*（带签名用户 JWT）──► bridge ── 换发用户 Key ──► Sub2API
   └──────────► Logto(OIDC IdP)：登录、注册、会话
```

- 聊天数据面：OpenWebUI 平台连接（`OPENAI_API_BASE_URLS=http://bridge-service:8000/v1`）→ Bridge 换发用户 Key → Sub2API。计费与模型可见性按用户。
- 图片数据面：OpenWebUI 图片引擎直连 Sub2API（平台共享服务 Key）。
- Bridge 无数据库、无 Redis、无磁盘状态（管理员令牌与用户 Key 仅驻进程内存，带 TTL）；重启即恢复。

## 部署

部署栈（compose/env）收录本仓 [deploy/](deploy/README.md)（bridge / open-webui / sub2api 三栈相辅相成，随本仓一处演进；env 只入模板，真值不入仓）。镜像经仓库根 `Dockerfile.delivery` 构建（宿主出包 + 构建点 docker build）。

## 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/actuator/health/liveness` | 存活探针：只反映进程内状态，不聚合外部依赖 |
| GET | `/actuator/health/readiness` | 就绪探针：部署门禁探活地址 |
| GET | `/actuator/prometheus` | Micrometer 指标（JVM/HTTP/连接池），不公网开放 |
| GET | `/v3/api-docs` | springdoc 生成的机器可读契约 |
| GET/POST | `/v1/**` | 数据面网关：JWT 校验 → 用户 Key 反查换发 → Sub2API |

网关面缺 JWT/签名错误一律 401；用户无号/无 Key 时自动供给，供给被上游拒绝才返回 401；
管理员凭据故障返回 503（运维问题，不归咎用户）；上游限流透传 429 与 `Retry-After`。
网关请求体上限 32 MiB（`BRIDGE_GATEWAY_MAX_BODY_SIZE` 可调）；multipart 由网关自行读原始流转发。

### 错误契约

bridge 自有错误统一 `Result` 包络：`{"code":101001,"message":"<按请求语言渲染>","data":null}`，
HTTP 状态与错误码一一对应（401/403/404/405/409/413/415/429/500/502/503）。
`code` 为 6 位数字契约：高三位业务域号 + 低三位域内序号，错误码三元分离（枚举常量名 / 数字码 / 文案键互不派生）；
文案键 `messageKey = error.{域}.{场景}.message`（枚举常量派生，`LocaleKeys` 统一实现），双语资源齐备且缺键 fail-fast；
requestId 经响应头 `X-Request-Id` 透出（MDC 同源），不在包体内重复。

错误码域分配表（新增业务域先在此登记）：

| 域号 | 枚举 | 范围 |
|------|------|------|
| 100 | `CommonErrorCodeEnum`（通用域全集 100000–100013，000 为成功码） | 骨架层定死 |
| 101 | `GatewayErrorCodeEnum`（101001–101006） | 网关专属失败场景 |

业务域内不另造通用语义兜底：路由 404/405/415 走 `COMMON_NOT_FOUND`/`COMMON_METHOD_NOT_ALLOWED`/`COMMON_UNSUPPORTED_MEDIA_TYPE`，
JWT 缺失/伪造走 `COMMON_UNAUTHORIZED`，依赖不可用走 `COMMON_SERVICE_UNAVAILABLE`，上游响应不可用走 `COMMON_UPSTREAM_INVALID`。

`/v1` 数据面上游 2xx 响应原样透传（OpenAI 兼容契约，OpenWebUI 依赖该结构）；上游错误响应同样透传不掩盖。

## 开通语义（谁建号、谁建 Key）

- **全自动（默认）**：邮箱首次经网关出现即自动供给——管理端代建号（0 余额）→ HMAC 派生密码代登录 →
  代建 Key「OpenWebUI 工作台」并绑定默认分组。派生密码不落盘，主密钥在则永远可再登录；
  同邮箱并发请求进程内串行化，建号撞车回落反查，全链幂等。
- **换发**：Bridge 取「id 最小的 active Key」转发；Key 被删/禁用 → 上游 401 → 缓存失效重查，无 Key 再补建。
- **余额**：Bridge 不做余额预检，透传 Sub2API 的余额错误（用户视角=该去充值了）。
- **身份绑定**：账号在位即幂等登记 Logto OIDC 身份绑定（绑定后 OIDC 首登免重复绑定）；绑定失败只记日志，不阻断聊天供给链。

## 配置

全部配置项定义于 `bridge-service/src/main/resources/application.yml`（kebab-case + 环境变量占位符），
经 `@ConfigurationProperties` 类型化绑定（`BridgeProperties`/`GatewayProperties`/`OutboundProperties`），
入口 Bean Validation 校验必填与密钥强度，URL 形态由 `BridgeConfigValidator` 启动期校验。

| 环境变量 | 默认 | 说明 |
|----------|------|------|
| `BRIDGE_SUB2API_URL` | `http://sub2api:8080` | Sub2API origin |
| `BRIDGE_ADMIN_EMAIL` / `BRIDGE_ADMIN_PASSWORD` | 必填 | Sub2API 管理员账号（网关按用户反查 Key） |
| `BRIDGE_FORWARD_JWT_SECRET` | 必填（≥16 字符） | 与 OpenWebUI `FORWARD_USER_INFO_HEADER_JWT_SECRET` 一致 |
| `BRIDGE_SUB2API_IMPERSONATION_SECRET` | 必填（≥16 字符） | 自动供给派生主密钥（`openssl rand -hex 32`） |
| `BRIDGE_DEFAULT_GROUP_ID` | `1` | 自动供给新建 Key 绑定的分组 |
| `BRIDGE_VISIBLE_MODELS` | 空 | /v1/models 严格白名单（逗号分隔；设了覆盖自动判断）。只影响 chat 模型选择器，不影响路由 |
| `BRIDGE_HIDE_IMAGE_MODELS` | `true` | 自动隐藏生图模型（gpt-image-*、dall-e）；白名单设置时本开关不参与判断 |
| `BRIDGE_AUTO_BIND` / `BRIDGE_SUB2API_OIDC_ISSUER` / `BRIDGE_LOGTO_*` | 见 yml | 自动绑定链（issuer 须与 Logto id_token iss 逐字一致） |

调优项（`BRIDGE_GATEWAY_*`、`BRIDGE_OUTBOUND_*`）见 `.env.example` 注释与 yml。

## 运行期约束

- 出站 HTTP 统一 RestClient（Apache HttpClient5 连接池）：控制面 20s 响应超时 + 连接失败自动重试（≤2 次）；
  数据面 5m 响应超时 + 禁自动重试（防重复计费）。连接闲置 1s 后先验活，规避陈旧 keep-alive 首请求 502。
- 无数据库、无 schema 迁移；无 Redis/MQ 依赖，进程可独立启动，上游宕机只影响换发（503/502），不影响探针。
- 管理员令牌与目录令牌驻内存，到期前 1m 主动刷新；进程关闭由连接池与容器 graceful shutdown 收口。
- 日志全英文 + SLF4J 占位符，`requestId` 经 MDC 统一输出（响应头 `X-Request-Id` 同源）。

## 构建与运行

```bash
mvn -B clean verify                 # 全量测试（WireMock 离线回环 + 内嵌服务真实 HTTP）
mvn -B clean package                # 可执行 jar 输出在 bridge-service/target/bridge-service.jar
docker build -t bridge-service:1.0.0 .      # 镜像仅含 JRE + 预构建 jar，运行时 UID/GID 10001
```

生产编排见本仓 `deploy/bridge/docker-compose.yaml`：接入 `ai-edge`（open-webui → bridge → sub2api 数据面总线，由 sub2api 栈声明创建），不发布端口，日志 json-file 10m×3。
healthcheck 探活地址 `/actuator/health/readiness`。

## 测试

`mvn -B clean verify` 覆盖：构建期机检（Checkstyle 语句级检查、Maven Enforcer 禁引库、ArchUnit 分层与包闭集/线格式件不出包/注入禁令）、
错误码契约扫描（数字码同域同段、全集唯一、双语齐备、键溯源）、`-common` 骨架符合度扫描、
网关 JWT 校验（缺失/伪造/过期/错误 issuer/畸形邮箱）、按用户 Key 换发
（第一把 active Key、无号/无 Key 自动供给全链、供给失败关断、密码自愈、身份绑定幂等与降级）、
上游 401 失效缓存重试一次、查询串与 POST body 透传、目录过滤三态、
控制面/数据面重试语义（真实连接重置故障注入）、管理端错误映射（401/403/409/429/502/503）、
内嵌服务启动 + 双探针 + springdoc + prometheus + 按请求语言渲染错误文案、部署契约
（双模块、五名同串、Dockerfile 路径、`.env.example` 键集合可绑定）。

真实环境 E2E（OpenWebUI → bridge → Sub2API 全链）依赖真实部署编排，本仓测试未覆盖；部署后按端点表逐项验收即可。