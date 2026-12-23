# 列表页顶部区域改造方案（频道面板头部）

> 基线：`main` @ `82dfe55`（v1.16.8-b303），2026-12-23
> 范围：`channelPanel` 顶部区域（`tvSourceBar`、工具条、`tvStatus`），不涉及全屏播放态顶部 `nowPlayingBar`（见 `ui-redesign-plan.md` Phase 3）。
> 约束：minSdk 23、低配盒子（N1）优先、不新增依赖、只用静态 shape/selector、遥控器 D-Pad 焦点链可回归。
> 配套总计划：`docs/ui-redesign-plan.md`（Phase 1 步骤 1.7）。本方案只新增/复用一个令牌子集，若单独实施，先把用到的 5 个颜色落到 `colors.xml`。

---

## 一、结论摘要

1. 电视端直播列表的主流做法是**不设常驻工具条**（FongMi、my-tv、Box、easy_tv_live 均无）；保留头部的（OwnTV）也只保留 **标题/计数一行 + 搜索与少量工具一行**，并把播放列表切换降级为低频入口。
2. 本项目现状是 **三段堆叠**：全宽源切换条（44dp）+ 工具条（72dp）+ 状态行（约 26dp），合计约 **142dp**；其中源切换条在单源时是纯占位，且 5 个顶部可聚焦控件里有 2 个（源条、搜索框）**没有焦点态**，收藏按钮在已收藏+聚焦时出现**蓝底蓝星**不可见。
3. 方案：压成**两层头部**（约 **116dp**，省约 26dp / 18%）——
   - 第一层「列表身份」：标题 18sp + 实时计数 13sp；右侧仅多源/零源时出现 36dp 源胶囊；
   - 第二层「操作」：搜索框（weight=1，48dp，前置搜索图标）+ 收藏星标（48×48）+ 只看收藏（48dp）+ 设置（48dp），统一 8dp 间距、16dp 边距、8dp 圆角；
   - 全部可聚焦控件统一为「白环 1.5dp + ≤20% 白填充」焦点语言；激活态用强调色文字/金色星标，不再用蓝底蓝框。
4. 操作零变更：搜索实时过滤、收藏/取消当前焦点频道、只看收藏切换、设置入口、多源切换（OK/左右）、BACK 关闭、MENU/SETTINGS 进设置、默认焦点落分组列，全部保持；**不新增任何可聚焦控件**（单源时顶部聚焦点由 5 个降为 4 个，多源保持 5 个）。

---

## 二、现状核对（源码级）

### 2.1 结构（`app/src/main/res/layout/activity_main.xml` L124–234）

| 区块 | 控件 | 尺寸/样式 | 行为 | 问题 |
|---|---|---|---|---|
| 源切换条 | `tvSourceBar`（TextView） | 全宽 44dp，`bg_item` 实色平涂，`accent_soft` 14sp，单行 | 点击 / 聚焦后 OK·左·右 → `switchToNextSource()`（`MainActivity.kt` L826、L4066–4076） | ① 单源时仍占 44dp 且聚焦点空转；② **无焦点态**（背景为静态色，无 selector）；③ 常驻强调色，抢主操作注意力；④ 0 源时文案说“OK 进设置添加”，点击却只弹 Toast（`switchToNextSource()` 对空列表 return null） |
| 工具条 | `searchInput`（EditText） | weight=1，高 40dp，`bg_search`（纯色 8dp 圆角），白色**粗体** 15sp + 投影 | 实时 `applyFilter()`（L778–786） | ① 无焦点态；② 粗体+阴影在深色面板上显脏，与扁平风格不一致；③ 40dp 与相邻 48dp 按钮不等高 |
| 工具条 | `btnFavoriteFocused`（ImageButton） | 48×48，`bg_control` 椭圆 selector（聚焦=accent 实心圆），`ic_star` | 收藏/取消当前焦点频道（L798） | 聚焦背景 accent 与已收藏时的 `setColorFilter(accent)`（L3500–3503）**同色**，已收藏+聚焦时星标不可见 |
| 工具条 | `btnFavorites`（TextView） | 高 48dp、minWidth 96dp、`bg_chip`（聚焦=accent_dim 底+accent 2dp 边），14sp 粗体，“只看收藏” | 切换 `showFavoritesOnly`，并直接写 `tvStatus`（L790–795） | ① 焦点/激活都靠蓝，焦点与激活语义混淆；② 切换后状态行丢失计数 |
| 工具条 | `btnPanelSettings`（TextView） | 高 48dp、minWidth 72dp、`bg_chip`，14sp 粗体，“设置” | `showSettingsPanel()`（L789） | 同上的蓝色焦点样式 |
| 状态行 | `tvStatus`（TextView） | 13sp `text_secondary`，padding 16/16/8 | 加载失败/缓存/频道总数（L2979–3006）；切换只看收藏时被覆盖（L793） | ① 不是独立标题，与计数混在一句；② 计数不含搜索/收藏/分组过滤结果；③ 失败与正常同色、同字重 |

