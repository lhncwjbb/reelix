<p align="center">
  <img src="assets/logo.png" width="96" height="96" alt="Reelix">
</p>

<h1 align="center">Reelix</h1>

<p align="center"><b>把 NAS 里躺着的视频，变成刷不完的短视频流</b></p>

<p align="center">自托管 · 原片直连 · 双端同步 · 单容器部署</p>

<p align="center">作者：lhncwjbb　当前版本：v1.0.0</p>

---

Reelix 是一个跑在自己 NAS 上的短视频播放器。它不搬动文件、不上传云端、不重复转码，直接扫描挂载进来的媒体目录，把里面攒下的录屏、录像、短片、短视频、小视频、实拍影像、家庭录像、流媒体切片混成一条竖向信息流，像刷短视频一样一条条看下去，内容全部是你自己的。

它面向的是「随手刷」，而不是「找片看」，所以只装单条成立的碎片化视频：录屏、短片、实拍片段这类不需要追更、不需要按顺序接剧情的内容，打乱顺序播完全不影响观感。带连续剧情的剧集和长片不适合放进来，随机播放会把剧情切碎。

随机也不留死角：一轮之内每条视频只出现一次，整轮播完才重新洗牌，不会出现某几条反复刷到、某些永远轮不到。每条视频单独记播放位置，手机上看到一半，回到网页端能接着看；收藏、进度、亮度与音量偏好由同一个后端保存，两端不需要手动同步。遇到浏览器放不了的编码，才按需兜底转成 H.264 + AAC，默认关闭，转好的缓存复用，不会占着 CPU 空转。

部署上只做加法：一个 Docker 镜像、一段 compose 就能起来，不需要额外的数据库服务、不需要前端构建、不依赖外部 CDN。容器会自动发现 `/media`、`/media1…/mediaN`、`/mnt/*` 这些挂载点，新增硬盘不用改配置。网页端是原生实现、零构建；安卓端是 Kotlin 原生客户端，不是 WebView 套壳；同一个镜像同时提供 `amd64` 与 `arm64`，群晖、威联通、极空间、树莓派、软路由都能跑。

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

## 仓库结构

```
.
├── app/                    服务端与网页端
│   ├── main.py             FastAPI 应用
│   └── static/             网页端静态资源
├── android/                安卓客户端源码（Kotlin）
├── assets/                 项目图标
├── releases/
│   └── Reelix-1.0.0.apk    安卓客户端安装包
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

镜像同时发布在 Docker Hub 和 GitHub 容器仓库（GHCR），两边是同一份双架构镜像，拉哪个都行：

| 来源 | 镜像地址 |
|---|---|
| Docker Hub | `lhncwjbb/reelix:latest` |
| GitHub 容器仓库（GHCR） | `ghcr.io/lhncwjbb/reelix:latest` |

两个地址都同时提供 `amd64` 与 `arm64`，不需要登录即可拉取。下面两种方式二选一，部署效果相同；想用 GHCR 的，把命令和 YAML 里的镜像地址整体换成 `ghcr.io/lhncwjbb/reelix:latest` 即可，版本号标签同理，写成 `ghcr.io/lhncwjbb/reelix:1.0.0`。

### 方式一：命令行拉取运行

适合能用 SSH 或终端操作 Docker 的机器。镜像先拉再跑，随便挑一种写法。

**docker run**

```bash
docker pull lhncwjbb/reelix:latest
# 或者从 GitHub 容器仓库拉取：docker pull ghcr.io/lhncwjbb/reelix:latest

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

| 架构 | 典型设备 |
|---|---|
| `linux/amd64` | x86 NAS、迷你主机、PC 服务器 |
| `linux/arm64` | ARM NAS、树莓派、ARM 云主机 |

`latest` 与 `1.0.0` 都是多架构清单，Docker 拉取时按宿主机架构自动选择，不用手动指定。Docker Hub 与 GHCR 两个仓库内容完全一致：

```bash
docker pull lhncwjbb/reelix:latest
docker pull ghcr.io/lhncwjbb/reelix:latest
```

本地自行构建：

```bash
./scripts/build.sh                      # 双架构，输出 dist/reelix-1.0.0.tar
PUSH=1 ./scripts/build.sh               # 双架构并推送
PLATFORMS=linux/arm64 ./scripts/build.sh # 只构建 arm64
docker buildx bake -f docker-bake.hcl multi
./scripts/build-arm64.sh                # arm64 专用入口，输出本地镜像
```

构建前置、QEMU 配置、归档标签与排错，参考 `scripts/` 下构建脚本与 `docker-bake.hcl`。

## 安卓客户端

官方原生安卓客户端，与网页端共用同一套后端，不是 WebView 套壳。

### 下载

