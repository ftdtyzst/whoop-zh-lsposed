# WHOOP 中文汉化（LSPosed 模块）

非官方的 WHOOP Android 简体中文本地化模块。它只对 `com.whoop.android` 生效，不修改 WHOOP 原 APK，也不修改其签名；停用或卸载模块即可恢复原文。

> **声明**：本项目与 WHOOP, Inc. 无关，未获得其认可或授权。WHOOP 及相关名称、界面原文、商标归其权利人所有。本项目仅用于个人学习、研究和界面本地化，不提供绕过订阅、权限、付费、健康数据校验或任何安全机制的功能。请自行评估使用风险，并遵守所在地区法律及 WHOOP 服务条款。

## 项目由来

项目作者收到 WHOOP 作为礼物，但一直苦恼官方 App 没有简体中文。于是作者借助 AI 编程助手制作了这个 LSPosed 本地化模块。

本项目欢迎其他有能力的开发者基于它二创、移植或改进，也欢迎提交更好的原创翻译。遵守 GPL-3.0 许可证即可 Fork 或二创；欢迎通过 Issue / PR 分享改进。

## 当前状态

- 模块包名：`com.whoopzh.module`（应用名「WHOOP 汉化」）
- 当前版本：**v2.15**（versionCode 26）
- 目标应用：WHOOP **5.484.0**（versionCode 721181）
- 当前内嵌中英映射：**5899 条**
- 测试环境：Android 17 / KernelSU + Zygisk LSPosed / xposedApi 102
- JVM 测试：`TrendContextTest` 49 项、动态规则自测与静态查询通过
- 上一版 v2.14 已在真机确认：`entries=5891 hooksOK=14 hooksFailed=0`（`debug=false`）；v2.15 构建时 ADB 未连接手机，待在手机上覆盖安装后确认 `entries=5899`

### 它做什么

在 WHOOP 进程内 hook 文本入口，把英文界面文案替换为简体中文：

- `Resources` / `TypedArray` / `TextView`
- `android.text.StaticLayout.Builder`：Compose 文本进入 `StaticLayout` 时通常是 `SpannableString`；v1.3 起保留 span 的颜色、字重、字号、链接等样式后再翻译
- 长文本、多段科普正文和部分服务端内容
- 若干动态文案用正则规则翻译，例如：
  - 校准/解锁进度：`2 more sleeps to calibrate / unlock / view`
  - 校准提示：`Wear WHOOP to sleep for N more nights to ...`
  - 睡眠规划：`Go to bed at 10:35 PM today to maximize your Sleep Consistency tomorrow.`
  - 趋势页：`W/M` 周/月、日期范围、`You spent ...`、`You have burned an average of ...`
  - 日志/洞察：`What's happening today, December 30?`、`Confirm your journal entry from ...`、`Your average sleep efficiency this month was ...`、`Log a Strain activity on N or more days this month`
  - 账户安全：MFA 引导弹窗（`Protect Your Account in Seconds` 等）
  - 卡路里/时长单位、周次日期等
- 近期补充：恢复/负荷提示、卡路里趋势、MFA、恢复影响因素洞察、睡眠效率趋势、一月启程挑战；跨年与区间日期（`DEC 3, 26 - JAN 1, 27`、`DEC 30 TO DEC 31`）等

模块本身不申请网络权限，不收集或上传数据。可选的诊断开关只把未命中的界面文本写入本机 LSPosed 日志，用于补充词条；详见下文。

### 已知限制

- **动态 AI 教练内容**：带用户名和实时数据的每日点评、教练对话由服务端生成，并以打字机动画逐字渲染，静态词条和正则无法覆盖。
- **服务端/WebView 内容**：远程下发的文章、挑战、社区内容和网页文字可能无法通过普通文本 hook 翻译。
- **图片/图表内文字**：例如 Healthspan 图表里的 `WHOOP AGE`、`YEARS YOUNGER`、`PACE OF AGING`，以及 VO₂ Max 图表的坐标轴/图例，属于图片或自绘图表内容，文本替换不会生效。
- 本项目的词条是按「APK 资源 + 真机诊断/截图」增量维护的，不是完整语言包；未走查的页面仍可能残留英文。
- WHOOP 更新后，资源 ID、界面文本和排版路径都可能变化，需要重新适配。
- 部分实时数据、价格、人名、品牌名、训练课程名保留英文。

