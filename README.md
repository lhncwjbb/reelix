# Reelix

NAS 自托管短视频播放器。网页端与安卓客户端共用一套后端，单容器部署，无前端构建步骤，支持 `amd64` 与 `arm64` 双架构。

作者：lhncwjbb　当前版本：v1.0.0

## 特性

| 模块 | 能力 |
|---|---|
| 播放 | 原片直连播放，Range 分块流式传输，不强制转码；点击暂停、双击收藏、长按 2 倍速、0.5x 至 2x 变速、单条循环、播完自动下一条 |
| 随机 | 整轮随机不重复，一轮内每条只出现一次，整轮播完才重新洗牌，避免部分视频反复出现、部分永远轮不到 |
| 视图 | 推荐流与三列网格两种模式，网格分页加载，几千条视频不卡首屏 |
| 收藏 | 收藏与取消、收藏流、收藏网格、收藏清单导出 |
| 进度 | 每条视频记忆播放位置，换端接着看 |
| 字幕 | 同名 `srt`、`ass`、`vtt` 自动加载 |
| 分享 | 单条视频生成免登录链接，有效期 7 天 |
| 转码 | 仅在浏览器无法直接播放时兜底转 H.264 + AAC，默认关闭自动转码，缓存复用 |
| 主题 | 深色与浅色，实时切换 |
| 目录 | 容器内自动发现 `/media`、`/media1…/mediaN`、`/mnt/*` 挂载点，无需配置媒体根路径，界面按库名归组 |
| 安全 | 账号密码登录，PBKDF2-HMAC-SHA256 存储，登录失败限流，会话级 Cookie，关闭页面即注销 |
| 适配 | 移动端安全区与动态视口高度适配，桌面浏览器居中大画面布局，支持横屏与小屏 |
| 双架构 | 同一镜像清单同时提供 `linux/amd64` 与 `linux/arm64` |

## 界面预览

| 移动端推荐流 | 片库网格 | 收藏 |
|---|---|---|
| ![推荐流](docs/mobile-feed.png) | ![网格](docs/grid.png) | ![收藏](docs/fav.png) |

| 设置（深色） | 设置（浅色） | 桌面端 |
|---|---|---|
| ![设置深色](docs/settings-dark.png) | ![设置浅色](docs/settings-light.png) | ![桌面端](docs/desktop.png) |

## 仓库结构

```
.
├── app/                    服务端与网页端
│   ├── main.py             FastAPI 应用
│   └── static/             网页端静态资源
├── android/                安卓客户端源码（Kotlin）
├── releases/
│   └── Reelix-1.0.0.apk    安卓客户端安装包
├── docs/                   截图与多架构构建说明
├── scripts/
│   ├── build.sh            多架构构建脚本
│   └── build-arm64.sh      arm64 专用构建脚本
├── docker-bake.hcl         Buildx Bake 配置
├── Dockerfile              多架构通用构建文件
├── Dockerfile.arm64        arm64 专用构建文件
├── docker-compose.yml
├── .env.example
└── requirements.txt
```

## 部署

镜像 `lhncwjbb/reelix:latest`，同时提供 `amd64` 与 `arm64`。下面两种方式二选一，部署效果相同。

### 方式一：命令行拉取运行

适合能用 SSH 或终端操作 Docker 的机器。镜像先拉再跑，随便挑一种写法。

**docker run**

```bash
docker pull lhncwjbb/reelix:latest

docker run -d \
  --name reelix \
  --restart unless-stopped \
  -p 8099:8099 \
  -e TZ=Asia/Shanghai \
  -e ADMIN_USERNAME=admin \
  -e ADMIN_PASSWORD=reelix \
  -v /path/to/videos:/media:ro \
  -v /path/to/data:/data \
  lhncwjbb/reelix:latest
```

**docker compose 命令行**

仓库根目录执行，变量从 `.env` 读取：

```bash
cp .env.example .env
# 编辑 .env：MEDIA_PATH 指向宿主机视频目录，DATA_PATH 指向数据目录
docker compose up -d
```

两种写法都完成后，浏览器访问 `http://设备IP:8099`，首次登录进「我的」改掉默认账号密码。

### 方式二：Compose 面板部署

适合 NAS 自带 Docker 图形界面的场景（极空间 Docker、群晖 Container Manager 等），全程网页点击，不需要登录系统、不需要 SSH、不需要克隆仓库。

1. 打开 NAS 的 Docker 应用，进入「Compose」「项目」或「容器编排」页面，点「新增 / 新建 / 添加项目」。
2. 项目名称填 `reelix`。
3. 项目位置（存放 compose 文件的目录）选一个固定目录，例如 `/存储池1/docker/reelix`；面板会自动在这个目录写入 `docker-compose.yml` 和运行数据。
4. 把下面整段 YAML 粘进编辑框，只改三处：视频目录、数据目录、对外端口。

```yaml
services:
  reelix:
    image: lhncwjbb/reelix:latest
    container_name: reelix
    restart: unless-stopped
    ports:
      - "8099:8099"
    environment:
      - TZ=Asia/Shanghai
      - ADMIN_USERNAME=admin
      - ADMIN_PASSWORD=reelix
    volumes:
      - /path/to/videos:/media:ro
      - /path/to/data:/data
    healthcheck:
      test: ["CMD", "python", "-c", "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8099/api/session',timeout=3).status==200 else 1)"]
      interval: 30s
      timeout: 5s
      start_period: 15s
      retries: 3
    logging:
      driver: json-file
      options:
        max-size: "10m"
        max-file: "3"
```

5. 点「部署 / 确定 / 创建」，面板自动拉镜像并启动容器。日志里看到监听 `8099` 即部署完成。
6. 浏览器访问 `http://设备IP:8099`。

面板使用时需要注意：