| 渠道 | 地址 | 说明 |
|---|---|---|
| GitHub Releases | <https://github.com/lhncwjbb/reelix/releases> | 推荐，点 `Reelix-1.0.0.apk` 下载 |
| 仓库直链 | <https://github.com/lhncwjbb/reelix/raw/main/releases/Reelix-1.0.0.apk> | 手机浏览器直接打开即可下载 |
| 仓库文件 | [releases/Reelix-1.0.0.apk](releases/Reelix-1.0.0.apk) | 已 clone 仓库时本地取用 |

- 系统要求：Android 7.0（API 24）及以上。
- 安装包为正式签名，覆盖安装旧版不会丢失数据（收藏、进度都在后端）。
- APP 不含后端，必须先按上文「部署」把服务端跑起来，手机能访问到它。

### 安装

1. 用手机浏览器打开上面的下载链接，或把 APK 传到手机后在文件管理器里点开。
2. 若提示「禁止安装未知应用」，在弹窗里选择允许当前浏览器或文件管理器安装。
3. 安装完成打开 APP，进入登录页。

### 连接后端

登录页三个输入框：服务器地址、管理员账号、管理员密码。

**服务器地址填写规则**

| 部署情况 | 填写示例 | 说明 |
|---|---|---|
| 局域网直连，端口 8099 | `192.168.1.100:8099` | 换成你的 NAS 局域网 IP |
| 局域网直连，端口 18099 | `192.168.1.100:18099` | 填宿主机映射端口，即 compose 里冒号左边的数字 |
| 域名访问 | `nas.example.com:8099` | 有域名解析时可用 |
| 反向代理已上 HTTPS | `https://nas.example.com` | 必须显式带 `https://`，否则按 http 连接 |

- 只填 `IP或域名:端口` 即可，APP 会自动补全 `http://`。
- 端口填的是**宿主机映射端口**，不是容器内的 `8099`。若 compose 写成 `18099:8099`，手机端要填 `18099`。
- 地址不要带路径、不要以 `/` 结尾。
- 账号密码与网页端完全一致，首次为 `admin` / `reelix`。

填写后点「进入」：APP 会先请求登录接口，再校验会话，两步都通过才进首页。地址会被记住，下次打开自动进入；登录态失效时回到登录页，重输密码即可。

**连不上时按现象排查**

| 现象 | 常见原因 | 处理 |
|---|---|---|
| 无法连接服务器 | 地址或端口错、服务没起、手机不同网段 | 用手机浏览器打开同一地址，能出现登录页才说明地址和网络没问题 |
| 请求失败 (401) | 账号或密码错 | 用网页端能登录的同一组账号 |
| 能开网页但 APP 连不上 | 手机走了流量或 VPN、防火墙拦截 | 手机连同一 Wi-Fi，关掉 VPN，检查 NAS 防火墙 |
| HTTPS 报证书或握手错误 | 自签证书不被信任 | 改用 `http://IP:端口`，或给域名换受信证书 |
| 进首页一直加载 / 没有视频 | 媒体目录为空或尚未扫描 | 网页端执行「重新扫描」，确认 `/media` 挂载目录里有视频 |

### 使用说明

底栏三个页签：

| 页签 | 内容 |
|---|---|
| 首页 | 推荐流，整轮随机不重复；顶部可切换为列表/网格排列，可刷新换一批，可进入搜索 |
| 收藏 | 已收藏视频，支持刷新，点开即从收藏列表连续播放 |
| 我的 | 账号、内容、播放、外观、数据五组设置 |

播放界面右侧竖排按钮：旋转、收藏、刷新、静音、搜索、分享、倍速、画面填充、更多。「更多」里可切换排列方式、选择视频目录。

「我的」页设置项：

| 分组 | 设置项 |
|---|---|
| 账号 | 修改账号 / 密码、退出登录 |
| 内容 | 视频目录（只播放该目录下的视频）、重新扫描媒体库、重建缩略图 |
| 播放 | 默认倍速、启动静音、单条循环、自动转码兜底、画面填充（铺满 / 适应） |
| 外观 | 主题（深色 / 浅色） |
| 数据 | 导出收藏清单 |

手势：

| 区域 | 动作 | 效果 |
|---|---|---|
| 左上 1/3 | 上下滑 | 调亮度 |
| 右上 1/3 | 上下滑 | 调音量 |
| 画面中部 | 上下滑 | 上一条 / 下一条 |
| 画面中部 | 单击 / 双击 / 长按 | 暂停 / 收藏 / 2 倍速 |
| 底部 | 左右滑 | 拖动进度 |
| 横屏视频 | 旋转按钮 | 全屏横置，可再旋回 |

### 与网页端的联动

- 收藏、播放进度、亮度与音量偏好双向同步，手机看一半可在网页端接着看。
- 视频目录、缩略图、重新扫描等操作作用于同一个后端，两端看到的内容始终一致。
- 在「我的」改过账号密码后，已登录的其他设备需要重新登录。

### 从源码构建

见 [android/README.md](android/README.md)。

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