## 安装

1. 从本仓库的 **Releases** 页面下载最新 APK（例如 `WhoopZh-v2.15.apk`）。
2. 在已安装 LSPosed 的 Android 设备上安装 APK。覆盖安装时请使用同一签名的包；如果换了签名，需要先卸载旧版。
3. 打开 LSPosed 管理器 → 模块 → 启用「WHOOP 汉化」。
4. 在模块作用域中勾选 **WHOOP**（`com.whoop.android`）。
5. 强行停止 WHOOP 后重新打开，无需重启手机。
6. 在 LSPosed 日志中搜索 `WhoopZH`，正常应看到：

```text
[WhoopZH] handleLoadPackage pkg=com.whoop.android proc=com.whoop.android xposedApi=102 debug=false
[WhoopZH] installed: entries=5899 hooksOK=14 hooksFailed=0 ...
```

如果日志里出现 `hook failed:` 或没有任何 `WhoopZH` 记录，请检查 LSPosed 是否启用、作用域是否正确，以及是否真正重启了 WHOOP。

## 从源码构建

构建不依赖 Gradle，直接使用 JDK、Android SDK build-tools 和 Python 标准库。

### 依赖

- Python 3.8+
- JDK 17（设置 `JAVA_HOME`）
- Android SDK：
  - build-tools 37.0.0（设置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`）
  - platform `android-36`（`android.jar`）
  - 如本机版本不同，可用 `ANDROID_BUILD_TOOLS_VERSION`、`ANDROID_PLATFORM` 覆盖
- Windows / macOS / Linux 均可，脚本会按平台选择 `.exe` 后缀

### 构建

PowerShell：

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\android-sdk"
$env:WHOOPZH_KS_PASS = "your-local-keystore-password"
python scripts\build_module.py
```

bash：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export WHOOPZH_KS_PASS='your-local-keystore-password'
python3 scripts/build_module.py
```

输出：`out/WhoopZh-v<versionName>.apk`（版本号从 `module/AndroidManifest.xml` 读取）。

### 签名说明

- 本仓库**不包含**维护者的签名密钥，也不包含任何真实口令。
- 首次构建时，如果 `module/keystore.jks` 不存在，脚本会用 `WHOOPZH_KS_PASS` 生成一个本地密钥。
- `WHOOPZH_KS_FILE` 可指定密钥路径；`WHOOPZH_KEY_ALIAS` 默认 `whoopzh`。
- `module/keystore.jks`、`*.jks`、`*.keystore`、口令文件均已写入 `.gitignore`。**绝对不要提交密钥或把口令写进代码。**
- 自己本地构建的 APK 与 Releases 里的 APK 签名不同，二者不能直接覆盖安装；切换来源前请先卸载。
- 仓库不附带 WHOOP 原 APK。构建不会修改或重新打包 WHOOP，只会编译本模块。

### 手动构建步骤

`scripts/build_module.py` 依次执行：

1. `scripts/gen_translation_data.py`：把 `translation/zh_map.json` 和 `extra_map.json` 生成到 `module/gen/`（该目录不入库）。
2. `aapt2 compile` / `aapt2 link` 编译模块资源并生成无 dex 的 APK。
3. `javac` 编译 `module/src`、`module/xposed-stubs`、`module/gen`。
4. D8 生成 `classes.dex`，只打包模块类；Xposed 编译桩不会进入最终 dex。
5. `zipalign`、`apksigner` 签名并验证。

## 仓库结构

```text
module/
  AndroidManifest.xml
  assets/xposed_init
  res/values/
  src/com/whoopzh/module/
    MainHook.java          文本 hook、动态规则、诊断
    TrendContext.java      趋势页 W/M 上下文与日期规则
  xposed-stubs/            仅编译期使用的 Xposed API 桩
scripts/
  build_module.py          构建脚本（环境变量配置）
  gen_translation_data.py  生成内嵌词条表
  merge_translations.py    校验并合并资源词条批次
  merge_extra_batches.py   合并额外词条批次
  validate_extra_batch.py  校验额外词条批次
  dump_lm.py               从诊断日志提取唯一的未命中文本
  check_lm_coverage.py     检查诊断日志的未覆盖文本
  TrendContextTest.java     趋势页上下文/日期规则 JVM 测试
  TestData.java             生成词条的 JVM 查询工具
