package hunoia.luno.ui.home

import hunoia.luno.config.model.HomeTab

/** 落盘的主页枚举 ↔ 主页外壳的一级 tab。 */
fun HomeTab.toMainTab(): MainTab = when (this) {
    HomeTab.Home -> MainTab.Home
    HomeTab.Habits -> MainTab.Habits
    HomeTab.Todos -> MainTab.Todos
    HomeTab.Records -> MainTab.Records
    HomeTab.ActionLibrary -> MainTab.ActionLibrary
    HomeTab.Settings -> MainTab.Settings
}

fun MainTab.toHomeTab(): HomeTab = when (this) {
    MainTab.Home -> HomeTab.Home
    MainTab.Habits -> HomeTab.Habits
    MainTab.Todos -> HomeTab.Todos
    MainTab.Records -> HomeTab.Records
    MainTab.ActionLibrary -> HomeTab.ActionLibrary
    MainTab.Settings -> HomeTab.Settings
}
