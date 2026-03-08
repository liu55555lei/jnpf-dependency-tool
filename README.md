# Maven Dependency Analyzer

> 一键分析 Maven 多模块项目依赖关系，生成可视化依赖树

[![Java](https://img.shields.io/badge/Java-17+-blue.svg)](https://adoptium.net/)
[![Maven](https://img.shields.io/badge/Maven-3.6+-red.svg)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

## 📖 项目简介

这是一个 Maven 多模块项目依赖分析工具集，包含：

1. **maven-analyzer** - Java 命令行工具，自动扫描 Maven 项目并生成依赖数据
2. **dependency-tree.html** - 交互式依赖关系可视化页面
3. **dependency-data.js** - 依赖关系数据文件

适用于分析大型 Maven 多模块项目的依赖结构。

## 🚀 快速开始

### 1. 构建分析工具

```bash
cd maven-analyzer
mvn clean package -DskipTests
```

构建完成后，可执行 JAR 位于：
```
maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar
```

### 2. 运行依赖分析

```bash
# 基本用法
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/your/maven-project \
  -o dependency-data.js

# 详细输出模式
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/your/maven-project \
  -o dependency-data.js \
  -v
```

### 3. 查看依赖关系

用浏览器打开 `dependency-tree.html`，即可看到可视化的依赖关系图。

## 📋 功能特性

### maven-analyzer 工具特性

- ✅ 自动扫描目录下所有 Maven 模块（pom.xml 文件）
- ✅ 解析模块间的依赖关系
- ✅ 识别项目根目录和层级结构
- ✅ 自动检测可执行的启动模块
- ✅ 生成 JavaScript 数据文件供 HTML 使用
- ✅ 支持排除特定目录（如 target, .git 等）
- ✅ 支持自定义目标模块列表

### HTML 可视化页面特性

- ✅ 下拉框选择不同启动模块
- ✅ 搜索框快速查找模块
- ✅ 树形结构展示依赖关系
- ✅ 点击展开/折叠子模块
- ✅ "只看直接依赖" 过滤视图
- ✅ 实时统计模块数量
- ✅ 深色主题 UI

## 🛠️ 命令行参数

| 参数 | 简写 | 说明 | 默认值 | 必需 |
|------|------|------|--------|------|
| `--directory` | `-d` | 要扫描的 Maven 项目根目录 | - | ✅ |
| `--output` | `-o` | 输出文件路径 | dependency-data.js | ❌ |
| `--targets` | `-t` | 逗号分隔的目标模块列表 | 自动检测 | ❌ |
| `--exclude` | `-e` | 逗号分隔的排除目录模式 | - | ❌ |
| `--verbose` | `-v` | 详细输出模式 | false | ❌ |
| `--help` | `-h` | 显示帮助信息 | - | ❌ |
| `--version` | `-V` | 显示版本信息 | - | ❌ |

## 📝 使用示例

### 示例 1：分析当前目录

```bash
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d . \
  -o dependency-data.js
```

### 示例 2：排除特定目录

```bash
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/maven-project \
  -e target,.git,docs \
  -o dependency-data.js
```

### 示例 3：指定目标模块

```bash
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/maven-project \
  -t myapp-admin,myapp-web,myapp-scheduler \
  -o dependency-data.js
```

### 示例 4：详细输出模式

```bash
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/maven-project \
  -v
```

## 📁 项目结构

```
.
├── maven-analyzer/           # Java 分析工具
│   ├── src/
│   │   └── main/
│   │       └── java/
│   │           └── com/jeesrc/tools/
│   │               └── maven-analyzer/
│   │                   └── MavenAnalyzer.java
│   ├── pom.xml
│   ├── README.md
│   └── target/
│       └── maven-analyzer-1.0.0-jar-with-dependencies.jar
├── dependency-tree.html      # 依赖关系可视化页面
├── dependency-graph.html     # 静态依赖关系图
├── dependency-data.js        # 依赖关系数据（由工具生成）
└── README.md                 # 本文件
```

## 🎨 模块类型说明

工具根据 artifactId 自动识别模块类型：

| 类型 | 识别后缀 | 说明 |
|------|----------|------|
| `parent` | parent, boot, starter, all | 父模块/聚合模块 |
| `entity` | entity, model, domain | 数据实体层 |
| `controller` | controller, web, rest | 控制器层 |
| `biz` | biz, service, impl | 业务逻辑层 |
| `common` | common, util, core, api, client | 公共模块 |
| `core` | 其他 | 核心模块（默认） |

## 🔍 输出数据格式

生成的 `dependency-data.js` 包含三个主要部分：

```javascript
// 1. 根目录列表
const ROOT_DIRECTORIES = [
    'myapp-java-boot',
    'myapp-common',
    'myapp-sso-server',
    // ...
];

// 2. 模块数据
const MODULE_DATA = [
    {
        artifactId: 'myapp-admin',
        path: 'myapp-java-boot/myapp-admin',
        type: 'core',
        level: 1,
        deps: ['myapp-file-controller', 'myapp-system-controller', ...],
        children: []
    },
    // ...
];

// 3. 目标模块列表（可分析的启动入口）
const TARGET_MODULES = [
    {
        id: 'myapp-admin',
        name: 'Myapp Admin',
        path: 'myapp-java-boot/myapp-admin',
        description: 'Auto-detected'
    },
    // ...
];
```

## 🖥️ HTML 页面使用说明

### dependency-tree.html

1. 用浏览器打开文件
2. 从顶部下拉框选择要分析的启动模块
3. 在搜索框输入模块名称进行搜索
4. 点击模块行展开/折叠子模块
5. 点击"只看直接依赖"过滤视图

### 功能按钮

| 按钮 | 功能 |
|------|------|
| 分析依赖 | 分析搜索框中的模块 |
| 全部展开 | 展开所有模块节点 |
| 全部折叠 | 折叠所有模块节点 |
| 只看直接依赖 | 仅显示目标模块的直接依赖 |
| 显示全部 | 显示所有模块 |
| 重置目标 | 重置为默认目标模块 |

## 📊 统计信息

页面顶部显示实时统计：

- **总模块数** - 当前视图中的模块总数
- **直接依赖** - 目标模块的直接依赖数量
- **传递依赖** - 间接依赖的模块数量
- **无依赖** - 没有依赖关系的模块数量

## 🔧 系统要求

| 组件 | 版本要求 |
|------|----------|
| Java | 17+ |
| Maven | 3.6+ |
| 浏览器 | 现代浏览器（Chrome/Firefox/Edge/Safari） |

## 📦 构建说明

### 前提条件

- 安装 JDK 17 或更高版本
- 安装 Maven 3.6 或更高版本

### 构建命令

```bash
# 进入工具目录
cd maven-analyzer

# 清理并构建
mvn clean package -DskipTests

# 验证构建
ls -la target/*.jar
```

## 🤝 贡献

欢迎提交 Issue 和 Pull Request！

## 📄 许可证

MIT License

## 📞 支持

如有问题，请提交 Issue 或联系维护者。

---

**Made with ❤️ for Maven Community**
