# Daymark · 日笺

一个安静的 Markdown 日记应用。每天一个 `.md` 文件，数据完全属于你。

## 为什么

大多数日记软件把内容锁在自己的数据库里。Daymark 反过来：文件是源，应用只是它的一层阅读器。换手机、换应用、甚至只用文本编辑器打开，日记都还在。

## 功能

- 抽屉导航：今天 / 所有日记 / 设置三个页面，Material 3 风格
- 每天一页，打开即写；停止输入约 900ms 自动保存，切后台再补存一次
- 文件存在你自己选的文件夹里，命名规则 `DiaryYY.MM.DD.md`
- 内容真的变了才备份：`DiaryYY.MM.DD.md.HHmmss.bak`
- 翻看：历史列表、标题/正文/摘要搜索、一键回到今天
- 标题与心情点一下就能改，写回 frontmatter
- AI 摘要两种方式
  - 手动：复制提示词发给任意 C 端 AI，把回复粘回来解析
  - API：填好配置后直接生成并写入
  - 支持 DeepSeek、OpenAI、Claude、自定义 OpenAI 兼容端点
  - 提示词可编辑，占位符 `{{date}} {{title}} {{mood}} {{body}}`
- 整理正文：让 AI 把当前正文整理成 Markdown，保留原意和语气，只加段落、列表、小标题等结构；确认后才写回正文
- 主题：跟随系统 / 亮色 / 暗色；Android 12+ 使用 Monet 跟随壁纸取色
- 软删除：删除的日记改名为 `.deleted` 留在原处，列表和校准会跳过

## 文件格式

```markdown
---
id: 88052abd-fcfd-451b-a859-4682eb036fcb
title: 标题
mood: 心情
created_at: 1796012073124
created_local: 2026-11-30T12:14:33.123672+08:00
updated_at: 1796012073124
---
正文内容

<!-- AI_SUMMARY_START -->
## AI 摘要

### 一句话摘要
...

### 关键事件
- ...

### 心情与情绪
...

### 洞察与模式
...
<!-- AI_SUMMARY_END -->
```

正文永远是文件的主体；AI 段用 HTML 注释做边界，Markdown 渲染时不可见，程序可以精确剥离。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- 存储：Storage Access Framework，由用户选择文件夹，不申请全盘存储权限
- 网络：`HttpURLConnection`，没有第三方 HTTP 依赖
- 最低 Android 8.0（API 26），目标 Android 15（API 35）

## 构建

需要 JDK 17 和 Android SDK（platform 35）：

```bash
./gradlew assembleDebug
```

Release 构建需要签名密钥 `keystore/daymark.jks`，密码写在 `local.properties`（该文件不入库）：

```properties
daymark.storePassword=...
daymark.keyPassword=...
daymark.keyAlias=daymark
```

密钥库不存在时 release 构建会回退到未签名，`assembleDebug` 不受影响。

## 项目结构

```
app/src/main/java/com/infinity/daymark/
├── MainActivity.kt        # 入口、主题状态
├── TodayRoute.kt          # 主界面：今天/历史、AI 摘要面板、设置入口
├── data/
│   ├── DiaryEntry.kt      # 日记模型
│   ├── DiarySession.kt    # 今天/历史/保存/删除
│   ├── SafDiaryStore.kt   # SAF 文件层（原子写、备份、软删）
│   ├── Frontmatter.kt     # .md 读写格式
│   ├── DiaryNaming.kt     # 文件名规则
│   ├── DiaryIndex.kt      # 本地索引（AI 历史）
│   ├── AiDigest.kt        # 提示词、解析、渲染
│   ├── AiClient.kt        # OpenAI 兼容 + Anthropic 协议
│   └── AiSettings.kt      # 设置模型与持久化
└── ui/
    ├── Theme.kt           # 纸色主题 + Monet
    ├── Type.kt            # 字体
    ├── Fonts.kt           # 衬线字体加载
    └── SettingsScreen.kt  # 设置页
```

## 已知限制

- 没有云同步，跨设备靠文件夹本身（网盘、Syncthing 等）
- AI 摘要只做摘要与洞察，不修改正文
- API Key 存在本机 SharedPreferences，不会写进日记文件夹，也不随日记同步

## License

MIT
