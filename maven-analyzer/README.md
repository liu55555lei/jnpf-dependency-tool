# Maven Dependency Analyzer

Maven 依赖分析工具 - 用于分析 Maven 项目目录结构并生成依赖关系数据文件。

## 构建

```bash
cd maven-analyzer
mvn clean package -DskipTests
```

## 使用方法

### 基本用法

```bash
java -jar target/maven-analyzer-1.0.0-jar-with-dependencies.jar -d /path/to/project
```

### 完整参数

```bash
java -jar target/maven-analyzer-1.0.0-jar-with-dependencies.jar \
  -d /path/to/project \           # 必需：要扫描的项目根目录
  -o dependency-data.js \         # 可选：输出文件路径（默认：dependency-data.js）
  -t module1,module2 \            # 可选：指定要分析的目标模块
  -e target,.git \                # 可选：排除的目录模式
  -v                              # 可选：详细输出
```

### 参数说明

| 参数 | 说明 | 默认值 |
|------|------|--------|
| `-d, --directory` | 要扫描的 Maven 项目根目录 | 必需 |
| `-o, --output` | 输出文件路径 | dependency-data.js |
| `-t, --targets` | 逗号分隔的目标模块列表 | 自动检测 |
| `-e, --exclude` | 逗号分隔的排除目录模式 | 无 |
| `-v, --verbose` | 详细输出模式 | false |

## 输出文件

工具生成 `dependency-data.js` 文件，包含：

1. **ROOT_DIRECTORIES** - 根目录列表
2. **MODULE_DATA** - 所有模块的依赖关系数据
3. **TARGET_MODULES** - 可分析的启动模块列表

## 使用示例

### 分析当前项目

```bash
cd /Users/leiliuf/cc-workspace/ALL-dependency
java -jar maven-analyzer/target/maven-analyzer-1.0.0-jar-with-dependencies.jar -d . -o dependency-data.js
```

### 分析指定目录并排除某些文件夹

```bash
java -jar maven-analyzer.jar -d /path/to/project -e target,.git,docs -o output.js
```

### 指定目标模块

```bash
java -jar maven-analyzer.jar -d /path/to/project -t jnpf-admin,xxl-job-admin -o output.js
```

## 配合 HTML 页面使用

生成的 `dependency-data.js` 文件可以直接被 `jnpf-dependency-tree.html` 引用：

```html
<script src="dependency-data.js"></script>
```

用浏览器打开 `jnpf-dependency-tree.html` 即可查看依赖关系。

## 模块类型分类

工具根据 artifactId 后缀自动分类模块类型：

| 类型 | 后缀 | 颜色 |
|------|------|------|
| entity | entity, model, domain | 绿色 |
| controller | controller, web, rest | 黄色 |
| biz | biz, service, impl | 紫色 |
| common | common, util, core, api, client | 蓝色 |
| parent | parent, boot, starter, all | 灰色 |
| core | 其他 | 红色 |

## 注意事项

1. 工具会递归扫描所有子目录中的 `pom.xml` 文件
2. 自动排除 `target`, `.git`, `node_modules`, `.idea`, `.vscode` 目录
3. 依赖关系只包含项目内部模块，不包含外部第三方库
4. 如果多个模块有相同的 artifactId，只有第一个会被用于依赖解析

## 系统要求

- Java 17+
- Maven 3.6+
