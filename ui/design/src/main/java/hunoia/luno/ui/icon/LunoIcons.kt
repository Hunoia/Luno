package hunoia.luno.ui.icon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 语义图标：全站单色 UI 图标的唯一引用形态（ui-guidelines §1 原则 1、§2.5「图标风格」）。
 *
 * 页面与组件只持有 [LunoIcon]，由 [vector] 在组合期按当前图标包解析成 `ImageVector`；
 * 页面不得 import 任何图标库。`id` 是跨包映射的主键（Material snake_case 名），
 * 与动作库 / 识别规则 / 面板底栏落盘的图标 key 同一命名空间。
 */
@Immutable
class LunoIcon internal constructor(
    val id: String,
    /** RTL 下需要水平翻转的图标（返回 / 前进 / 外链等方向语义）。 */
    val autoMirrored: Boolean = false,
) {
    /** 当前图标包下的矢量；每次组合读 [LocalIconPack]，切包即整棵子树重取。 */
    val vector: ImageVector
        @Composable @ReadOnlyComposable
        get() = IconPacks.resolve(LocalIconPack.current, this)

    override fun equals(other: Any?): Boolean = other is LunoIcon && other.id == id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = "LunoIcon($id)"
}

/**
 * 全站语义图标清单。
 *
 * **新增图标先加到这里，再补 `icon-packs/map/` 下对应包的 JSON 映射**；门禁 `IconPackBoundaryTest`
 * 会拒绝任何包缺映射。同一语义只留一个常量（同义变体已合并：Clear / Cancel → Close，
 * Done / TaskAlt → Check …）；toggle 两态（Lock / LockOpen、Visibility / VisibilityOff）各留一个。
 */
object LunoIcons {

    // ---- 系统 / 通用 ----
    val AcUnit = LunoIcon("ac_unit")
    val Accessibility = LunoIcon("accessibility")
    val Add = LunoIcon("add")
    val AddChart = LunoIcon("add_chart")
    val AddTask = LunoIcon("add_task")
    val Adjust = LunoIcon("adjust")
    val AirplanemodeActive = LunoIcon("airplanemode_active")
    val Alarm = LunoIcon("alarm")
    val AllInclusive = LunoIcon("all_inclusive")
    val Android = LunoIcon("android")
    val AppShortcut = LunoIcon("app_shortcut")
    val Apps = LunoIcon("apps")
    val Assistant = LunoIcon("assistant")
    val AutoAwesome = LunoIcon("auto_awesome")
    val AutoFixOff = LunoIcon("auto_fix_off")
    val BatteryChargingFull = LunoIcon("battery_charging_full")
    val BatteryFull = LunoIcon("battery_full")
    val Block = LunoIcon("block")
    val Bluetooth = LunoIcon("bluetooth")
    val BlurOn = LunoIcon("blur_on")
    val Brightness6 = LunoIcon("brightness_6")
    val BrightnessAuto = LunoIcon("brightness_auto")
    val Brush = LunoIcon("brush")
    val BugReport = LunoIcon("bug_report")
    val Build = LunoIcon("build")
    val Camera = LunoIcon("camera")
    val Category = LunoIcon("category")
    val CenterFocusStrong = LunoIcon("center_focus_strong")
    val ChangeHistory = LunoIcon("change_history")
    val CleaningServices = LunoIcon("cleaning_services")
    val CreditCard = LunoIcon("credit_card")
    val CloudOff = LunoIcon("cloud_off")
    val Code = LunoIcon("code")
    val DarkMode = LunoIcon("dark_mode")
    val Dashboard = LunoIcon("dashboard")
    val Description = LunoIcon("description")
    val DocumentScanner = LunoIcon("document_scanner")
    val DragHandle = LunoIcon("drag_handle")
    val Gesture = LunoIcon("gesture")
    val GridOn = LunoIcon("grid_on")
    val GridView = LunoIcon("grid_view")
    val Highlight = LunoIcon("highlight")
    val HorizontalRule = LunoIcon("horizontal_rule")
    val Image = LunoIcon("image")
    val Info = LunoIcon("info")
    val Keyboard = LunoIcon("keyboard")
    val Lightbulb = LunoIcon("lightbulb")

