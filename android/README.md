# Reelix for Android

Reelix 官方安卓客户端，原生 Kotlin 实现，与网页端共用同一套后端接口。

## 环境

| 项 | 版本 |
|---|---|
| JDK | 17 |
| Android Gradle Plugin | 8.4.2 |
| Gradle | 8.7 |
| compileSdk / targetSdk | 34 |
| minSdk | 24（Android 7.0） |
| 语言 | Kotlin 1.9.24 |

## 依赖

- AndroidX Core、AppCompat、Activity、RecyclerView、ViewPager2
- Media3 ExoPlayer（含 OkHttp DataSource，复用登录 Cookie）
- OkHttp、Kotlin Coroutines

## 构建

```bash
export ANDROID_HOME=/path/to/android-sdk
export REELIX_STORE_FILE=/path/to/reelix-release.jks
export REELIX_STORE_PASSWORD=your_store_password
export REELIX_KEY_PASSWORD=your_key_password
export REELIX_KEY_ALIAS=reelix

./gradlew :app:assembleRelease
```

输出：`app/build/outputs/apk/release/app-release.apk`

未提供签名变量时，release 产物不签名，仅用于本地调试；正式包必须使用项目签名密钥。

## 版本

当前 `versionCode = 100`，`versionName = 1.0.0`，与 Web 端版本保持一致。

## 功能

| 模块 | 能力 |
|---|---|
| 登录 | 服务器地址 + 账号 + 密码，会话 Cookie 持久化 |
| 首页 | 全屏短视频，上下滑切换，排列模式分页加载 |
| 收藏 | 收藏流与三列网格，双击收藏 |
| 搜索 | 按标题、路径关键字检索 |
| 我的 | 主题、画面填充、默认倍速、启动静音、单条循环、自动转码、目录选择、扫描与缩略图重建、账号密码修改 |
| 联动 | 收藏、播放进度、偏好设置与网页端双向同步 |

## 手势

| 区域 | 动作 | 效果 |
|---|---|---|
| 屏幕左上 1/3 | 上下滑 | 调亮度 |
| 屏幕右上 1/3 | 上下滑 | 调音量 |
| 画面中部 | 上下滑 | 上一条 / 下一条 |
| 画面中部 | 单击 / 双击 / 长按 | 暂停 / 收藏 / 2 倍速 |
| 底部 | 左右滑 | 拖动进度 |
| 横屏视频 | 旋转按钮 | 全屏横置，可再旋回 |

## 界面约定

所有设置项的选中状态统一使用品牌红 `#FF2D55` 标记：分段选择器选中项为红色描边加淡红底、红色文字，开关开启状态为红色轨道，与主题、画面填充、默认倍速三处保持一致。
