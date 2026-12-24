# LabClock — 课题组打卡计时

LabClock 是面向课题组日常考勤的 Android 应用。它把每天的早卡、预计下班时间和实际下班时间保存在本机 Room 数据库，并用桌面小组件提供快捷打卡。默认每个工作日需在岗 **13 小时**，每个自然周最多可选 **2 天**按 **12 小时**计算。

## 核心计时规则

- **工作日与周额度**：标准日要求 13 小时；12 小时日要求 12 小时。自然周固定为周一至周日，周一到周日的 12 小时日合计最多 2 天，跨周后额度重新计算。
- **早卡与预计下班**：记录早卡后，按当天是 13 小时还是 12 小时模式自动推算预计下班时间。12 小时额度只按日期计数，未打卡的 12 小时占位记录也计入当周额度；关闭尚未打早卡的 12 小时模式时，会删除空占位记录，避免污染历史。
- **实际下班与默认推算**：晚间记录了实际下班时间后，实际时间优先；如果一直没有点晚卡，有效下班时间自动回退为“早卡时间 + 13h（或 12h）”，不需要手工补点。尚未打早卡的日期没有有效下班时间。
- **手动修正**：手动保存记录时同样校验所在自然周其他日期的 12 小时天数；清除实际下班时间会恢复默认推算；删除记录会移除该日期的全部数据。
- **时长与展示**：时长按 `13h 00m` 的格式展示；预计或实际下班跨到次日的夜班显示为 `次日 HH:mm`；日期标题显示月和日及星期。

这些规则集中在 `app/src/main/java/com/lab/clock/data/ClockRules.kt`，并由 `app/src/test/java/com/lab/clock/data/ClockRulesTest.kt` 的 JUnit4 单元测试覆盖。

## 桌面小组件交互

桌面小组件通过同一个快捷点击完成早卡和晚卡，目标日期由 `ClockRules.resolveWidgetTargetDate` 与 `AttendanceRepository.handleWidgetPunch` 决定：

1. **首次点击记早卡**：目标日期还没有早卡时，写入当前时间为早卡；如果该日已经预先开启 12 小时模式，会保留该设置并据此推算下班时间。结果返回 `ClockedIn` 和预计下班时间。
2. **晚间再点记实退**：已有早卡但还没有实际下班时间时，再次点击会把当前时间记为实际下班时间，结果返回 `ClockedOut`。
3. **5 分钟防误触**：从早卡起不足 5 分钟内的第二次点击会被忽略并返回 `IgnoredMisclick`，不修改数据库；达到 5 分钟后才允许记实退。已经记录实退的日期再次点击返回 `AlreadyCompleted`，不会重复覆盖。
4. **跨零点夜班兼容**：如果今天尚未打早卡，而昨天已打早卡且尚未记实退，昨天按 13h/12h 推算的预计下班落在今天，并且当前处于凌晨 5 点前（或在预计下班后 2 小时内且凌晨 4 点前），小组件仍把点击作用于昨天，用于补记昨夜的实退，而不会误记成今天的早卡；其他情况作用于今天。今天已有早卡或昨天已记实退后，点击会正常回到今天。

`WidgetSync.requestUpdate(context)` 发送 `com.lab.clock.action.REFRESH_WIDGET` 定向广播，通知小组件刷新。数据层对外契约位于：

- `AttendanceRecord.kt`：Room 实体，日期主键为 ISO `YYYY-MM-DD`。
- `AttendanceDao.kt` / `AppDatabase.kt`：记录查询、自然周 12 小时计数和 `lab_clock.db` 的线程安全单例数据库。
- `AttendanceRepository.kt`：小组件点击、12 小时额度切换、手动保存、清除实退和删除记录，所有写操作串行执行，避免并发点击造成覆盖。
- `WidgetSync.kt`：小组件刷新广播。

## 通过 GitHub Actions 云端构建并下载 APK

工作流位于项目根目录下的 `.github/workflows/build-apk.yml`。它不要求本机安装 Android SDK，也不需要仓库提交签名密钥。

1. 在 GitHub 创建仓库，把 **`lab-clock-app` 目录本身作为仓库根目录**推送（这样 `.github/workflows/build-apk.yml` 才会被 GitHub 识别）。推送到 `main` 或 `master`、推送 `v*` 标签、提交 Pull Request，都会触发构建；也可以在仓库的 **Actions → Build Android APK → Run workflow** 手动触发 `workflow_dispatch`。
2. 工作流依次安装 Temurin JDK 17 和 Gradle 8.10.2，执行 `gradle testDebugUnitTest --no-daemon`，再执行 `gradle assembleDebug assembleRelease --no-daemon`。因为 release 构建类型配置了 `signingConfig = signingConfigs.getByName("debug")`，`app-release.apk` 使用 Android debug 证书签名，可以直接安装到手机测试。
3. 等待任务变为绿色，在该次运行的页面底部 **Artifacts** 区域下载 **`LabClock-APK`** 压缩包。解压后得到：
   - `LabClock-v1.0.0-installable.apk`：由 `app-release.apk` 复制而来，可直接传到 Android 手机安装（需允许浏览器或文件管理器“安装未知应用”）。
   - `LabClock-v1.0.0-debug.apk`：由 `app-debug.apk` 复制而来，用于调试。
4. debug 证书签名的 release 包适合课题组内部测试与分发；若要上架应用商店，应改为使用自己的正式发布密钥签名，且不要提交 keystore 或密码。

## 用 Android Studio 在本地打开

1. 准备 Android Studio、Android SDK Platform 35，以及 JDK 17；本项目使用 Gradle 8.10.2。
2. 在 Android Studio 选择 **Open**，打开 `lab-clock-app` 文件夹（包含 `settings.gradle.kts` 的那一层，而不是只打开 `app`）。
3. 在 **Settings → Build, Execution, Deployment → Build Tools → Gradle** 中将 **Gradle JDK** 设为 17，并让项目使用 Gradle 8.10.2（本仓库提供 `gradle/wrapper/gradle-wrapper.properties`；如果 IDE 提示缺少 wrapper 脚本，选择本机已安装的 Gradle 8.10.2 即可）。
4. 等待 Gradle Sync 完成，选择 API 26 及以上的模拟器或真机运行 `app` 配置。也可以在 Gradle 工具窗口执行 `app:assembleDebug`，或通过 **Build → Build App Bundle(s) / APK(s) → Build APK(s)** 生成 APK。
5. 本地命令行已安装 Gradle 8.10.2 时，可在项目目录执行与云端一致的 `gradle testDebugUnitTest --no-daemon` 和 `gradle assembleDebug assembleRelease --no-daemon`。测试报告位于 `app/build/reports/tests/testDebugUnitTest/`，APK 位于 `app/build/outputs/apk/`。

> 当前分块只提供构建配置、数据层和核心规则；界面、主题、桌面小组件 Provider/Receiver 等由对应分块接入。