    // 记账语义（种子分类 / 支付方式）：snake_case 是 Material 名，映射表见 icon-packs/map/。
    val AccountBalance = LunoIcon("account_balance")
    val AccountBalanceWallet = LunoIcon("account_balance_wallet")
    val AttachMoney = LunoIcon("attach_money")
    val CurrencyExchange = LunoIcon("currency_exchange")
    val DirectionsBus = LunoIcon("directions_bus")
    val LocalAtm = LunoIcon("local_atm")
    val LocalHospital = LunoIcon("local_hospital")
    val Payments = LunoIcon("payments")
    val ReceiptLong = LunoIcon("receipt_long", autoMirrored = true)
    val Redeem = LunoIcon("redeem")
    val RequestQuote = LunoIcon("request_quote")
    val Restaurant = LunoIcon("restaurant")
    val Savings = LunoIcon("savings")
    val School = LunoIcon("school")
    val ShoppingBag = LunoIcon("shopping_bag")
    val SportsEsports = LunoIcon("sports_esports")
    val Palette = LunoIcon("palette")
    val Person = LunoIcon("person")
    val QrCode = LunoIcon("qr_code")
    val Rectangle = LunoIcon("rectangle")
    val Repeat = LunoIcon("repeat")
    val ScreenLockPortrait = LunoIcon("screen_lock_portrait")
    val ScreenRotation = LunoIcon("screen_rotation")
    val Screenshot = LunoIcon("screenshot")
    val Settings = LunoIcon("settings")
    val Shield = LunoIcon("shield")
    val Shuffle = LunoIcon("shuffle")
    val Speed = LunoIcon("speed")
    val Star = LunoIcon("star")
    val StarBorder = LunoIcon("star_border")
    val Straighten = LunoIcon("straighten")
    val Swipe = LunoIcon("swipe")
    val Terminal = LunoIcon("terminal")
    val TextFields = LunoIcon("text_fields")
    val Timer = LunoIcon("timer")
    val Today = LunoIcon("today")
    val TouchApp = LunoIcon("touch_app")
    val Tune = LunoIcon("tune")
    val VerifiedUser = LunoIcon("verified_user")
    val Widgets = LunoIcon("widgets")
    val Window = LunoIcon("window")

    // ---- 导航 / 方向 ----
    // 同义变体已合并：KeyboardArrowLeft/Right → ArrowBack/Forward，KeyboardArrowDown/Up → ExpandMore/Less。
    // 例外：chevron_right 是「行尾进入下级」的指示符（尖角 >，走 LunoNavChevron），
    // 与 arrow_forward 的「朝前 / 前进」方向语义分开，不要互相替代。
    val ArrowBack = LunoIcon("arrow_back", autoMirrored = true)
    val ArrowDownward = LunoIcon("arrow_downward")
    val ArrowForward = LunoIcon("arrow_forward", autoMirrored = true)
    val ArrowOutward = LunoIcon("arrow_outward")
    val ArrowUpward = LunoIcon("arrow_upward")
    val ChevronRight = LunoIcon("chevron_right", autoMirrored = true)
    val CompareArrows = LunoIcon("compare_arrows")
    val ExpandLess = LunoIcon("expand_less")
    val ExpandMore = LunoIcon("expand_more")
    val Home = LunoIcon("home")
    val SwapHoriz = LunoIcon("swap_horiz")

    // ---- 文本格式 ----
    val DataObject = LunoIcon("data_object")
    val FormatBold = LunoIcon("format_bold")
    val FormatItalic = LunoIcon("format_italic")
    val FormatQuote = LunoIcon("format_quote")
    val FormatStrikethrough = LunoIcon("format_strikethrough")

