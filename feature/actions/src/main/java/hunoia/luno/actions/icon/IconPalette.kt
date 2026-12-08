package hunoia.luno.actions.icon

import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 动作库 / 识别规则 / 面板底栏 / 通知类型的可选图标（图标选择器的内容）。
 *
 * 这里放的是「用户给某个东西选的代表图标」，语义是「它是干什么的」；应用自身的控件图标
 * （关闭 / 展开箭头 / 完成勾）不进这里。[key] 落盘为字符串，与 [LunoIcon.id] 同一命名空间，
 * 图标本身随用户选的图标包切换（[LunoIcon.vector]）。
 *
 * 收录口径：同一语义只留一个（圆版 / 方版媒体图标只留方版；「永久删除」「完成」这类用户分不清的变体不上），
 * 按用户心智分七组。新增条目先确认 [LunoIcons] 里有对应常量，再补 `icon-packs/map/` 下对应包的 JSON 映射。
 */
data class PaletteIcon(
    val icon: LunoIcon,
    val label: String,
) {
    /** 落盘 key（= [LunoIcon.id]）。 */
    val key: String get() = icon.id
}

data class IconPaletteGroup(
    val title: String,
    val icons: List<PaletteIcon>,
)

object IconPalette {

    val groups: List<IconPaletteGroup> = listOf(
        IconPaletteGroup(
            "系统",
            listOf(
                PaletteIcon(LunoIcons.Android, "机器人"),
                PaletteIcon(LunoIcons.Settings, "设置"),
                PaletteIcon(LunoIcons.Tune, "调节"),
                PaletteIcon(LunoIcons.Build, "工具"),
                PaletteIcon(LunoIcons.Code, "代码"),
                PaletteIcon(LunoIcons.Terminal, "终端"),
                PaletteIcon(LunoIcons.PowerSettingsNew, "电源"),
                PaletteIcon(LunoIcons.Refresh, "刷新"),
                PaletteIcon(LunoIcons.VisibilityOff, "隐藏"),
                PaletteIcon(LunoIcons.Shield, "盾牌"),
                PaletteIcon(LunoIcons.Lock, "锁定"),
                PaletteIcon(LunoIcons.VerifiedUser, "已验证"),
                PaletteIcon(LunoIcons.Widgets, "小组件"),
            ),
        ),
        IconPaletteGroup(
            "导航",
            listOf(
                PaletteIcon(LunoIcons.Home, "主页"),
                PaletteIcon(LunoIcons.ArrowBack, "返回"),
                PaletteIcon(LunoIcons.ArrowForward, "前进"),
                PaletteIcon(LunoIcons.Menu, "菜单"),
                PaletteIcon(LunoIcons.Apps, "应用网格"),
                PaletteIcon(LunoIcons.Dashboard, "仪表盘"),
                PaletteIcon(LunoIcons.ViewCarousel, "轮播"),
                PaletteIcon(LunoIcons.OpenInNew, "打开"),
                PaletteIcon(LunoIcons.TouchApp, "点击"),
                PaletteIcon(LunoIcons.Gesture, "手势"),
                PaletteIcon(LunoIcons.Swipe, "滑动"),
                PaletteIcon(LunoIcons.ExpandMore, "展开"),
            ),
        ),
        IconPaletteGroup(
            "媒体",
            listOf(
                PaletteIcon(LunoIcons.PlayArrow, "播放"),
                PaletteIcon(LunoIcons.Pause, "暂停"),
                PaletteIcon(LunoIcons.StopCircle, "停止"),
                PaletteIcon(LunoIcons.SkipNext, "下一首"),
                PaletteIcon(LunoIcons.SkipPrevious, "上一首"),
                PaletteIcon(LunoIcons.FastForward, "快进"),
                PaletteIcon(LunoIcons.VolumeUp, "音量"),
                PaletteIcon(LunoIcons.MusicNote, "音乐"),
                PaletteIcon(LunoIcons.Movie, "视频"),
                PaletteIcon(LunoIcons.Mic, "麦克风"),
            ),
        ),
        IconPaletteGroup(
            "通信",
            listOf(
                PaletteIcon(LunoIcons.Call, "电话"),
                PaletteIcon(LunoIcons.Mail, "邮件"),
                PaletteIcon(LunoIcons.Message, "短信"),
                PaletteIcon(LunoIcons.Notifications, "通知"),
                PaletteIcon(LunoIcons.NotificationsActive, "通知（开）"),
                PaletteIcon(LunoIcons.NotificationsOff, "勿扰"),
            ),
        ),
        IconPaletteGroup(
            "工具",
            listOf(
                PaletteIcon(LunoIcons.Search, "搜索"),
                PaletteIcon(LunoIcons.QrCode, "二维码"),
                PaletteIcon(LunoIcons.Link, "链接"),
                PaletteIcon(LunoIcons.Share, "分享"),
                PaletteIcon(LunoIcons.Upload, "上传"),
                PaletteIcon(LunoIcons.FileDownload, "下载"),
                PaletteIcon(LunoIcons.Description, "文档"),
                PaletteIcon(LunoIcons.Screenshot, "截图"),
                PaletteIcon(LunoIcons.Camera, "相机"),
                PaletteIcon(LunoIcons.Image, "图片"),
                PaletteIcon(LunoIcons.Palette, "调色"),
                PaletteIcon(LunoIcons.Edit, "编辑"),
                PaletteIcon(LunoIcons.Brush, "画笔"),
                PaletteIcon(LunoIcons.Highlight, "高亮"),
                PaletteIcon(LunoIcons.Timer, "计时"),
                PaletteIcon(LunoIcons.Alarm, "闹钟"),
                PaletteIcon(LunoIcons.Crop, "裁剪"),
                PaletteIcon(LunoIcons.Assistant, "助手"),
                PaletteIcon(LunoIcons.AutoAwesome, "智能"),
                PaletteIcon(LunoIcons.Web, "网页"),
            ),
        ),
        IconPaletteGroup(
            "设备",
            listOf(
                PaletteIcon(LunoIcons.FlashlightOn, "手电筒"),
                PaletteIcon(LunoIcons.Vibration, "震动"),
                PaletteIcon(LunoIcons.ScreenLockPortrait, "竖屏锁定"),
                PaletteIcon(LunoIcons.ScreenRotation, "自动旋转"),
                PaletteIcon(LunoIcons.Splitscreen, "分屏"),
                PaletteIcon(LunoIcons.Wifi, "Wi-Fi"),
                PaletteIcon(LunoIcons.Bluetooth, "蓝牙"),
                PaletteIcon(LunoIcons.SignalCellularAlt, "移动数据"),
                PaletteIcon(LunoIcons.AirplanemodeActive, "飞行模式"),
                PaletteIcon(LunoIcons.LocationOn, "定位"),
                PaletteIcon(LunoIcons.BatteryFull, "电池"),
                PaletteIcon(LunoIcons.Brightness6, "亮度"),
                PaletteIcon(LunoIcons.DarkMode, "深色"),
                PaletteIcon(LunoIcons.Smartphone, "手机"),
                PaletteIcon(LunoIcons.Star, "收藏"),
                PaletteIcon(LunoIcons.FavoriteBorder, "喜欢"),
                PaletteIcon(LunoIcons.Person, "用户"),
            ),
        ),
        IconPaletteGroup(
            "记账",
            listOf(
                PaletteIcon(LunoIcons.AccountBalance, "银行"),
                PaletteIcon(LunoIcons.LocalAtm, "ATM"),
                PaletteIcon(LunoIcons.AttachMoney, "现金"),
                PaletteIcon(LunoIcons.CurrencyExchange, "汇率"),
                PaletteIcon(LunoIcons.ReceiptLong, "账单"),
                PaletteIcon(LunoIcons.RequestQuote, "贷款"),
                PaletteIcon(LunoIcons.Restaurant, "餐饮"),
                PaletteIcon(LunoIcons.DirectionsBus, "交通"),
                PaletteIcon(LunoIcons.ShoppingBag, "购物"),
                PaletteIcon(LunoIcons.CleaningServices, "日用"),
                PaletteIcon(LunoIcons.SportsEsports, "娱乐"),
                PaletteIcon(LunoIcons.LocalHospital, "医疗"),
                PaletteIcon(LunoIcons.School, "学习"),
                PaletteIcon(LunoIcons.Payments, "工资"),
                PaletteIcon(LunoIcons.Savings, "理财"),
                PaletteIcon(LunoIcons.Redeem, "红包"),
                PaletteIcon(LunoIcons.AccountBalanceWallet, "钱包"),
                PaletteIcon(LunoIcons.CreditCard, "银行卡"),
            ),
        ),
        IconPaletteGroup(
            "操作",
            listOf(
                PaletteIcon(LunoIcons.ContentCopy, "复制"),
                PaletteIcon(LunoIcons.ContentPaste, "粘贴"),
                PaletteIcon(LunoIcons.Delete, "删除"),
                PaletteIcon(LunoIcons.Save, "保存"),
                PaletteIcon(LunoIcons.Check, "完成"),
                PaletteIcon(LunoIcons.Add, "添加"),
                PaletteIcon(LunoIcons.Remove, "移除"),
                PaletteIcon(LunoIcons.Close, "关闭"),
                PaletteIcon(LunoIcons.Shuffle, "随机"),
                PaletteIcon(LunoIcons.SwapHoriz, "切换"),
                PaletteIcon(LunoIcons.Undo, "撤销"),
                PaletteIcon(LunoIcons.Redo, "重做"),
                PaletteIcon(LunoIcons.Info, "信息"),
                PaletteIcon(LunoIcons.Warning, "警告"),
            ),
        ),
    )

    val all: List<PaletteIcon> = groups.flatMap { it.icons }

    private val byKeyMap: Map<String, LunoIcon> = all.associate { it.key to it.icon }

    /**
     * 按落盘 key 查图标。查不到有两种情况：自定义文字（调用方按 [looksLikeKey] 区分），
     * 或引用了已删除的旧 key —— 后者由调用方回退到类型默认图标，不再当文字渲染。
     */
    fun byKey(key: String?): LunoIcon? = key?.let { byKeyMap[it] }

    /** key 形态判定：纯 snake_case 才可能是 palette key；中文 / emoji / 带空格的是自定义文字。 */
    private val keyShape = Regex("^[a-z][a-z0-9_]*$")

    fun looksLikeKey(key: String): Boolean = keyShape.matches(key)
}