### 2.2 尺寸与对齐

- 头部总高：44（源条）+ 12+48+12（工具条，按最高子项 48dp）+ 约 26（状态行）= **约 142dp**；在 680dp 宽面板中约占 21% 高度（720p 下约 20% 屏幕高度）。
- 左边缘：源条文字 16dp、状态文字 16dp、工具条内容 12dp、搜索框内文字 14dp —— **三条左基准线不齐**。
- 控件高度：搜索 40dp / 按钮 48dp；圆角：源条 0 / 搜索 8 / 按钮 8 / 收藏按钮椭圆 —— 形状语言不统一。
- 面板打开时默认焦点在分组列当前分组（`showChannelPanel()` L700–722），顶部区域不抢默认焦点 —— **这一点必须保留**。

### 2.3 焦点链（`MainActivity.kt` L4066–4133）

```
tvSourceBar  ←(UP)─  searchInput  ←(LEFT)─  btnFavoriteFocused ←→ btnFavorites ←→ btnPanelSettings
    │(DOWN 原生)           │(DOWN)                 │(DOWN)              │(DOWN)           │(DOWN)
    └──────────────────────┴────────────── channelList ◄────────────────┴────────────────┘
tvSourceBar: LEFT / RIGHT / CENTER / ENTER → switchToNextSource()；BACK → hideChannelPanel()
searchInput: RIGHT 光标在末尾 → btnFavoriteFocused；LEFT 在行首吞掉；UP → tvSourceBar；DOWN → channelList
工具条三按钮: LEFT/RIGHT 顺序移动，LEFT 到底 → searchInput；UP → tvSourceBar；DOWN → channelList
```

---

## 三、同类 App 调研（列表页顶部区域）

| 项目 | 依据（版本） | 证据强度 | 列表顶部实际做法 | 可借鉴点 |
|---|---|---|---|---|
| **FongMi/TV** | `fongmi` @ `57c74c1`；`activity_live.xml`、`view_control_live.xml`、mobile `activity_live.xml` | 源码核对 | 直播列表是左分组/中频道/右 EPG 三列，**直接从面板顶边开始**（padding 12dp），无标题、无搜索、无工具条；动作走遥控键与弹窗（`LiveDialog` 换源、控制条在底部） | 列表顶部可以“什么都没有”；配置类动作不进列表头部 |
| **lizongying/my-tv** | `main` @ `d65ac50`；`channel.xml`、`info.xml` | 源码核对 | 无列表头部；只有右上角 40sp 临时台号（3 秒消失）与底部 320×80dp 信息卡 | 信息只在需要时出现 |
| **my-tv-0** | `kitkat` @ `3e5df0a`；`channel.xml` | 源码核对 | 同上，仍是台号 + 底部信息卡结构 | 同源设计延续 |
| **takagen99/Box** | `main` @ `258a5fe`；`activity_live_play.xml` | 源码核对 | 直播三列（分组 200dp / 频道 340dp / EPG）+ 两条 30dp 竖向“更多/节目”侧签，**无顶栏**；源与 EPG 设置在弹窗 | 用“侧签”而非顶栏承载低频操作 |
| **easy_tv_live** | `main` @ `b019f96`；`channel_list_panel.dart`、`tv_channel_drawer_page.dart` | 源码核对 | 毛玻璃抽屉面板（560–640dp，圆角 28dp）；顶部仅一行**分栏标题**（“频道列表 / 节目单”，`LiveGlassTitle` 17–19sp），**无搜索、无按钮**；设置=左键、切线路=右键、换台提示=玻璃胶囊 | 头部只承担“我在看哪一列”；工具不常驻 |
| **OwnTV** | `main` @ `fcbea64`；`LiveScreen.kt`、`LiveStage.kt`、`StageControls.kt`、`StageComponents.kt`、`StageRail.kt` | 源码核对 | 列表栏顶部两层：① `LiveHeader`（“Live TV” 46px/800 + 分类名 20px/700 强调色 + · 频道数 20px/500 弱化）；② 工具行 = 内联搜索框（高 48px 设计像素、圆角 15px、`controlFill`=6% 白、搜索图标 18px、占位 18px、聚焦 2px 强调环；宽度占列表 456/846 或 230/620）+ 排序图标工具 + “指南视图”文字工具（同高 48px）；**焦点进入列表行而非搜索框**；搜索同时是左侧导航第一项；播放列表切换在导航栏底部个人胶囊（“All playlists · N”） | 与我们结构最接近的现代参照：标题/计数一行 + 搜索与少量工具一行；搜索内联过滤当前分类；播放列表（源）切换不占列表顶部主行 |
| **TiviMate**（闭源） | Google Play 商店截图 #3、#4、#6 | 官方截图 | 频道面板无顶栏；最左是一条窄**图标轨**（放大镜“Search”在最上），其右是分组列（播放列表名作为可折叠分组头），再右才是频道列；搜索是独立页面 | 搜索可收成入口；播放列表名可作分组头而非工具条 |
| **OTT Navigator**（闭源） | 第三方应用说明（§“顶部搜索栏支持关键词查找…右侧齿轮按钮快速跳转全局设置”） | 第三方描述，未核对源码 | 列表上方一条搜索栏 + 右侧齿轮设置；源/供应商切换走分类与快捷切换 | 搜索 + 设置是头部最小必需集（与本项目现有动作集合一致） |
| **HTV** | `main` @ `ba60d21`；`lib/pages/panel/widgets/iptv_list.dart` | 源码核对 | 网格面板的**顶部固定行**：收藏行（常驻）、**源切换行（仅 `sourceCount>1` 时存在）**、设置行；之后才是分组标题与频道 | “源切换只在多源时出现”的直接先例；动作以行内项表达 |