    // ---- 操作 / 状态 ----
    val Check = LunoIcon("check")
    val CheckCircle = LunoIcon("check_circle")
    val Checklist = LunoIcon("checklist")
    val Close = LunoIcon("close")
    val ClearAll = LunoIcon("clear_all")
    val ContentCopy = LunoIcon("content_copy")
    val ContentPaste = LunoIcon("content_paste")
    val Delete = LunoIcon("delete")
    val DoNotDisturbOn = LunoIcon("do_not_disturb_on")
    val Edit = LunoIcon("edit")
    val FavoriteBorder = LunoIcon("favorite_border")
    val FileDownload = LunoIcon("file_download")
    val FileOpen = LunoIcon("file_open")
    val Filter9Plus = LunoIcon("filter_9_plus")
    val FitScreen = LunoIcon("fit_screen")
    val FlipToFront = LunoIcon("flip_to_front")
    val FormatColorFill = LunoIcon("format_color_fill")
    val FormatListBulleted = LunoIcon("format_list_bulleted", autoMirrored = true)
    val History = LunoIcon("history")
    val Layers = LunoIcon("layers")
    val LayersClear = LunoIcon("layers_clear")
    val LibraryBooks = LunoIcon("library_books", autoMirrored = true)
    val Link = LunoIcon("link")
    val List = LunoIcon("list", autoMirrored = true)
    val Lock = LunoIcon("lock")
    val LockOpen = LunoIcon("lock_open")
    val Menu = LunoIcon("menu")
    val MoreHoriz = LunoIcon("more_horiz")
    val MoreVert = LunoIcon("more_vert")
    val OpenInFull = LunoIcon("open_in_full")
    val OpenInNew = LunoIcon("open_in_new", autoMirrored = true)
    val OpenWith = LunoIcon("open_with")
    val PushPin = LunoIcon("push_pin")
    val RadioButtonChecked = LunoIcon("radio_button_checked")
    val RadioButtonUnchecked = LunoIcon("radio_button_unchecked")
    val Redo = LunoIcon("redo", autoMirrored = true)
    val Refresh = LunoIcon("refresh")
    val Remove = LunoIcon("remove")
    val RestartAlt = LunoIcon("restart_alt")
    val Restore = LunoIcon("restore")
    val Save = LunoIcon("save")
    val SaveAlt = LunoIcon("save_alt")
    val Search = LunoIcon("search")
    val SearchOff = LunoIcon("search_off")
    val SelectAll = LunoIcon("select_all")
    val SettingsBackupRestore = LunoIcon("settings_backup_restore")
    val Share = LunoIcon("share")
    val Shortcut = LunoIcon("shortcut", autoMirrored = true)
    val SortByAlpha = LunoIcon("sort_by_alpha")
    val Undo = LunoIcon("undo", autoMirrored = true)
    val Upload = LunoIcon("upload")
    val VerticalAlignBottom = LunoIcon("vertical_align_bottom")
    val VerticalAlignTop = LunoIcon("vertical_align_top")
    val Visibility = LunoIcon("visibility")
    val VisibilityOff = LunoIcon("visibility_off")
    val Warning = LunoIcon("warning")

    // ---- 媒体 ----
    val FastForward = LunoIcon("fast_forward", autoMirrored = true)
    val Movie = LunoIcon("movie")
    val MusicNote = LunoIcon("music_note")
    val Pause = LunoIcon("pause")
    val PhotoLibrary = LunoIcon("photo_library")
    val PlayArrow = LunoIcon("play_arrow")
    val PlaylistAdd = LunoIcon("playlist_add", autoMirrored = true)
    val SkipNext = LunoIcon("skip_next", autoMirrored = true)
    val SkipPrevious = LunoIcon("skip_previous", autoMirrored = true)
    val StopCircle = LunoIcon("stop_circle")
    val VolumeOff = LunoIcon("volume_off", autoMirrored = true)
    val VolumeUp = LunoIcon("volume_up", autoMirrored = true)

    // ---- 通信 / 网络 ----
    val Call = LunoIcon("call")
    val Mail = LunoIcon("mail")
    val Message = LunoIcon("message", autoMirrored = true)
    val Mic = LunoIcon("mic")
    val Notifications = LunoIcon("notifications")
    val NotificationsActive = LunoIcon("notifications_active")
    val NotificationsOff = LunoIcon("notifications_off")
    val Public = LunoIcon("public")
    val SignalCellularAlt = LunoIcon("signal_cellular_alt")
    val Web = LunoIcon("web")
    val Wifi = LunoIcon("wifi")
    val WifiTethering = LunoIcon("wifi_tethering")

