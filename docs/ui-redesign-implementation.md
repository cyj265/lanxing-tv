# 揽星TV UI 改造实施记录（Phase 0–4）

> 日期：2026-12-23
> 基线：`main` @ `v1.16.8-b303`（UI 改造已提交，随 v1.16.9 发布）
> 验证设备：N1 p230（Android 7.1.2 / SDK 25 / 240dpi，`192.168.10.11:5555`）
> 截图与备份：`n1-test-1223/`（`new_panel.png`、`new_settings.png`、`new_zap.png`、`new_number.png`、`new_hint.png`、`new_channel_focus.png`、`new_header_focus.png`；发版后 `v304_home.png`、`v304_panel.png`、`v304_stall.png`、`v304_error.png`、`v304_recovered.png`）

## 一、逐项处理结果

### Phase 0 设计令牌与状态规范

| 步骤 | 结果 |
|---|---|
| 0.1 颜色令牌 | `colors.xml` 新增 `scrim_80/60/40/20`、`scrim_10`（`focus_ring/focus_fill/accent_fill/favorite/warn` 已在 1.7 引入） |
| 0.2 尺寸令牌 | 新建 `dimens.xml`：`space_1..6`、`radius_s/m/l`、`safe_h/v`、`settings_panel_width/nav_width`、`row_min_height`、`logo_*`、`index_width`、`control_height`、`focus_stroke`、字号令牌 |
| 0.3 主题 | `themes.xml` 弹窗主题补 `android:backgroundDimAmount=0.72`；弹窗 drawable 统一引用 `scrim_80` 与 16dp 圆角 |
| 0.4 状态语义 | `docs/ui-redesign-plan.md` 新增「状态语义规范」表（焦点=白环 / 当前=强调色+色条 / 默认=透明） |

### Phase 1 频道面板与频道列表（1.1–1.6；1.7 已于上一轮完成）

| 步骤 | 结果 |
|---|---|
| 1.1 面板底板 | 新增 `bg_panel_left_gradient.xml`（`scrim_80 → scrim_40 → 透明`，angle 0）；`channelPanel` 660dp 渐变底；`groupList` 改 `scrim_20`；`programInfo` 改 `scrim_40`；面板打开时隐藏顶部信息条与换台卡，避免通透底板文字重叠 |
| 1.2 频道行 | `item_channel.xml` 重写：`minHeight 56dp`、padding 6×8/10dp、根 `bg_channel_card`（焦点=`focus_fill`+1.5dp `focus_ring` 白环；当前=`accent_fill`+左侧 3dp 强调色条；默认透明）；去掉蓝底蓝框；当前频道文字 `accent_soft` |
| 1.3 台标 | 台标槽 `logoContainer` 48×36dp 无底板，无 URL 整槽 `GONE`；有 URL 用 Coil 加载（无 crossfade）；失败记录到 `failedLogos` 不再重试，回退 4dp 圆角首字色块（按频道名哈希取 8 色调色板）；`onViewRecycled` 清空图片与 tag |
| 1.4 行信息 | 删除第三行「下一节目」，保留频道名 16sp（单行省略）+ 当前节目 12sp（`text_secondary`）；序号 14sp `tnum` 宽 32dp；星标仅已收藏时显示（`favorite` 金色） |
| 1.5 分组/详情列 | `bg_group_header`/`bg_item_focused` 改白环焦点；`GroupAdapter` 去除亮蓝底，选中改 `bg_group_selected` + `accent_soft` 文字；详情栏标题 16sp、时间 `accent_soft`、描述/EPG 行 13sp；列表容器 `clipChildren=false` + padding |
| 1.6 列表行为 | `channelList`、`groupList`、`epgListView` 均 `itemAnimator = null`；焦点恢复当前频道逻辑未改 |

### Phase 2 设置抽屉改版