### 归纳出的 5 条规律

1. **电视优先的直播列表顶部越空越好**：4 个开源实现（FongMi / my-tv / Box / easy_tv_live）头部全部为零操作区；视频与列表是主角。
2. **保留常驻头部时，信息与操作分层**：OwnTV 明确拆成“标题+计数”与“搜索+工具”两行，不混成一行、不叠第三行。
3. **搜索是唯一值得常驻的输入**：要么内联在列表顶部（OwnTV、OTT Navigator），要么降为入口（TiviMate、OwnTV 导航轨）；都只占一行、都可聚焦但不抢默认焦点。
4. **直播源/播放列表属于配置级低频动作**：TiviMate 放进分组列头部、OwnTV 放进底部个人胶囊、HTV 只在多源时显示——没有一家让它以全宽条常驻在所有源之上。
5. **视觉：低对比填充 + 单一焦点环 + 状态用强调色**：OwnTV 控件默认仅 6% 白填充、聚焦才画 2px 环；激活态（收藏/选中）用强调色；本项目应把“焦点=白环、激活=强调色”贯彻到顶部。

---

## 四、需保持不变的操作（回归清单）

以下行为、按键与焦点可达性改造后必须逐条通过：

| # | 操作 | 现状实现锚点 | 改造后要求 |
|---|---|---|---|
| 1 | 打开面板默认焦点落在左侧分组当前分组，并滚到当前频道 | `showChannelPanel()` L700–722 | 不变；头部任何控件不抢默认焦点 |
| 2 | 搜索实时过滤频道名（忽略大小写、包含匹配），输入法 `actionSearch` | `setupSearch()` L778–786、`applyFilter()` L3088 | 不变 |
| 3 | 搜索框内方向键：左右移光标，末尾右移进星标按钮，行首左移不离开；上/下离开输入框 | `onKeyDown` L4082–4111 | 不变（向上目标见 §6.4） |
| 4 | 星标按钮：对当前焦点频道（无焦点为正在播放频道）收藏/取消，弹 Toast；已收藏有高亮态 | `setupButtons()` L798、`toggleFavoriteFocused()` L3447 起 | 不变；仅高亮样式按 §5.6 调整 |
| 5 | “只看收藏”：切换后列表只显示收藏，按钮呈现激活态；再点恢复全部 | `setupButtons()` L790–795、`applyFilter()` | 不变；“激活态”改为强调色文字+强调色浅填充 |
| 6 | 设置：点击“设置”按钮进设置面板；MENU / KEYCODE_SETTINGS 键进设置；面板内 BACK 关面板 | L789、L4216–4228 | 不变 |
| 7 | 直播源（多源）：源条聚焦后 OK / 左 / 右 或点击 = 切换到下一个源并重新加载、弹切换 Toast | `setupSourceBar()` L826、`switchToNextSource()`、`updateSourceBar()` | 多源时不变；**单源不显示**；0 源时点击改为打开设置 |
| 8 | 加载状态反馈：加载失败、失败已用缓存、频道计数 | `reloadPlaylist()` L2979–3006 | 语义不变，改为“标题 + 计数/状态”两段呈现（见 §5.7） |
| 9 | 顶部可聚焦点数量不增加 | 现 5 个（源条+搜索+星标+只看收藏+设置） | 多源 5 个 / 单源 4 个，**不新增**（不加清除、排序等按钮） |
| 10 | 现有 view id 全部保留 | `tvSourceBar` / `searchInput` / `btnFavoriteFocused` / `btnFavorites` / `btnPanelSettings` / `tvStatus` | 保留；仅新增 `tvStatusCount`、`listHeaderTitleRow`、`listHeaderTools` |
| 11 | 面板结构（680dp；分组 140 / 频道 weight=1 / 详情 260）与自动隐藏、面板淡入 160ms | `activity_main.xml` L124–373 | 不变 |