    // ---- 设备 ----
    val Crop = LunoIcon("crop")
    val Crop32 = LunoIcon("crop_32")
    val CropFree = LunoIcon("crop_free")
    val CropSquare = LunoIcon("crop_square")
    val DateRange = LunoIcon("date_range")
    val FlashlightOn = LunoIcon("flashlight_on")
    val LocationOn = LunoIcon("location_on")
    val PowerSettingsNew = LunoIcon("power_settings_new")
    val Splitscreen = LunoIcon("splitscreen", autoMirrored = true)
    val Smartphone = LunoIcon("smartphone")
    val Vibration = LunoIcon("vibration")
    val ViewCarousel = LunoIcon("view_carousel")
    val Wallpaper = LunoIcon("wallpaper")

    /** 全部语义图标（门禁用：每个包必须能解析每一个）。 */
    val all: List<LunoIcon> = buildList {
        addAll(
            listOf(
                AcUnit, Accessibility, Add, AddChart, AddTask, Adjust, AirplanemodeActive, Alarm, AllInclusive,
                Android, AppShortcut, Apps, Assistant, AutoAwesome, AutoFixOff, BatteryChargingFull, BatteryFull,
                Block, Bluetooth, BlurOn, Brightness6, BrightnessAuto, Brush, BugReport, Build, Camera, Category,
                CenterFocusStrong, ChangeHistory, CleaningServices, CloudOff, Code, CreditCard, DarkMode, Dashboard, Description, DocumentScanner, DragHandle,
                Gesture, GridOn, GridView, Highlight, HorizontalRule, Image, Info, Keyboard, Lightbulb, Palette,
                Person, QrCode, Rectangle, Repeat, ScreenLockPortrait, ScreenRotation, Screenshot, Settings, Shield,
                Shuffle, Speed, Star, StarBorder, Straighten, Swipe, Terminal, TextFields, Timer, Today, TouchApp,
                Tune, VerifiedUser, Widgets, Window,
                DataObject, FormatBold, FormatItalic, FormatQuote, FormatStrikethrough,
                AccountBalance, AccountBalanceWallet, AttachMoney, CurrencyExchange, DirectionsBus, LocalAtm,
                LocalHospital, Payments, ReceiptLong, Redeem, RequestQuote, Restaurant, Savings, School,
                ShoppingBag, SportsEsports,
                ArrowBack, ArrowDownward, ArrowForward, ArrowOutward, ArrowUpward, ChevronRight, CompareArrows, ExpandLess,
                ExpandMore, Home, SwapHoriz,
                Check, CheckCircle, Checklist, Close, ClearAll, ContentCopy, ContentPaste, Delete, DoNotDisturbOn, Edit,
                FavoriteBorder, FileDownload, FileOpen, Filter9Plus, FitScreen, FlipToFront, FormatColorFill,
                FormatListBulleted, History, Layers, LayersClear, LibraryBooks, Link, List, Lock, LockOpen, Menu, Menu, MoreHoriz,
                MoreVert, OpenInFull, OpenInNew, OpenWith, PushPin, RadioButtonChecked, RadioButtonUnchecked, Redo,
                Refresh, Remove, RestartAlt, Restore, Save, SaveAlt, Search, SearchOff, SelectAll, SettingsBackupRestore,
                Share, Shortcut, SortByAlpha, Undo, Upload, VerticalAlignBottom, VerticalAlignTop, Visibility,
                VisibilityOff, Warning,
                FastForward, Movie, MusicNote, Pause, PhotoLibrary, PlayArrow, PlaylistAdd, SkipNext, SkipPrevious,
                StopCircle, VolumeOff, VolumeUp,
                Call, Mail, Message, Mic, Notifications, NotificationsActive, NotificationsOff, Public,
                SignalCellularAlt, Web, Wifi, WifiTethering,
                Crop, Crop32, CropFree, CropSquare, DateRange, FlashlightOn, LocationOn, PowerSettingsNew, Splitscreen,
                Smartphone, Vibration, ViewCarousel, Wallpaper,
            ),
        )
    }