translation/
  zh_map.json              资源词条映射
  extra_map.json           硬编码/动态界面词条映射
  batches/                 资源词条翻译批次（按 inventory id）
  queues/                  资源英文队列
  extra_queues/            额外词条英文队列
  extra_batches/           额外词条中文批次
analysis/
  inventory.json           资源词条清单（翻译 id 依据）
  candidates.json          可翻译候选
```

`analysis/` 中只保留用于翻译校验的两个小型 JSON；不包含 WHOOP 原 APK、DEX、反编译资源或真机日志。

## 翻译与贡献

欢迎提交 PR 修正翻译、补充新词条或适配新版 WHOOP。提交前请：

1. 不要在 issue、PR、截图或日志中放入个人姓名、设备序列号、健康数据、账号信息或其他隐私内容。
2. 只提交自己编写的翻译/代码，不要提交 WHOOP 原 APK、反编译资源、原始 DEX 或受版权保护的整段内容。
3. 改动词条后运行对应校验/合并脚本，确保 `merge_translations.py`、`merge_extra_batches.py` 报告 `errors 0`。
4. 改动 Java 代码后至少运行 `scripts/TrendContextTest.java`，并执行一次完整构建。
5. 新页面/新文案请尽量附上不含个人信息的英文原文和中文译文。

### 额外词条（推荐方式）

额外词条使用队列/批次对：

```text
translation/extra_queues/queue_NN.tsv   id<TAB>英文
translation/extra_batches/batch_NN.tsv  id<TAB>中文
```

校验并合并：

```bash
python scripts/validate_extra_batch.py translation/extra_batches/batch_NN.tsv \
  --queue translation/extra_queues/queue_NN.tsv
python scripts/merge_extra_batches.py
```

### 资源词条

```bash
python scripts/merge_translations.py
```

它需要 `analysis/inventory.json` 与 `analysis/candidates.json`。

### 测试与构建

```bash
# 趋势页上下文测试（JDK 17）
javac -encoding UTF-8 -d module/testclasses-trend \
  module/src/com/whoopzh/module/TrendContext.java scripts/TrendContextTest.java
java -Dfile.encoding=UTF-8 -cp module/testclasses-trend TrendContextTest

# 完整构建
python scripts/build_module.py
```

`TestData.java` 可用于查询生成后的词条：

```bash
# 在完整构建（生成 module/gen）后
javac -encoding UTF-8 -d module/testclasses \
  $(find module/gen -name '*.java') scripts/TestData.java
java -Dfile.encoding=UTF-8 -cp module/testclasses TestData "Sleep" "Recovery"
```

## 诊断新文案

如果页面仍显示英文：

1. 在手机内部存储根目录创建空文件 `/sdcard/whoopzh_debug`。
2. 强行停止并重开 WHOOP，浏览仍有英文的页面（包括需要滚动的内容和弹窗）。
3. LSPosed 日志会记录 `[D] LM|...|长度|英文原文`（未命中）和 `[D] LH|...`（命中示例）。长段落换行以 `\n` 转义。
4. 把日志保存为 `device/whoopzh.log`（该目录已被 `.gitignore` 排除），然后运行：

```bash
python scripts/dump_lm.py
python scripts/check_lm_coverage.py
```

5. 把不含隐私的 `LM` 行或截图发到 issue/PR；**不要发布含有姓名、健康数据、设备号的完整日志或截图**。
6. 用完后删除 `/sdcard/whoopzh_debug` 并重启 WHOOP，日志会恢复安静。

## 许可证

本项目代码及原创翻译词条以 **GNU General Public License v3.0** 发布，详见 [`LICENSE`](LICENSE)。

WHOOP 名称、界面原文、图像、商标及其他第三方内容不属于本项目；它们归各自权利人所有。本项目仅出于兼容和个人本地化目的使用这些名称/原文，不主张对其拥有任何权利。

## 致谢

- LSPosed / Xposed API
- Android SDK build-tools
- 所有帮助补充和校对简体中文词条的贡献者

*Last updated by the project maintainers. This project is not affiliated with WHOOP, Inc.*