---

## 五、建议调整的部分

| # | 现状 | 问题 | 调整 |
|---|---|---|---|
| 5.1 | 源切换条独占一行，全宽 44dp | 单源时纯占位；多源时也属低频配置 | 降级为标题行右侧 **36dp 源胶囊**（`tvSourceBar` 复用 id）；`sources.size == 1` → `GONE`；`0` 源 → 显示“未配置 · 去设置添加”，点击进设置；`>1` 源显示“直播源 i/n · 名称 · OK 切换” |
| 5.2 | 三段式（142dp） | 遮挡列表、视觉重 | 合并为两层（116dp）：标题/计数 + 搜索/动作，去掉独立状态行 |
| 5.3 | 搜索框 40dp、粗体白字带投影、无图标、无焦点态 | 风格脏、对齐差、不知是否聚焦 | 48dp 高；前置 18dp 搜索图标；15sp 常规字重、去投影；`bg_header_search` 补白环焦点态 |
| 5.4 | 工具条 48dp 按钮混 40dp 输入框，左右边距 12dp，状态行 16dp | 基线不齐 | 头部统一左右 16dp；工具行统一高 48dp、间距 8dp、圆角 8dp |
| 5.5 | 焦点=蓝底+蓝框（`bg_chip`、`bg_control`），与激活色同色系 | 分不清“焦点”与“已激活” | 焦点统一为 `focus_ring #F1F3F9` 1.5dp 描边 + `focus_fill #33FFFFFF`；激活态用强调色文字（`accent_soft`）/ 强调色浅填充 `/ 金色星标` |
| 5.6 | 收藏按钮：聚焦 accent 圆底 + 已收藏 accent 图标 | 同色导致“已收藏+聚焦”星标消失 | 星标着色改为状态列表：聚焦 `#F1F3F9`、已收藏 `#FFD27A`、默认 `#8FA0BC`；背景聚焦=白环+白填充；删除 `setColorFilter` 与 `alpha=0.45f` |
| 5.7 | 状态行一句“频道列表 · 147 个频道”，筛选后不更新，切换收藏时被写成“收藏/频道列表” | 信息不一致，失败与正常无区分 | 拆为「标题 `tvStatus` 18sp/700」+「计数 `tvStatusCount` 13sp/400」；计数绑定**当前可见列表** `adapter.itemCount`（搜索/收藏/分组全部生效）；错误态用 `#FFB86B` |
| 5.8 | 源条常驻 `accent_soft`；只看收藏未激活为 secondary；设置 primary | 强调色滥用 | 源胶囊默认 `text_secondary`（聚焦 `text_primary`）；只看收藏默认 secondary / 激活 `accent_soft`；设置默认 `text_primary` |
| 5.9 | 源条不可见时（单源）搜索框/工具按钮 UP 无处可去 | 焦点链需重定义 | 胶囊可见：UP → 胶囊；胶囊 `GONE`：UP 被消费并停留原地（不跳到分组列） |

明确**不纳入本期**：搜索清除按钮、排序按钮、刷新按钮、“更多”菜单、下拉源列表 —— 都会增加顶部焦点站点或新交互，留待后续单独评估。

---

## 六、调整后的布局与视觉层级

### 6.1 线框图（680dp 面板，1 字符 ≈ 10dp）