    /**
     * 契约层的图标引用：动作 / 页面 / 功能卡只存 `LunoIcons.id`，UI 侧用这里解析回 [LunoIcon]。
     *
     * 未登记 / 拼错的 id 返回 null（调用方回退自己的默认图标），不抛异常——
     * 图标是展示信息，不该让一次动作执行或页面渲染崩掉。
     */
    private val byIdMap: Map<String, LunoIcon> by lazy { all.associateBy { it.id } }

    fun byId(id: String?): LunoIcon? = id?.let { byIdMap[it] }

    /**
     * Luno 单色标记（与 launcher 前景同路径）。
     *
     * 识别提示的默认图标在通知里用 `ic_notification_luno` drawable；Compose 侧（图标选择器
     * 的「默认」项、行内预览）需要同一个形状，这里用同一份 pathData 建 `ImageVector`。
     * 这是品牌 logo，**不归图标包管**。
     */
    val Mark: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "LunoMark",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 108f,
                viewportHeight = 108f,
            )
            .apply {
                addGroup(
                    name = "mark",
                    scaleX = 2.4f,
                    scaleY = 2.4f,
                    translationX = 25.2f,
                    translationY = 25.2f,
                )
                addPath(
                    pathData = PathParser().parsePathString(PATH_DATA).toNodes(),
                    fill = SolidColor(Color.Black),
                )
                clearGroup()
            }
            .build()
    }

    /**
     * 细线极简版标记（桌面图标变体用）：圆角「L」+ 右上圆点，只描边不填充。
     * 与 [Mark] 同属品牌 logo，不进图标包。
     */
    val MarkThin: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "LunoMarkThin",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
            .apply {
                addPath(
                    pathData = PathParser().parsePathString("M 7 5 L 7 19 L 17 19").toNodes(),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
                addPath(
                    pathData = PathParser()
                        .parsePathString("M 16.5 7 m -1.5 0 a 1.5 1.5 0 1 0 3 0 a 1.5 1.5 0 1 0 -3 0")
                        .toNodes(),
                    fill = SolidColor(Color.Black),
                )
            }
            .build()
    }

    private const val PATH_DATA = "M 4.59 6.89 c 0.7 -0.71, 1.4 -1.35, 1.71 -1.22 " +
        "c 0.5 0.2, 0 1.03, -0.3 1.52 c -0.25 0.42, -2.86 3.89, -2.86 6.31 " +
        "c 0 1.28, 0.48 2.34, 1.34 2.98 c 0.75 0.56, 1.74 0.73, 2.64 0.46 " +
        "c 1.07 -0.31, 1.95 -1.4, 3.06 -2.77 c 1.21 -1.49, 2.83 -3.44, 4.08 -3.44 " +
        "c 1.63 0, 1.65 1.01, 1.76 1.79 c -3.78 0.64, -5.38 3.67, -5.38 5.37 " +
        "c 0 1.7, 1.44 3.09, 3.21 3.09 c 1.63 0, 4.29 -1.33, 4.69 -6.1 " +
        "L 21 14.88 v -2.5 h -2.47 c -0.15 -1.65, -1.09 -4.2, -4.03 -4.2 " +
        "c -2.25 0, -4.18 1.91, -4.94 2.84 c -0.58 0.73, -2.06 2.48, -2.29 2.72 " +
        "c -0.25 0.3, -0.68 0.84, -1.11 0.84 c -0.45 0, -0.72 -0.83, -0.36 -1.92 " +
        "c 0.35 -1.09, 1.4 -2.86, 1.85 -3.52 c 0.78 -1.14, 1.3 -1.92, 1.3 -3.28 " +
        "C 8.95 3.69, 7.31 3, 6.44 3 C 5.12 3, 3.97 4, 3.72 4.25 " +
        "c -0.36 0.36, -0.66 0.66, -0.88 0.93 l 1.75 1.71 Z " +
        "M 13.88 18.55 c -0.31 0, -0.74 -0.26, -0.74 -0.72 c 0 -0.6, 0.73 -2.2, 2.87 -2.76 " +
        "c -0.3 2.69, -1.43 3.48, -2.13 3.48 Z"
}
