package io.github.hrvergilyogurt.sinonexus.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.TempleBuddhist
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.ui.graphics.vector.ImageVector

data class PortalModule(
    val id: String,
    val shortLabel: String,
    val fullTitle: String,
    val subtitle: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val isPrimary: Boolean = false
)

object PortalModules {
    val primaryTabs = listOf(
        PortalModule(
            id = "overview",
            shortLabel = "总览",
            fullTitle = "全局观察总览",
            subtitle = "核心指标、政策时间轴与突发快讯",
            icon = Icons.Outlined.Dashboard,
            selectedIcon = Icons.Rounded.Dashboard,
            isPrimary = true
        ),
        PortalModule(
            id = "dossiers",
            shortLabel = "专报",
            fullTitle = "专题报告中心",
            subtitle = "深度穿透专报与多页签卷宗",
            icon = Icons.Outlined.LibraryBooks,
            selectedIcon = Icons.Rounded.LibraryBooks,
            isPrimary = true
        ),
        PortalModule(
            id = "cases",
            shortLabel = "落马",
            fullTitle = "二十大落马全库与卷宗",
            subtitle = "中管干部与重点央企反腐追踪",
            icon = Icons.Outlined.Gavel,
            selectedIcon = Icons.Rounded.Gavel,
            isPrimary = true
        ),
        PortalModule(
            id = "network",
            shortLabel = "关系网",
            fullTitle = "五环同心辐射关系网",
            subtitle = "政商节点交互图谱与联动视图",
            icon = Icons.Outlined.Hub,
            selectedIcon = Icons.Rounded.Hub,
            isPrimary = true
        )
    )

    val secondaryModules = listOf(
        PortalModule(
            id = "congress21",
            shortLabel = "二十一大",
            fullTitle = "二十一大观察专区",
            subtitle = "高层人事梯队与关键席位推演",
            icon = Icons.Outlined.HowToVote
        ),
        PortalModule(
            id = "factions",
            shortLabel = "派系",
            fullTitle = "中共政治派系观察",
            subtitle = "主要板块与履历渊源对照",
            icon = Icons.Outlined.Explore
        ),
        PortalModule(
            id = "biznet",
            shortLabel = "政商网",
            fullTitle = "中国政商关系网专区",
            subtitle = "新质生产力、一级市场与政企交汇",
            icon = Icons.Outlined.Business
        ),
        PortalModule(
            id = "realestate",
            shortLabel = "房企化债",
            fullTitle = "出险房企与政商关联",
            subtitle = "万科、深铁、建万基金与城投化债",
            icon = Icons.Outlined.Apartment
        ),
        PortalModule(
            id = "oligarchs",
            shortLabel = "金融机构",
            fullTitle = "金融机构与政府基金",
            subtitle = "险资、AIC、国资引导基金与 AMC",
            icon = Icons.Outlined.AccountBalance
        ),
        PortalModule(
            id = "risk",
            shortLabel = "风险评估",
            fullTitle = "高官风险评估",
            subtitle = "量化观察模型与 L3 证据边界",
            icon = Icons.Outlined.Radar
        ),
        PortalModule(
            id = "princelings",
            shortLabel = "家族资本",
            fullTitle = "家族资本与代理人网络",
            subtitle = "隐性持股与关联资本穿透",
            icon = Icons.Outlined.Groups
        ),
        PortalModule(
            id = "religion",
            shortLabel = "宗教治理",
            fullTitle = "宗教治理：释永信案",
            subtitle = "专项案例与治理脉络观察",
            icon = Icons.Outlined.TempleBuddhist
        ),
        PortalModule(
            id = "cms",
            shortLabel = "数据测算",
            fullTitle = "数据录入与模型测算",
            subtitle = "本地录入工具与风险权重试算",
            icon = Icons.Outlined.Build
        )
    )

    val all: List<PortalModule> = primaryTabs + secondaryModules

    val moreIconOutlined: ImageVector = Icons.Outlined.GridView
    val moreIconFilled: ImageVector = Icons.Rounded.GridView

    fun isPrimary(pageId: String): Boolean = primaryTabs.any { it.id == pageId }
}
