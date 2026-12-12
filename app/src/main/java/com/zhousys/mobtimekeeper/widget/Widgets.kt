package com.zhousys.mobtimekeeper.widget

class OverviewWidget : StatsWidgetBase() {
    override val kind = WidgetKind.OVERVIEW
}

class FocusWidget : StatsWidgetBase() {
    override val kind = WidgetKind.FOCUS
}

class UsageWidget : StatsWidgetBase() {
    override val kind = WidgetKind.USAGE
}
