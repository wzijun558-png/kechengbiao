# 课程表 App

当前发布版本：**2.6 正式版（versionCode 18）**。本主分支保留既有源码；2.6 已测试发布源码见 [v2.6 标签](https://github.com/wzijun558-png/kechengbiao/tree/v2.6)。

- [下载正式版 APK](https://github.com/wzijun558-png/kechengbiao/releases/download/v2.6/course-table-2.6.apk)
- [正式发布页](https://github.com/wzijun558-png/kechengbiao/releases/tag/v2.6)
- [2.6 更新内容](https://github.com/wzijun558-png/kechengbiao/blob/v2.6/docs/正式版-2.6.md) · [2.3 更新内容](docs/正式版-2.3.md) · [2.2 更新内容](docs/正式版-2.2.md) · [2.1.1 更新内容](docs/正式版-2.1.1.md) · [2.1 更新内容](docs/正式版-2.1.md) · [2.0 更新内容](docs/正式版-2.0.md) · [签名发布流程](docs/更新发布流程.md)

## 功能

- 支持从 XLS / XLSX 导入课表，确认学期起点和节次时间，保存并切换多份课表。
- 按周、日、月与总览查看课程，支持单双周、跨周单次调课、课时交换及撤销。
- 多色主题与紧凑布局；课程提醒、自检及系统日历同步。
- 支持在设置中检查更新。初始安装不内置个人课程数据。

## 安装与升级

从正式发布页下载 `course-table-2.6.apk`。正式版包名 `com.coursetable.app`，签名与原正式分发 APK 一致，可以覆盖升级。独立 Beta 应用的数据不会自动迁移，卸载前请确认不再需要其数据。

## 项目结构

- `CourseTableApp/`：Android 源码（Kotlin）与自动测试。
- `docs/`：设计与发行说明。
- `demo-web/`：历史 Web 界面演示。
- `tools/`：课表解析及辅助构建脚本。

## 验证

2.6 构建的 119 项自动化测试全部通过；正式 APK 经原密钥本地签名，发布后重新下载并验证完整性。真实手机上的锁屏提醒、日历权限和视觉呈现仍需实际设备验证。