```
┌─ channelPanel 680dp（背景不变）──────────────────────────────────────────────┐
│  padding 16dp / 14dp                                                        │
│  频道列表  · 147 个频道                     [ 直播源 1/3 · gansu · OK 切换 ] │ ← 第一层：身份（36dp）
│  ┌ 搜索频道…─────────────────────────┐ ┌☆┐ ┌只看收藏┐ ┌设置┐               │ ← 第二层：操作（48dp）
│  └───────────────────────────────────┘ └─┘ └───────┘ └────┘               │
│  padding bottom 10dp                                                         │
├────────────┬──────────────────────────────────────┬──────────────────────────┤
│ 分组 140dp │ 频道列表 weight=1                     │ 节目详情 260dp           │
└────────────┴──────────────────────────────────────┴──────────────────────────┘
单源时：标题行右侧胶囊 GONE，剩余宽度留白（计数 weight=1 左对齐）
```

### 6.2 尺寸规格（`activity_main.xml`）

| 元素 | id | 尺寸 | 文字 | 默认态 | 焦点态 | 激活态 |
|---|---|---|---|---|---|---|
| 头部容器 `listHeader` | 新增 LinearLayout vertical | match_parent × wrap；paddingLeft/Right **16dp**，top **14dp**，bottom **10dp**；无独立背景 | — | — | — | — |
| 标题 `tvStatus` | 复用 | wrap_content，单行，ellipsize end | **18sp / bold** | `#E8EDF7` | 不可聚焦 | 错误时 `#FFB86B`（文本“加载失败”） |
| 计数 `tvStatusCount` | 新增 TextView | wrap_content（weight=1），marginStart 8dp，单行，ellipsize end | **13sp / normal** | `#8FA0BC` | 不可聚焦 | 错误/缓存 `#FFB86B` |
| 源胶囊 `tvSourceBar` | 复用 | 36dp 高，maxWidth **252dp**，marginStart 12dp，paddingH 12dp，单行，ellipsize end | 13sp / normal | 填充 `#1E2A44`，圆角 8dp，文字 `#8FA0BC` | 白环 1.5dp + `#33FFFFFF`，文字 `#F1F3F9` | — |
| 搜索框 `searchInput` | 复用 | 0dp weight=1，**48dp** 高，`drawableStart=@drawable/ic_search`（18dp）+ `drawablePadding=8dp`，paddingH 12dp | 15sp / normal；提示 `#8FA0BC` | 填充 `#1E2A44`，圆角 8dp，文字 `#E8EDF7`，无投影 | 白环 1.5dp（背景不加深） | — |
| 收藏星标 `btnFavoriteFocused` | 复用 | **48×48dp**，marginStart 8dp，padding 10dp，`scaleType=centerInside` | — | 填充 `#1E2A44`，圆角 8dp，星 `#8FA0BC` | 白环 1.5dp + `#33FFFFFF`，星 `#F1F3F9` | 已收藏：星 `#FFD27A`（不换底） |
| 只看收藏 `btnFavorites` | 复用 | 48dp 高，minWidth 92dp，marginStart 8dp，paddingH 14dp | 14sp / bold | 填充 `#1E2A44`，文字 `#8FA0BC` | 白环 1.5dp + `#33FFFFFF`，文字 `#F1F3F9` | 填充 `#264C9DFF`，文字 `#8FC4FF`；**激活+聚焦** 保留 `#8FC4FF` 文字与 `#264C9DFF` 底 + 白环 |
| 设置 `btnPanelSettings` | 复用 | 48dp 高，minWidth 68dp，marginStart 8dp，paddingH 14dp | 14sp / bold | 填充 `#1E2A44`，文字 `#E8EDF7` | 白环 1.5dp + `#33FFFFFF`，文字 `#F1F3F9` | — |

宽度核算（680dp 面板）：内容宽 648dp；工具行固定占 `48 + 8 + 92 + 8 + 68 + 8 = 232dp`，搜索框 = **416dp**；标题行 `频道列表(≈76dp) + 8 + 计数(≈90dp)`，源胶囊 ≤252dp，右侧余量充足。

高度核算：`14 + 36 + 8 + 48 + 10 = 116dp`（现状 142dp，**−26dp / −18%**）。

### 6.3 视觉层级

| 层级 | 内容 | 权重手段 |
|---|---|---|
| 1 · 列表身份与状态 | 标题 18sp/700 + 计数 13sp/400；错误转警示色 | 字号/字重；唯一大字号文字 |
| 1.5 · 低频配置（条件出现） | 源胶囊 36dp，13sp/400，弱化色 | 更小、更弱、仅多源/零源出现 |
| 2 · 操作行 | 搜索框（面积最大、唯一输入）+ 星标 + 只看收藏 + 设置 | 同底色块 48dp；激活态才加色 |
| — · 焦点 | 全头部唯一焦点语言 | `#F1F3F9` 1.5dp 环 + ≤20% 白填充；不改变布局尺寸 |

