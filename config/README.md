# config/ —— 非密配置基线

## 定位

集中放置**全仓共享、非机密**的配置基线：环境变量样例、公共配置约定与配置项索引。
目标是让「配置叫什么、默认值是什么、谁消费」有单一出处，避免同一个变量在各服务里出现不同默认值。

## 边界

- `config/` 只放**样例与约定**；真实配置值由部署侧注入（环境变量、密钥文件、配置中心），**任何真实密钥、口令、证书、连接串都不得入库**。
- 部署编排（compose、Helm、K8s）在 `deploy/` 与 `infra/manifests/`；本目录不写编排。
- 各服务的私有配置仍在模块内 `src/main/resources/application*.yml`；只有当多个服务共享同一变量语义时才登记到本目录。

## 目录约定

```
config/
└── env/
    └── .env.example     # 全仓环境变量样例（含分组注释与安全说明）
```

## 使用方式

```bash
# 本地：复制样例后填入本地值（.env 已被 .gitignore 忽略）
cp config/env/.env.example .env
```

- 本地一键启动（`scripts/dev/start-local.sh`）会自动生成一次性密钥，通常无需手工维护 `.env`。
- 生产/私有化：由密钥管理系统或部署平台注入；缺失关键密钥时服务应 fail-fast，不允许回退到内置默认值。

## 变更要求

1. 新增环境变量必须在本目录样例中登记，并标注：用途、默认值、是否必填、是否敏感。
2. 敏感变量只写变量名与占位符（如 `${FL_DB_PASSWORD}`），不写示例真值。
3. 变量重命名必须同步 `deploy/`、`infra/`、`scripts/` 与 `docs/delivery/**/09-部署运维手册.md`。
4. 变更后需回归：`mvn -B test`、`npm run build`、`scripts/dev/start-local.sh --verify`。
