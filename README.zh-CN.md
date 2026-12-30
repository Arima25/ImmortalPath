[English](README.md) | **简体中文**

# Cultivation: Immortal Path（修仙：不朽之路）

一个以东方修仙为主题的 Minecraft 模组：从凡人武者起步，踏上长生之路。

## 环境要求

| 项目 | 版本 |
| --- | --- |
| Minecraft（Java 版） | 1.21.1 |
| NeoForge | 21.1.269（本模组构建所用版本） |
| Java（仅构建 jar 时需要） | JDK 21 |

**必须安装 [Epic Fight（史诗战斗）](https://modrinth.com/mod/epic-fight)：** 适用于 NeoForge 1.21.1 的 21.18.0
或更高版本。本模组武器的招式风格和宗门弟子的剑术动作都由它提供。除此之外不需要其他模组。缺少它时，游戏将无法加载本模组。

## 获取 jar 文件

目前还没有可直接下载的版本，需要从本仓库自行构建。请先安装 [Git](https://git-scm.com/downloads) 和
[JDK 21](https://adoptium.net/temurin/releases/?version=21)。首次构建会下载 Minecraft、NeoForge 和 Epic Fight，
需要联网，耗时较长。

Windows（PowerShell）：

```powershell
git clone https://github.com/Arima25/ImmortalPath.git
cd ImmortalPath
.\gradlew.bat build
```

macOS 和 Linux：

```bash
git clone https://github.com/Arima25/ImmortalPath.git
cd ImmortalPath
./gradlew build
```

构建出的模组文件是 `build/libs/immortalpath-0.1.0.jar`。

## 安装

1. 从 [neoforged.net](https://neoforged.net/) 下载 NeoForge 21.1.269 安装器，运行后选择 **Install client**（安装客户端）。
2. 打开 Minecraft 启动器，选择 NeoForge 配置，启动一次游戏后关闭。
3. 打开游戏目录。Windows 按 `Win + R`，输入 `%appdata%\.minecraft`；macOS 为
   `~/Library/Application Support/minecraft`；Linux 为 `~/.minecraft`。
4. 将 `immortalpath-0.1.0.jar` 和 [Epic Fight](https://modrinth.com/mod/epic-fight/versions) 的 jar 文件
   （`epic-fight-21.18.0-mc1.21.1-neoforge.jar` 或更新版本）放入 `mods` 文件夹（没有则新建）。
5. 再次启动 NeoForge 配置。在 **Mods**（模组）列表中应能看到 **Cultivation: Immortal Path**。

如果使用 CurseForge、Prism Launcher 或其他启动器，请新建一个 1.21.1 的 NeoForge 实例，并将两个 jar 文件放入该实例的
`mods` 文件夹。

如果要在重要的存档中使用本模组，请先备份存档。

## 独立服务器

用同一个安装器安装 NeoForge 21.1.269 服务端（**Install server**），并将两个 jar 文件放入服务端的 `mods`
文件夹。每位玩家的客户端也需要安装这两个文件。多人游戏尚未经过测试。

## 基本操作

- **I**：角色界面（属性、功法和按键设置）
- **X**：翻滚
- **鼠标右键**：招架

游戏内文字支持简体中文：在游戏的“选项 → 语言”中选择“简体中文（中国大陆）”。