一句话：**默认只有「一行白字 + 一行等高空色块」；焦点时出现白环，激活时才出现强调色**。与总计划“焦点=白环 / 当前=强调色”状态语义一致。

### 6.4 焦点与按键矩阵（调整后）

| 焦点位置 | UP | DOWN | LEFT | RIGHT | OK/ENTER | BACK |
|---|---|---|---|---|---|---|
| 源胶囊（仅多源/零源可见） | 消费（停留） | `searchInput` | 切源（不变） | 切源（不变） | 切源；0 源→设置 | 关面板 |
| `searchInput` | 胶囊可见→胶囊；否则消费（停留） | `channelList` | 行首消费；否则移光标 | 末尾→星标；否则移光标 | 输入法行为不变 | 关面板（IME 先收键盘） |
| 星标 | 同“向上规则” | `channelList` | `searchInput` | 只看收藏 | 收藏/取消焦点频道 | 关面板 |
| 只看收藏 | 同“向上规则” | `channelList` | 星标 | 设置 | 切换筛选 | 关面板 |
| 设置 | 同“向上规则” | `channelList` | 只看收藏 | 消费（无右邻） | 进设置面板 | 关面板 |
| 分组列 / 频道列（进入时） | 系统几何寻焦（不变，可达工具行） | 列表内移动（不变） | 左→分组列（不变） | 分组→频道（不变） | 播放/进入（不变） | 关面板 |

---

## 七、落地映射

### 7.1 资源（`app/src/main/res`）

| 文件 | 动作 | 内容 |
|---|---|---|
| `values/colors.xml` | 增 | `focus_ring #F1F3F9`、`focus_fill #33FFFFFF`、`accent_fill #264C9DFF`、`favorite #FFD27A`、`warn #FFB86B`（前两个与总计划 Phase 0 同名同值） |
| `drawable/ic_search.xml` | 新 | 18dp 放大镜矢量（1.8dp 线宽，圆头） |
| `drawable/bg_header_search.xml` | 新 | selector：`focused` → `#1E2A44` 填充 + 1.5dp `focus_ring` 描边，圆角 8dp；默认 `#1E2A44`，圆角 8dp |
| `drawable/bg_source_capsule.xml` | 新 | selector：`focused` → `focus_fill` + 1.5dp `focus_ring`；`pressed` → `#2A3A5C`；默认 `#1E2A44`；圆角 8dp |
| `drawable/bg_tool_button.xml` | 新 | 同 `bg_source_capsule`（供星标按钮） |
| `drawable/bg_chip.xml` | 改 | 仅两枚工具 chip 使用，无他处引用：`focused` → `focus_fill` + 1.5dp `focus_ring`；`selected` → `accent_fill`；`focused+selected` → `accent_fill` + `focus_ring`；`pressed` → `#2A3A5C`；默认 `#1E2A44`；圆角 8dp |
| `color/btn_favorites_text.xml` | 新 | ColorStateList：`focused+selected` → `accent_soft`；`focused` → `focus_ring`；`selected` → `accent_soft`；默认 `text_secondary` |
| `color/btn_settings_text.xml` | 新 | `focused` → `focus_ring`；默认 `text_primary` |
| `color/ic_star_tint.xml` | 新 | `focused` → `focus_ring`；`selected` → `favorite`；默认 `text_secondary` |
| `color/source_capsule_text.xml` | 新 | `focused` → `text_primary`；默认 `text_secondary` |
| `layout/activity_main.xml` | 改 | 按 §6.2 重组 L124–234：新增 `listHeader` / `listHeaderTitleRow` / `listHeaderTools` / `tvStatusCount`；`tvSourceBar` 移入标题行末尾；删除工具条 `padding=12dp` 与独立 `tvStatus` 区块；`searchInput` 去 `textStyle=bold`、去 3 个 `shadow*`、高 48dp、加 `drawableStart`；星标按钮换 `bg_tool_button`、48dp；两枚 chip 换 `bg_chip`（新 selector）、48dp |

### 7.2 代码（`MainActivity.kt`）

