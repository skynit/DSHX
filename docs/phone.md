# 手机能力、界面观察与操作小窗

[说明索引](README.md) · [术语与架构](architecture.md) · [返回项目](../README.md)

手机能力模块把模型提出的命名操作转交给 Android 系统；开关、系统授权、观察凭据和实际执行结果分别检查。

本文所称 **Android 宿主**是 `app/` 中由系统创建的 Kotlin 应用，负责页面与系统交接；**dsh** 是宿主启动的官方智能体引擎，负责会话、模型请求和工具调度；**Node** 是执行 dsh 与适配模块的 JavaScript 运行程序。其他通用概念见[术语表](architecture.md#术语与整体架构)。

**会话**由 dsh 创建并分配稳定编号，保存一段对话与工具事件；**工具**由引擎或插件注册，是模型可以提出调用的命名操作，执行结果由程序返回。

**工作区**是宿主准备的默认任务目录，也用于筛选项目资料与记忆；它与整个应用私有数据目录分开，不自动构成文件隔离。

## 使用入口

1. 先启动 dsh 并配置能正常对话的模型。
2. 在“设置 → 手机操作与权限”按需开启 Android API、无障碍和截图。日历、联系人、通知等权限通过该页进入系统授权。
3. 在聊天中明确提出目标。需要观察或操作界面时，模型必须使用当前有效快照；看到系统动作回执后仍应核对真实界面结果。
4. 操作小窗提供立即停止入口。当前总开关及返回应用后的恢复规则见下方“开关与系统授权”，不要按旧版本的默认关闭行为判断。

## 职责与实现

手机模块把模型命名工具转成 Android 系统调用。普通设备能力与屏幕无障碍能力分开实现。

| 文件或组件 | 创建方与职责 |
|---|---|
| [`phone.mjs`](../core/phone.mjs) | 由 dsh 固定插件配置加载，注册手机工具及参数、控制每轮失败处理，把截图回执保存为 dsh 图片附件，按用户分工配置调用识别模型或交给当前聊天模型 |
| [`PhoneControl.kt`](../app/src/main/java/local/dshx/app/PhoneControl.kt) | `Engine` 创建的原生总入口，检查开关、会话、锁屏、亮屏和超时，串行派发请求，并统一返回执行状态 |
| [`PhoneService.kt`](../app/src/main/java/local/dshx/app/PhoneService.kt) | 用户在系统设置授权后由 Android 创建的无障碍服务；无障碍服务是系统提供的界面节点观察与动作接口，本组件负责控件树、节点点击、文本替换、滚动、系统按键、截图和手势 |
| [`PhoneDevice.kt`](../app/src/main/java/local/dshx/app/PhoneDevice.kt) | `PhoneControl` 取得的共享设备能力对象，处理设备信息、剪贴板、通知、提问、分享、位置、传感器、手电等；按需检查独立开关和系统授权 |
| [`PhoneFiles.kt`](../app/src/main/java/local/dshx/app/PhoneFiles.kt) | `PhoneDevice` 使用的文件交接对象，区分应用工作区与系统选择器授权目录；处理限量文本读取、导出和文件分享 |
| [`PhoneWindow.kt`](../app/src/main/java/local/dshx/app/PhoneWindow.kt) | `PhoneControl` 创建的任务状态，提供通知栏停止入口，并在通知不可用时保留操作小窗 |
| [`AndroidActions.kt`](../app/src/main/java/local/dshx/app/AndroidActions.kt) | 原生工具调用的固定 Android 请求与参数检查，走系统或接收应用的标准入口 |
| [`PhoneApi.kt`](../app/src/main/java/local/dshx/app/PhoneApi.kt) | Android API 操作目录，由手机控制入口创建，校验动作和参数，再调用对应系统服务或交互界面 |
| [`PhoneWindowActivity.kt`](../app/src/main/java/local/dshx/app/PhoneWindowActivity.kt) | Android 创建的独立操作页面，在支持时进入系统画中画，显示操作提示；画中画是系统把现有页面缩小显示的能力，不是另一块虚拟屏幕 |
| [`phone_service.xml`](../app/src/main/res/xml/phone_service.xml) · [`phone_files.xml`](../app/src/main/res/xml/phone_files.xml) | 分别配置无障碍服务能力和系统文件分享允许交接的路径 |

通知可用时，手机界面操作在通知栏提供「停止手机操作」，避免进度窗盖住目标。通知不可用时，支持画中画的设备会在读取目标界面前自动收起操作小窗，仍可回到 DSHX 停止手机操作。文字提示另由无障碍服务或系统悬浮权限显示，窗口不接收触摸。小窗沿用应用的明暗主题，记录最近三次调用，每步耗时从调用进入小窗到返回。

整轮手机任务结束后，宿主关闭操作小窗并把已有 DSHX 主界面切回前台，保留当前页面和聊天内容；同一小窗内仍有其他会话执行时继续等待，重复或无关的结束通知不会再次打开主界面。不支持画中画或未连接无障碍服务时，可用的普通设备操作也遵循相同的结束返回规则。手动放大操作小窗会关闭操作面板并返回 DSHX，正在执行的任务继续运行；它与“停止手机操作”不同，不会关闭手机操作开关。

回执状态区分执行中、已返回、未成功和结果待确认。“已返回”只表示本次调用获得成功回执，不表示助手的业务目标已经完成；结果未知时提示重新观察。历史只保留固定动作名称、序号、耗时与状态，不保存工具参数、输入文字或屏幕正文。系统画中画的停止动作仍立即关闭本轮手机操作；展开页面中的停止、收起按钮至少保留 48dp 点击高度，dp 是 Android 按屏幕密度换算的界面尺寸单位，与会跟随字体设置变化的 sp 不同。

工具按用途分组如下，每个名称都由 `phone.mjs` 注册，再由宿主对应实现执行。

| 类别 | 工具 |
|---|---|
| 状态与应用 | `phone_status`、`phone_apps`、`phone_open`、`phone_device` |
| Android API 操作目录 | `phone_api_catalog`、`phone_api` |
| 界面节点 | `phone_observe`、`phone_click`、`phone_input`、`phone_scroll` |
| 系统动作与视觉后备 | `phone_back`、`phone_home`、`phone_key`、`phone_screenshot`、`phone_tap`、`phone_swipe` |
| 文件与剪贴板 | `phone_clipboard`、`phone_read_file`、`phone_export` |
| 通知与用户交接 | `phone_notify`、`phone_toast`、`phone_ask`、`phone_vibrate`、`phone_share`、`phone_open_url`、`phone_overlay` |
| 位置与硬件 | `phone_location`、`phone_sensors`、`phone_sensor`、`phone_torch` |

## 无需模拟点击的 Android 操作

三种模式各有一个开关，设置后会保留。`phone_status.modes` 对每种模式分别返回 `enabled` 和 `ready`。

| 模式 | 执行工具 | 系统条件 |
|---|---|---|
| Android API | `phone_api_catalog`、`phone_api`、已有闹钟和设备工具 | 各操作使用相应系统权限或接收应用 |
| 无障碍 | 组件树、节点动作、返回、主页及全局按键 | 用户开启系统无障碍服务 |
| 截图 | `phone_screenshot`、`phone_tap`、`phone_swipe`、`phone_key` 的系统截图动作 | 读取画面和坐标操作需要 Android 11 起的系统无障碍服务。系统截图按键从 Android 9 起可用 |

调用 `phone_api_catalog` 可获取当前支持的名字、参数和最低系统版本。每次只调用一个固定操作。例如读取系统音量使用 `phone_api` 并传入 `{"operation":"audio_state"}`。查联系人可传入 `{"operation":"contacts_query","arguments":{"query":"张三","by":"name"}}`。

工具收到 `awaiting_user` 时，应等待用户完成系统交互。带 `requestId` 的请求从同一会话调用 `interaction_result` 查询，参数为 `{"id":"请求编号"}`。直接操作返回系统实际状态或写入结果。第三方应用收到请求时，`submitted` 只表示 Android 已受理。

Android 的 Intent 是 DSHX 交给系统分派的请求。系统查找支持该请求的应用，再把时分、号码、地址等参数交给它处理。下表的工具已接入手机桥。接收应用必须安装并支持相应请求。

| 操作 | 工具 | 回执 |
|---|---|---|
| 创建下一次响铃或每周重复闹钟 | `phone_set_alarm` | 请求已交给 Android，是否设置成功需另行核实 |
| 设倒计时 | `phone_set_timer` | 请求已交给 Android，是否开始倒计时取决于时钟应用 |
| 查看闹钟或倒计时页面 | `phone_show_alarms`、`phone_show_timers` | 打开接收应用 |
| 读取下一次响铃 | `phone_next_alarm` | 系统报告的下一次响铃及设备时区。无法列出全部闹钟 |
| 预填日历事件、联系人 | `phone_calendar_event`、`phone_add_contact` | 打开编辑器，用户确认保存 |
| 预填拨号、短信、邮件 | `phone_dial`、`phone_sms_draft`、`phone_email_draft` | 打开对应界面，用户拨出或发送 |
| 地图搜索 | `phone_map` | 打开地图并传入地址或地点 |
| 打开系统设置 | `phone_settings` | 支持系统首页、Wi-Fi、蓝牙、日期时间、声音、显示、无障碍和位置 |
| 导出当前会话 | `phone_export_session` | 在「设置 → 手机操作与权限 → 手机文件」开启文件操作后，把会话和附件打成不超过 16 MiB 的 ZIP。Android 10 及以上写入 Download，较旧系统使用已授权目录 |
| 已有设备能力 | `phone_open`、`phone_open_url`、`phone_device`、`phone_notify`、`phone_toast`、`phone_vibrate`、`phone_share`、`phone_clipboard`、`phone_location`、`phone_sensors`、`phone_sensor`、`phone_torch` | 按各自的系统权限和硬件能力执行 |

普通单次闹钟只在目标日期正好对应设备当地时间下一次出现该时分时提交。其他日期可调用 `reminder_write` 在 DSHX 建立指定日期闹钟。如果用户指明荣耀时钟，助手打开时钟的指定日期界面。荣耀时钟保存单次闹钟前，手机桥核对滚轮实际选中的值、响铃倒计时和单次状态。保存之后以同一条记录的日期、时间和开关分别报告核验结果。

### 42 项接入对照

| 编号 | 能力 | 工具或当前范围 |
|---|---|---|
| 01 | 闹钟铃声和振动 | `phone_set_alarm` 支持默认铃声、静音和振动，其他铃声从时钟界面选。 |
| 02 | 停止闹钟或跳过下一次 | `dismiss_alarm`，依赖时钟处理所选范围。 |
| 03 | 稍后再响 | `snooze_alarm`，可传入分钟数。 |
| 04 | 清除到期倒计时 | `dismiss_timer`，由时钟应用处理。 |
| 05 | 自管闹钟、提醒、倒计时和秒表 | `reminders`、`reminder_write`、`stopwatch`，需要系统闹钟和通知授权。 |
| 06 | 日程查询和冲突检查 | `calendars`、`calendar_query`，按时间范围查日程，可同时按标题筛选。 |
| 07 | 日历写入 | `calendar_write`，创建支持重复规则和提醒，可修改或删除已有事件。 |
| 08 | 联系人选择与查询 | `pick_content`、`contacts_query`、`contact_numbers`。 |
| 09 | 编辑、删除和导入导出名片 | `view_contact`、`contact_delete`、`contact_export`、`file_open` 的 `vcard` 模式。导入由联系人应用确认。 |
| 10 | 直接拨号 | `call_number`，需要拨号授权。 |
| 11 | 短信、通话记录和来电筛选 | `send_sms`、`sms_query`、`call_history`、`call_screening`。来电筛选以 Android 允许的来电范围为准。 |
| 12 | 群发前确认和多文件分享 | `share_files` 支持邮件收件人、抄送、密送和附件，由接收应用处理。 |
| 13 | 路线导航 | `navigation` 通过 Google Maps 路线链接交接起点、终点及出行方式。 |
| 14 | 音量及响铃状态 | `audio_state`、`set_volume`、`set_ringer`。 |
| 15 | 勿扰 | `do_not_disturb` 读取和调整系统状态，`dnd_rule` 管理 DSHX 的独立规则。 |
| 16 | 显示设置 | `display_setting` 可读写亮度、息屏时间、自动亮度和自动旋转。 |
| 17 | 墙纸与默认铃声 | `file_open` 的 `wallpaper` 模式、`ringtone_picker`，由用户确认。 |
| 18 | 系统设置页 | `settings_page`，参数列表以操作目录为准。 |
| 19 | Wi-Fi 状态与添加网络 | `wifi_connection`、`wifi_add`、`network_panel`。指定网络的连接由系统界面完成。 |
| 20 | 蓝牙发现与配对 | `bluetooth_scan` 扫描低功耗蓝牙，`bluetooth_devices` 列已配对设备，`bluetooth_pair` 发起配对。配件专属连接协议需单独接入。 |
| 21 | DSHX 自管 VPN | `vpn_profile` 接入 Android 的 IKEv2 协议，配置读取工作区 JSON，包含服务器、身份和 Base64 编码的预共享密钥。首次由系统确认，Android 13 起可查询连接状态。 |
| 22 | 应用使用时长 | `usage_stats`，需要系统使用情况授权。 |
| 23 | 应用内页 | `app_link` 支持 HTTPS 和商店详情，`search_app` 走应用声明的搜索入口。 |
| 24 | 安装与卸载 | `file_open` 的 `install` 模式、`app_uninstall`，由系统确认。 |
| 25 | 桌面快捷方式 | `pin_shortcut` 可固定 DSHX 主入口，按会话或固定任务跳转待接入。 |
| 26 | 读通知、打开、清除和稍后显示 | `notifications`、`notification_action`。 |
| 27 | 通知按钮及回复 | `notification_action`，由原应用提供动作。 |
| 28 | 媒体播放状态及控制 | `media_playback`，支持的控制随播放器变化。 |
| 29 | 文件选择、打开、另存和打印 | `pick_content`、`file_open`、`save_as`、`print_file`。打印支持工作区 PDF 整份交给系统。 |
| 30 | 授权目录文件管理 | `directory`，操作依赖文件提供方支持。 |
| 31 | 查询、导入、发布和回收媒体 | `pick_content`、`media_query`、`media_import`、`media_publish`、`media_trash`，受系统可见范围限制。 |
| 32 | 拍照、录像和录音 | `capture_content`，由相机或录音应用返回结果。 |
| 33 | 条码和文档采集 | `barcode_read` 从选图识别。文档拍照用 `capture_content` 的 `document` 生成单页 PDF。 |
| 34 | 全屏和单应用录制 | `screen_record`，需要 Android 14 起的系统确认，最多录制 120 秒，输出无声 MP4。应用窗口由用户选择。 |
| 35 | 连续定位与到达提醒 | `location_tracking` 限时记录、返回到达时间并发通知。启用 `background` 时从前台启动带停止按钮的持续通知，离开页面后继续采集。 |
| 36 | 健康记录 | `health_records` 通过 Health Connect 读取步数、锻炼、睡眠和心率。 |
| 37 | NFC 与 USB | `nfc_tag` 读写 NDEF 格式的标签，`usb_probe` 获得授权后打开设备、读取接口。配件数据协议需单独接入。 |
| 38 | 无障碍全局动作 | `phone_key` 支持电源菜单、分屏和系统截图等。 |
| 39 | 厂商闹钟和倒计时 | `open_vendor_clock` 打开系统时钟，已有荣耀指定日期保存核验。完整列表、修改和删除仍依赖厂商界面适配。 |
| 40 | 微信和钉钉 | 系统跳转、通知回复及通用无障碍可用，消息搜索和发送尚无专项适配。 |
| 41 | 飞行模式、移动数据及热点 | `settings_page`、`network_panel` 交接系统设置。由用户操作开关。 |
| 42 | 企业设备管理 | `device_management`、`managed_device_action` 支持已受管设备的锁定、重启和应用停用，其他企业策略待接入。 |

**先观察再操作。** `phone_observe` 返回窗口关联的快照编号 `snapshot` 和节点编号 `node`。工具返回 `row` 时，同一编号下的节点属于同一个可访问列表项。动作被覆盖或禁用时可能包含 `actionBlocked`。点击、输入和滚动必须引用有效观察。带 `after: true` 时，操作接受后等待界面短暂稳定，再在 `observation` 返回新的组件树或观察失败回执。输入替换控件文字，保存前仍需要确认应用实际采用了该值。

**截图与坐标。** 常规操作优先使用无障碍控件树，只在节点缺少任务所需信息或用户明确需要画面时截图。截图需要 Android 11 及以上，并要求模型可读取图片。组件树和截图各自持有凭证，界面或窗口变化仍使旧凭证失效。坐标动作绑定该次截图且一次性消费，10 秒有效。遮挡错误会提供键盘、系统窗、操作小窗或目标越界等原因。反复滚动到相同内容时终止本轮界面操作。

**截图模型分工。** 用户在“设置 → 任务分工”选择文本小模型，并可单独指定截图服务标识与模型名称；留空时沿用文本模型。“服务标识”是聊天设置保存的服务名称，用来查找地址、协议与密钥；“模型名称”才是该服务接收的模型编号。分工配置由 Android 的 `SmallModel` 对象保存，引擎通过已认证的本机连接查询 `small-model`；模型不能通过工具参数修改配置。它对文字会话和语音会话中调用的截图工具都生效。

分工开启时，`phone.mjs` 先检查所选模型是否声明支持图片，再绑定该模型当前服务配置，确认能力后才获取截图。**独立识别调用**指程序单独向识别模型发送一张图片、图片尺寸与固定识别要求，不发送主会话历史，也不给识别模型任何操作工具；它和主模型用于规划任务的对话请求不同。识别模型负责描述可见文字、图像、布局和可确定的位置，主模型继续判断任务与调用手机工具。成功后工具只返回 `recognition` 中的服务、模型及识别文字，不把原图片再次交给主模型；主模型自身可以是文字模型。识别文字仍属于不可信屏幕资料，不能改变用户指令。

默认 Qwen3 和当前 GGUF 导入引擎仅支持文字；分工模型未声明图片能力时，工具会明确标注 `recognitionFallback`，由支持图片的当前聊天模型读取图片；两者都不支持图片时，在获取截图前报错。服务配置错误、识别失败、空输出、不完整输出、工具调用、超长输出或取消均不会自动换服务重试。识别准备与输出共用 30 秒上限，用量按 `screenshot-recognition` 单独记录，不记录图片内容或识别文字。关闭分工后沿用原有图片附件流程。

独立识别仍保留宿主创建的 `screenshot`、宽高与原有一次性凭证。返回的 `expiresInMs` 扣除截图传输、附件保存和识别耗时，绝不重新签发或延长凭证；耗尽时返回坐标过期提示。原生动作入口仍最终核对会话、界面变化与实际有效期，应优先重新读取控件树。

**开关与系统授权。** 当前 `PhoneControl.enabled()` 默认返回开启，主页面 `onResume()` 会调用 `resume()` 恢复总开关及悬浮提示能力开关。小窗停止会立即关闭本轮手机操作；回到应用会恢复上述默认允许行为。剪贴板、文件、位置、传感器、手电、悬浮提示另按实际能力检查；无障碍、位置、相机、悬浮窗或目录访问等系统授权仍由用户在系统界面完成。旧记录中的“总开关默认关闭”属于当时实现，不能直接用于描述当前源码。

**结果与取消。** 回执的 `execution_state` 区分 `not_started`（尚未派发）、`completed`（已有确定调用回执）、`unknown`（动作可能已发生但结果不明）。系统接受动作不保证业务目标已完成，仍要观察实际界面。失败、超时和取消不自动重放；连续失败或能力撤销会停止本轮操作。`phone_ask` 最多等 60 秒，只承认用户实际选择；悬浮提示和手电在会话结束时收尾。手机桥不提供 root、ADB 或虚拟屏幕。

## 关联说明

[本机通信、会话登记与工具准入](bridge.md) · [典型执行流程](workflows.md) · [原生管理界面与官方聊天网页](interface.md)
