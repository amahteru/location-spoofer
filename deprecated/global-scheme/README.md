# 已弃用：全局方案（Global Scheme）归档

此目录保存已弃用的全局方案（Hook `system_server`、`com.android.phone`、`com.android.bluetooth` 三个系统进程）源码、测试与适配文档，已从 Gradle 构建与 CI 中彻底移除，不再参与编译。

保留原始相对路径，便于后续查阅参考：

- `xposed/src/global/` & `xposed/src/testGlobal/`：系统进程 Hook 实现、各厂商（AOSP / HyperOS / ColorOS / OneUI）适配与单元测试
- `core-geo/src/{main,test}/kotlin/.../vendor/`：厂商规则、ROM 识别与 Hook 状态路径定义
- `core-data/`：系统进程 Hook 状态报告解析与仓库
- `app-ui/`：系统级模拟应用选择页、厂商适配页、Hook 状态页、适配进度页与 Markdown 渲染器
- `app/src/androidTest/`：全局方案三进程热重载回归测试
- `ADAPTATION_PROGRESS.md` / `ADAPTATION_PROGRESS_EN.md`：各系统全局方案适配进度记录