| 步骤 | 结果 |
|---|---|
| 2.1 抽屉底板 | `settingsPanel` 640→600dp、导航 160→140dp；`bg_settings_panel` 改左透右浓渐变（透明→`scrim_60`→`scrim_80`）；标题去阴影，关闭按钮用 `scrim_40` |
| 2.2 导航图标 | 新增 11 个 24dp/1.8dp 线宽 `ic_nav_*.xml`；11 个导航项 emoji 全部移除，改 `drawableStart + drawableTint=@color/nav_item_text`；新建 `color/nav_item_text.xml`；选中 `accent_soft` + `bg_nav_item_selected`，焦点白环；设置页直播源列表行同步改白环焦点 |
| 2.3 内容卡片 | `bg_settings_card` 改 `scrim_20` + 1dp 极淡描边 + 8dp 圆角；`bg_option_selected` 改 selector（焦点白环优先 / 选中 `scrim_40` / 默认透明描边）；`bg_search` 改焦点白环 selector；选项文字统一 `accent_soft`/`text_secondary` |
| 2.4 文案层级 | 开机自启状态压缩为最多 2 行（未授权时显示「点此查看授权步骤」），`tvAutoBootStatus` 改可点击打开既有统一深色授权说明弹窗；备份长说明缩短 |
| 2.5 弹窗与输入 | `bg_dialog_panel` 改 `scrim_80` + 16dp 圆角 + 1dp 描边；`bg_dialog_item` 焦点改 `focus_fill` + `focus_ring` 白环（`dialog_item_text` 保持白字）；输入框 `bg_search` 焦点统一 |

### Phase 3 顶部信息条、换台卡与提示系统

| 步骤 | 结果 |
|---|---|
| 3.1 顶部信息条 | 4 行压为 2 行 + 2dp 进度条：频道名 20sp + 右侧 12sp 线路/分辨率与时间（时钟改为单行 `HH:mm`，网速同行显示）；第二行当前节目（`title · HH:mm–HH:mm · 剩余 N 分钟`）13sp；删除常驻「下一节目」；遮罩 `bg_top_gradient` 改顶部 `scrim_80`→透明，水平安全区 24dp |
| 3.2 换台信息卡 | 新增左下 `zapCard`（台标 56×42 或失败色块 + 频道名 18sp + 当前节目 13sp），`onChannelClick` 触发、4.5s 自动消失；面板/设置打开时隐藏 |
| 3.3 应用内提示 | 新增底部居中 `tvHint` 胶囊（`scrim_80`、16dp 圆角、14sp、2s/3.2s 自动消失、连续触发只留最新）；`MainActivity` 全部 82 处 `Toast.makeText` 替换为 `showHint()` |
| 3.4 播放状态胶囊 | 新增底部居中偏上 `playbackStatus`；`PlaybackManager.Listener` 增默认空实现 `onPlaybackBuffering(buffering)`，`STATE_BUFFERING/READY` 回调；主界面显示「正在缓冲…」、错误消息（URL 替换为「该线路」）、成功后隐藏 |
| 3.5 数字选台浮层 | `tvChannelNumber` 改 40sp `tnum`、`bg_channel_number` 改 `#66000000` 胶囊底 8dp 圆角、右上 24dp 安全边距 |

### Phase 4 一致性打磨与验证

| 步骤 | 结果 |
|---|---|
| 4.1 启动覆盖层 | `splash_overlay.xml` 文案/进度色改用 `text_primary/text_secondary/accent_soft`；`bg_splash.xml` 主渐变改 `#111827/#182238/#0B111C` |
| 4.2 图标盘点 | 动态统计未被引用的 13 个 drawable（`bg_channel`、`bg_control*`、`bg_circle*`、`bg_logo_plate`、`ic_list/next/pause/prev/settings/stop/switch_line`）并删除；导航图标统一 24dp/1.8dp |
| 4.3 字号/对比度审计 | 布局内无 `<12sp` 文本；设置正文 `text_secondary` 对深底对比度充足；`text_tertiary` 已不用于正文；所有浮层关键内容水平距边 ≥24dp |
| 4.4 性能检查 | N1 实机 `dumpsys gfxinfo` 50th=19ms、90th=69ms（含启动与视频播放阶段）；无新增崩溃日志（logcat 无 FATAL） |
| 4.5 回归与截图 | N1 实机截图：主页、频道面板（渐变底/台标/白环焦点/当前色条/详情栏）、设置页（线性图标/半透明卡片/渐变抽屉）、换台卡（4.5s 消失）、数字选台、提示胶囊、搜索/收藏/同时段既有功能；结束后恢复 N1 官方 v303 + 原始配置（uid u0_a49） |