- 面板里没有 `.env`，环境变量直接写在 `environment` 里，改端口、改密码都在这段 YAML 内完成，改完点「重新部署 / 更新」。
- 视频目录必须填宿主机上的绝对路径，不能写容器内路径；`:ro` 表示只读挂载，建议保留，避免误删原片。
- 数据目录推荐用绝对路径（如 `/存储池1/docker/reelix/data`），用相对路径时它以面板生成 compose 文件的目录为基准，容易找错位置。
- 多目录继续在 `volumes` 往下追加，见下方「媒体目录」。
- `image` 固定写 `latest`，升级时点一次「拉取镜像 / 更新镜像」再「重新部署」；`latest` 不会自动感知新版本，必须手动拉取一次才会更新到最新。数据目录不动，收藏与进度不会丢。

### 端口与访问

| 场景 | 填写方式 |
|---|---|
| 直接访问 | `-p 8099:8099`，访问 `http://设备IP:8099` |
| 端口被占用 | 改成 `-p 18099:8099`，访问 `http://设备IP:18099`，容器内端口不动 |
| 反向代理 | 代理到 `http://设备IP:8099`，注意关闭代理缓冲，否则 Range 拖动进度条会卡 |


## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `MEDIA_PATH` | `/path/to/videos` | 宿主机视频目录，映射到容器 `/media` |
| `DATA_PATH` | `./data` | 数据目录，存放数据库与缩略图缓存 |
| `PORT` | `8099` | 宿主机端口 |
| `ADMIN_USERNAME` | `admin` | 管理员账号，仅首次启动写入数据库 |
| `ADMIN_PASSWORD` | `reelix` | 初始密码，首次登录后请在界面修改 |
| `TZ` | `Asia/Shanghai` | 时区 |

## 媒体目录

多个目录继续追加挂载即可，容器启动时自动识别：

```yaml
volumes:
  - /path/to/movies:/media:ro
  - /path/to/shorts:/media2:ro
  - /path/to/more:/media3:ro
```

界面会按挂载点自动归组，无需额外配置。

## 双架构

| 架构 | 典型设备 | 镜像标签 |
|---|---|---|
| `linux/amd64` | x86 NAS、迷你主机、PC 服务器 | `lhncwjbb/reelix:1.0.0-amd64` |
| `linux/arm64` | ARM NAS、树莓派、ARM 云主机 | `lhncwjbb/reelix:1.0.0-arm64` |

多架构清单直接拉取即可，Docker 自动匹配宿主机：

```bash
docker pull lhncwjbb/reelix:latest
```

本地自行构建：

```bash
./scripts/build.sh                      # 双架构，输出 dist/reelix-1.0.0.tar
PUSH=1 ./scripts/build.sh               # 双架构并推送
PLATFORMS=linux/arm64 ./scripts/build.sh # 只构建 arm64
docker buildx bake -f docker-bake.hcl multi
./scripts/build-arm64.sh                # arm64 专用入口，输出本地镜像
```

构建前置、QEMU 配置、归档标签与排错见 [docs/多架构构建.md](docs/多架构构建.md)。

## 安卓客户端

安装包位于 [releases/Reelix-1.0.0.apk](releases/Reelix-1.0.0.apk)，Android 7.0 及以上。

| 步骤 | 说明 |
|---|---|
| 安装 | 侧载 APK，允许未知来源安装 |
| 登录 | 服务器地址填 `IP:端口` 或 `域名:端口`，例如 `192.168.1.100:8099`；反向代理带协议时填 `http://域名或IP:端口` |
| 账号 | 与网页端一致，首次为 `admin` / `reelix` |
| 联动 | 收藏、播放进度、亮度与音量偏好与网页端双向同步 |

手势：

| 区域 | 动作 | 效果 |
|---|---|---|
| 左上 1/3 | 上下滑 | 调亮度 |
| 右上 1/3 | 上下滑 | 调音量 |
| 画面中部 | 上下滑 | 上一条 / 下一条 |
| 画面中部 | 单击 / 双击 / 长按 | 暂停 / 收藏 / 2 倍速 |
| 底部 | 左右滑 | 拖动进度 |
| 横屏视频 | 旋转按钮 | 全屏横置，可再旋回 |

源码构建见 [android/README.md](android/README.md)。

## 界面约定

设置项选中状态统一使用品牌红 `#FF2D55`：分段选择器选中项为红色描边、淡红底、红色加粗文字；开关开启为红色轨道；下拉框聚焦为红色描边。网页端与安卓端保持一致。

## 快捷键

| 按键 | 效果 |
|---|---|
| `↑` / `↓` / `←` / `→` | 上一条 / 下一条 |
| `Space` | 播放暂停 |
| `M` | 静音开关 |
| `L` | 收藏当前视频 |
| `F` | 全屏切换 |
| 滚轮 | 上下滚动切视频 |

## 数据与备份

SQLite 数据库、设置、收藏、播放历史与缩略图缓存均在挂载的 `/data` 目录，升级镜像不丢失。备份时直接备份该目录即可。

## 接口概览

| 接口 | 作用 |
|---|---|
| `POST /api/login` | 登录 |
| `GET /api/session` | 会话状态 |
| `GET /api/deck` | 推荐流，整轮随机不重复 |
| `GET /api/videos` | 列表与网格，支持排序、筛选、分页 |
| `POST /api/favorite` | 收藏与取消 |
| `POST /api/progress` | 播放进度同步 |
| `GET /api/stream` | 视频流，支持 Range |
| `GET /api/thumb` | 缩略图 |
| `GET/POST /api/settings` | 偏好设置读写 |
| `POST /api/account` | 修改账号密码 |
| `POST /api/rescan` | 重新扫描媒体库 |

## 许可

[MIT](LICENSE)