| 位置 | 改动 |
|---|---|
| `updateSourceBar()`（L963–971） | 依据 `sources.size` 设可见性：`0` → 可见，文案“未配置 · 去设置添加”；`1` → `GONE`；`>1` → 可见，沿用现文案（可去掉多余空格：“直播源 i/n · 名称 · OK 切换”）；名称为空回退 host |
| `switchToNextSource()`（L927 起） | 首行增加：`getSources().size == 1` → `showSettingsPanel(); return`（0 源时直接进设置，替代 Toast）；`size > 1` 行为与文案不变 |
| `setupButtons()`（L788–799） | 删除 `btnFavorites` 点击里对 `tvStatus.text` 的直接写入；改为 `showFavoritesOnly = !showFavoritesOnly; binding.btnFavorites.isSelected = showFavoritesOnly; applyFilter()`；`applyFilter()` 内统一刷新头部 |
| `updateFavoriteIcon()`（L3496–3509） | 改为 `btnFavoriteFocused.isSelected = focusedFav`，不再设置 `alpha` / `setColorFilter`；`btnFavorites.isSelected = showFavoritesOnly`；文字色与星标色由资源状态列表接管 |
| 新增 `updateListHeader(state)` | 维护轻量状态 `ListLoadState { LOADING, OK, ERROR, CACHED }` + `errorDetail`；写入 `tvStatus`（标题：`只看收藏` / `频道列表` / `加载失败`）、`tvStatusCount`（`· N 个频道` / `正在加载…` / `加载失败（已用缓存）· N 个频道` / 错误详情）；错误态两处文字设 `warn`，恢复后设回 `text_primary` / `text_secondary` |
| `applyFilter()`（L3088–3102） | 末尾调用 `updateListHeader()`；计数取 `adapter.itemCount`（双栏模式即过滤后频道数） |
| `reloadPlaylist()`（L2934 起、L2979–3000） | 开始加载时置 `LOADING` 并刷新头部；渲染失败/下载失败/已用缓存分支改为写 `ListLoadState` + `errorDetail`，保留原 Toast |
| `onChannelsLoaded()`（L3005–3007） | 改为 `ListLoadState.OK` + `updateListHeader()`（删除写死的 `tvStatus.text`） |
| `onKeyDown()`（L4066–4133） | 抽出 `focusHeaderUpTarget()`：`tvSourceBar` 可见 → 请求其焦点，否则返回 `true`（消费）；搜索框与三按钮的 `UP` 分支统一调用；`tvSourceBar` 的 `LEFT/RIGHT/CENTER/ENTER` 分支不变；在源胶囊分支补 `DOWN → searchInput` |

### 7.3 状态文案表（`updateListHeader` 唯一来源）

| 状态 | 标题 `tvStatus` | 计数 `tvStatusCount` | 颜色 |
|---|---|---|---|
| 正常（全部/分组/搜索） | `频道列表` | `· N 个频道`（N = 当前可见条数） | primary / secondary |
| 只看收藏 | `只看收藏` | `· N 个频道` | primary / secondary |
| 加载中 | `频道列表` | `正在加载…` | primary / secondary |
| 下载失败（有缓存） | `频道列表` | `加载失败（已用缓存）· N 个频道` | primary / warn |
| 下载失败（无缓存） | `加载失败` | `检查直播源地址或网络` | warn / warn |
| 渲染失败 | `加载失败` | 错误摘要（单行省略） | warn / warn |

> 失败详情仍保留在原有 Toast 与 `app.log`，头部只显示可读摘要，不堆长 URL。

---

## 八、验收标准

1. **高度**：头部实测 ≤ 120dp（设计值 116dp）；单源时源胶囊 `GONE`；面板 680dp 宽度下搜索框宽度 ≥ 400dp。
2. **单源**：顶部可聚焦点 = 4（搜索、星标、只看收藏、设置）；搜索框/工具按钮按 UP 焦点原地不动、不丢失；点击不再触发 `reloadPlaylist(true)`。
3. **多源**：源胶囊出现在标题行右侧；聚焦显示白环；OK/左/右/点击仍切到下一个源并重载、弹 Toast；长名称以省略号截断在 252dp 内。
4. **焦点态**：5 个可聚焦控件（多源）均有白环 + ≤20% 白填充；灰度截图下焦点位置可辨认；已收藏+聚焦时星标清晰可见（#F1F3F9 星 + 白环）。
5. **激活态**：只看收藏开启后，chip 高亮且标题变为“只看收藏”，计数为过滤后数量；搜索/分组变化时计数同步；关闭后恢复。
6. **失败态**：断网/错误地址时标题“加载失败”为警示色、计数显示摘要；有缓存时显示“加载失败（已用缓存）· N 个频道”；恢复后颜色复原。
7. **遥控器回归**：§四 全表通过；打开面板默认焦点仍在分组列当前分组；BACK 行为不变；MENU/SETTINGS 进设置不变；无新增焦点站点。
8. **兼容**：`minSdk 23` 构建通过；`android:drawableTint` 可用（API 23+）；无新依赖；N1 上滚动与打开面板无新增掉帧（无渐变、无动画）；对比截图留档。