## 二、改动文件

- 资源：`values/colors.xml`、`values/dimens.xml`（新）、`values/themes.xml`、`layout/activity_main.xml`、`layout/item_channel.xml`、`layout/item_group_header.xml`、`layout/item_epg_program.xml`、`layout/splash_overlay.xml`；`drawable/` 新增 `bg_panel_left_gradient`、`bg_zap_card`、`bg_hint_capsule`、`bg_status_capsule`、`bg_group_selected`、`ic_nav_*.xml`×11；重写 `bg_channel_card`、`bg_group_header`、`bg_item_focused`、`bg_logo_placeholder`、`bg_settings_panel`、`bg_settings_card`、`bg_option_selected`、`bg_search`、`bg_dialog_panel`、`bg_dialog_item`、`bg_top_gradient`、`bg_channel_number`、`bg_splash`；`color/nav_item_text.xml`（新）。
- 代码：`MainActivity.kt`、`ui/ChannelAdapter.kt`、`player/PlaybackManager.kt`。
- 文档：`docs/ui-redesign-plan.md`（补状态语义表）、`docs/ui-redesign-implementation.md`（本文件）。

## 三、未包含项（按计划说明）

- Phase 5 可选演进（EPG 时间轴、多画面、OLED 主题、设置搜索）按计划不实施。
- UI 改造 Phase 0–4 已随 `v1.16.9-b304` 发布并在 N1 覆盖安装验证（`v304_home.png`、`v304_panel.png`）。

## 四、发版后补测与收尾（2026-12-24）

- 播放状态胶囊实机断流验证：N1 上 `iptables -A OUTPUT -p tcp --dport 80 -j DROP` 制造断流 → 0–20s 显示「正在缓冲…」（`v304_stall.png`），约 30s 显示「线路 1/6：播放中断（线路 1），请手动换线路或重新打开」（`v304_error.png`，无 URL 泄露、含原因与下一步）；恢复网络后按右键换线路成功起播，胶囊随 `onPlaybackReady` 隐藏（`v304_recovered.png`）。测试规则已撤销。
- 代码审查后补做 4 项收尾修复，随 `v1.16.10` 发布（本地 `assembleDebug` 通过）：
  1. `bg_channel_card.xml` 增加 `state_focused + state_selected` 叠加态，使「当前播放频道获得焦点」时白环与左侧 3dp 强调色条同时存在，与状态语义规范一致；
  2. `MainActivity.showHint()` 增加主线程转发，消除原 Toast 批量替换后潜在的子线程调用静默丢提示问题；
  3. `MainActivity.onDestroy()` 补 `zapHandler`/`hintHandler` 回调清理；
  4. 删除频道行已无第三行的 `ChannelAdapter.epgNext` 与 `buildEpgNextMap()` 死代码，减少 EPG 加载时的全量 `notifyItemRangeChanged`。
- 新增「运行日志」开关：设置 → 调试区标题行右侧 `switchRuntimeLog`（默认开启），统一由 `RuntimeLog.kt` 控制 `settings/runtime_log_enabled`。关闭后启动、崩溃、播放错误、播放停滞快照、开机广播、更新链路全部停止写入 `app.log`；已有日志保留，仍可查看、导出与清空。N1 实测：关闭后重启 `app.log` 保持 4289 B 不变，重新开启后重启增至 4611 B。显式焦点链 `navDebug → switchRuntimeLog → btnClearCrashLog`，避免右键进入调试区误触「清空运行日志」。
