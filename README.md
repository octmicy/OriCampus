# 原点助手 OriCampus

新余学院校园服务安卓客户端（**非官方、开源**）。原生 Kotlin + Jetpack Compose，数据直连学校各系统，可选匿名统计服务独立部署，凭证本机加密存储。

## 功能

- **首页**：问候与学期信息、今日课程速览、天气、图书馆借阅到期提醒、可配置快捷入口、每日摘录
- **课表**：一屏式周课表（7 列 × 12 节自适应任意分辨率）、跟手翻页切周、学期切换、点击课程卡片查看详情（教师 / 教室 / 时间区间 / 周次 / 学分）
- **学期课表**：整学期全部课程的网格总表，同一时段多门课堆叠显示
- **自定义课程**：课表上没有的课（社团 / 讲座 / 自习）手动添加，支持按节次或按具体时间、单双周重复
- **成绩**：学年 + 学期两级切换、总学分 / 绩点汇总卡片、彩色分数徽标、**平均学分绩计算**（按学年合并、可勾选科目，弹出小页面默认全选 / 创新创业默认排除 / 跨学期重复课程严格取第一学期）
- **应用**：校园门户应用聚合，带 ticket 免密跳转，应用内直达图书馆电子证；含**成绩查询**与综测计算原生入口；**长按拖拽排序**、右上角可隐藏应用（顺序与显隐本地保存），图标深浅色自适应
- **综测计算**：按《学生综合素质测评办法》计算综合测评总分，结果页展示详细计算公式与带入分数，数据本机保存（德育 / 智育 / 体育 / 美育 / 劳动逐模块拆解）
- **今天吃什么**：吃饭选择困难症的专属模块（正在制作中 🍚）
- **请假**：内嵌学工系统，直达请假申请 / 记录
- **课程小组件**：2×2 / 2×3 / 3×3 / 3×4 / 4×4 五种预设规格，可翻看任意日期，自由拖拽缩放；**已下课的课程自动消失**，剩余课程即时补位（到点自动刷新，无需打开 App）
- **电子证小组件**：1×1 桌面小图标，点击一键直达图书馆电子证
- **深色模式**：跟随系统，也可在「我的」→「深色模式」手动选择浅色 / 深色（应用内选择优先于系统夜间模式），小组件与状态栏同步跟随；支持 zip 主题包整体换肤
- **导出课表**：周课表一键导出为图片，分享或存相册，配色随主题包
- **我的**：学籍卡、自定义头像、赞助与反馈

## 下载

到 [Releases](https://github.com/octmicy/OriCampus/releases) 页面下载最新的 APK 安装（需 Android 8.0+）。

## 构建

校园地图使用高德 Android SDK。将与包名及签名证书匹配的 Android Key 写入本机 `local.properties` 的 `AMAP_ANDROID_KEY` 项，开启地图和搜索服务。未配置时可通过高德客户端或网页搜索。SDK 原生库支持 arm64-v8a 和 armeabi-v7a。请在高德控制台绑定应用签名，构建后的 Android 客户端会包含该 Key。

首次打开地图需选择是否同意高德隐私说明，可在「地图隐私」中撤回。校内地标来自高德底图标注，周边查询会包含校外结果。收藏点保存在设备上，可再次点星形按钮删除。用户主动点定位才会请求位置权限。

使用 Android Studio 打开本项目。在未跟踪的 local.properties 中配置 PORTAL_KEY 后才能使用校园登录。未配置时仍可编译，登录会提示缺少配置。匿名统计需要 TEL_BASE_URL 和 TEL_KEY，用户同意后才启用。QQ_GROUP 和 AFDIAN_URL 可选，留空会隐藏相应入口。不要提交本地配置和签名文件。

命令行（需 JDK 17 + Android SDK 34）：

```bash
./gradlew :app:assembleDebug      # 产物 app/build/outputs/apk/debug/
./gradlew :app:assembleRelease    # 需要 release 签名，见下
```

依赖仓库已配置阿里云镜像优先（见 `settings.gradle.kts`）。

### Release 签名（可选）

项目根目录放置 `keystore.properties`（已被 .gitignore 排除，不会入库）：

```properties
storeFile=xyc-release.jks
storePassword=你的密码
keyAlias=你的别名
keyPassword=你的密码
```

缺少该文件时 release 构建不签名，debug 构建不受影响。

## 问题反馈

- 到 [Issues](https://github.com/octmicy/OriCampus/issues) 提交（有现成模板，照着填即可）

## 免责声明

本项目为课程学习与技术交流用途，与学校官方无关；接口协议来自对公开前端页面的分析；请仅使用本人账号登录，勿作商业用途。使用本项目产生的一切后果由使用者自行承担。

## 网页与分享

应用内网页默认使用原生滚动。页面无法上下滑动时，在右上角菜单选择「切换兼容滚动」。电子证可以从同一菜单重新打开。

「我的」中可以复制推荐文案或调用系统分享。每 50 次启动并进入主界面提醒一次，可选择不再提醒。

## 主题格式

「我的 → 主题外观」可通过色盘和亮度条选择主色，点击「应用主色」后改变首页、导航和按钮。导入新主题包会清除自选色。清除自选色可保留包内图标。

App 支持导入 zip 主题包（「我的」→「主题外观」→「导入主题包」），可替换全局配色、底部导航图标、登录页形象、默认头像。

zip 包结构：

```
我的主题.zip
├── theme.json          # 必需，主题描述
├── nav_schedule.png    # 图标文件（可选，png/jpg/webp）
├── nav_grades.png
├── ...
└── login_logo.png
```

`theme.json` 示例（version 必须为 1；colors/icons 都可以只写要覆盖的项）：

```json
{
  "name": "我的主题",
  "author": "你的名字",
  "version": 1,
  "colors": {
    "primary": "#1E5AA8",
    "onPrimary": "#FFFFFF",
    "primaryContainer": "#D6E3FF",
    "onPrimaryContainer": "#0F3866",
    "secondaryContainer": "#D6E3FF",
    "onSecondaryContainer": "#0F3866",
    "background": "#FFFFFF",
    "widgetBg": "#E8F1FF",
    "widgetCard": "#FFFFFF",
    "widgetText": "#22304D",
    "widgetPrimary": "#1D3F8C",
    "widgetSecondary": "#6B7B99",
    "widgetCustom": "#8A6D05"
  },
  "icons": {
    "nav_schedule": "nav_schedule.png",
    "nav_grades": "nav_grades.png",
    "nav_apps": "nav_apps.png",
    "nav_leave": "nav_leave.png",
    "nav_profile": "nav_profile.png",
    "login_logo": "login_logo.png",
    "avatar_default": "avatar_default.png"
  }
}
```

说明：

- `colors.primary` 等作用于全局界面（按钮、选中态、上下栏强调色）；`widget*` 系列作用于课程小组件
- `icons` 的 key 固定为：`nav_home` / `nav_schedule` / `nav_grades` / `nav_apps` / `nav_leave` / `nav_profile`（底部导航）、`login_logo`（登录页与引导页主视觉）、`avatar_default`（默认头像）
- 单文件不超过 6MB，建议图标用 256×256 png
- 「恢复默认主题」随时可回退