---

## 九、风险与应对

| 风险 | 影响 | 应对 |
|---|---|---|
| 单源隐藏源条后，用户想“刷新当前源” | 入口变化 | 设置→直播源面板已有“刷新当前源”按钮；本方案不改该入口；源条仅在 >1 源时出现，符合 HTV 先例 |
| 源胶囊与标题/计数在长频道分组名或长源名下挤压 | 文本重叠 | 计数 `weight=1` + 单行省略；胶囊 `maxWidth=252dp` + 单行省略；760p/720p 实机截图核对 |
| `android:drawableTint` 在部分低版本 ROM 失效 | 搜索图标着色异常 | 矢量 `ic_search` 自带默认 `#8FA0BC` tint，`drawableTint` 仅作增强；不依赖它实现焦点变化 |
| `isSelected` 与现有列表星标刷新逻辑冲突 | 收藏星标状态滞后的 | 保留 `updateFavoriteIcon()` 调用点（`updateNowPlaying`/`toggleFavoriteFocused`/`applyFilter`），只替换表现层；实机验证收藏/取消、筛选切换两条路径 |
| 焦点链改动（UP 行为）回归遗漏 | 单源时 UP 键表现不同 | 将 `focusHeaderUpTarget()` 写成唯一入口，键盘回归按 §6.4 矩阵逐格走查 |
| 后续 Phase 1 把面板改为渐变底板 | 头部填充色需复核 | 头部不设独立底色，全部引用 §6.2 令牌色；Phase 1 换底时只需复核对比度（当前 `#1E2A44` 控件块在渐变 60% 区仍可读，若过亮改 `#1AFFFFFF`/`#33000000` 一层即可，不动布局） |

---

## 十、实施记录（2026-12-23）

已按本方案落地并通过 N1（`192.168.10.11:5555`，p230 / SDK 25，debug 包）实机验证；未提交、未发版。

- 资源：`colors.xml` 增 5 令牌；新增 `ic_search`、`bg_header_search`、`bg_source_capsule`、`bg_tool_button` 与 4 个 ColorStateList；重写 `bg_chip`；新增长文案状态标题 `load_failed_title`。
- 布局：`activity_main.xml` 头部重组为 `listHeader`（`listHeaderTitleRow` + `listHeaderTools`），`tvStatus` 改 18sp/700，新增 `tvStatusCount`，源胶囊移入标题行。
- 代码：`ListLoadState` + `updateListHeader()` 统一标题/计数/颜色（`applyFilter`、`reloadPlaylist`、`onChannelsLoaded` 联动）；`updateSourceBar` 单源 GONE / 0 源进设置；`updateFavoriteIcon` 仅维护 `isSelected`；`focusHeaderUpTarget()` 统管头部 UP（胶囊隐藏时消费停留）；源胶囊 DOWN → 搜索框；启动时补一次头部刷新。
- 实机实测（uiautomator bounds，密度 240dpi / 1dp=1.5px）：`listHeader` 高 174px=**116dp**；搜索框宽 624px=**416dp**；星标 48dp、只看收藏 92dp、设置 68dp；单源胶囊 `GONE`（不出现在层级中），多源胶囊 36dp 高 / 宽 206dp≤252dp。
- 功能验证：单源 UP 停留、搜索框 RIGHT 末尾→星标、DOWN→列表、工具栏 LEFT/RIGHT 链路、只看收藏（标题变“只看收藏”/计数 `· 0 个频道`/chip 强调色浅底+白环）、收藏星标三态（聚焦白星+白环、失焦已收藏金星 `#FFD27A`、默认灰星）、实时搜索计数（`CCTV` → `· 20 个频道`）、设置入口（`settingsPanel=True`）、多源胶囊切源（`1/2 → 2/2` 并重载）、失败态（标题“加载失败”+详情“Connection refused”，均警示色 `#FFB86B`）。已用缓存失败态（CACHED）走代码路径，未在 N1 单独构造网络失败验证。
- 环境备注：N1 的 IP 已漂移为 `192.168.10.11`；测试前备份 `/data/data/com.cyj265.iptvplayer` 配置，测试后已恢复正式包 v303 与原单源配置（uid 变为 u0_a47）。测试截图与配置备份在 `n1-test-1223/`。
