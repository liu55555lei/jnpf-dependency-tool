package com.jeesrc.tools.maven_analyzer;

import picocli.CommandLine;
import picocli.CommandLine.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/**
 * Maven Dependency Analyzer
 *
 * Analyzes Maven project directory structure and generates dependency-data.js
 * for the JNPF dependency visualization tool.
 *
 * Usage: java -jar maven-analyzer.jar -d /path/to/project [-o output.js]
 */
@Command(name = "maven-analyzer", mixinStandardHelpOptions = true, version = "1.0.0",
         description = "Analyze Maven project dependencies and generate dependency-data.js")
public class MavenAnalyzer implements Callable<Integer> {

    @Option(names = {"-d", "--directory"}, description = "Root directory to scan for Maven projects", required = true)
    private String directory;

    @Option(names = {"-o", "--output"}, description = "Output file path (default: dependency-data.js)",
            defaultValue = "dependency-data.js")
    private String output;

    @Option(names = {"-t", "--targets"}, description = "Comma-separated list of target module artifactIds to analyze")
    private String targets;

    @Option(names = {"-e", "--exclude"}, description = "Comma-separated list of directory patterns to exclude")
    private String excludePatterns;

    @Option(names = {"-v", "--verbose"}, description = "Verbose output")
    private boolean verbose;

    // Module type classification
    private static final Set<String> ENTITY_SUFFIXES = Set.of("entity", "model", "domain");
    private static final Set<String> CONTROLLER_SUFFIXES = Set.of("controller", "web", "rest");
    private static final Set<String> BIZ_SUFFIXES = Set.of("biz", "service", "impl");
    private static final Set<String> COMMON_SUFFIXES = Set.of("common", "util", "core", "api", "client");
    private static final Set<String> PARENT_SUFFIXES = Set.of("parent", "boot", "starter", "all");

    // Store all modules by path for complete data
    private Map<String, ModuleInfo> modulesByPath = new HashMap<>();

    public static void main(String[] args) {
        int exitCode = new CommandLine(new MavenAnalyzer()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public Integer call() throws Exception {
        System.out.println("═══════════════════════════════════════════════════════════");
        System.out.println("       Maven Dependency Analyzer v1.0.0");
        System.out.println("═══════════════════════════════════════════════════════════");
        System.out.println();

        Path rootPath = Paths.get(directory).toAbsolutePath().normalize();

        if (!Files.exists(rootPath)) {
            System.err.println("Error: Directory does not exist: " + rootPath);
            return 1;
        }

        System.out.println("Scanning directory: " + rootPath);
        if (verbose) {
            System.out.println("Output file: " + output);
        }
        System.out.println();

        // Find all pom.xml files
        System.out.println("Step 1: Finding pom.xml files...");
        List<Path> pomFiles = findPomFiles(rootPath);
        System.out.println("  Found " + pomFiles.size() + " pom.xml files");

        // Parse all modules
        System.out.println("Step 2: Parsing Maven modules...");
        Map<String, ModuleInfo> modules = parseModules(pomFiles, rootPath);
        System.out.println("  Parsed " + modules.size() + " modules");

        // Build dependency graph
        System.out.println("Step 3: Building dependency graph...");
        buildDependencyGraph(modules);

        // Identify root directories from actual directory structure
        System.out.println("Step 4: Identifying root directories...");
        List<String> rootDirectories = identifyRootDirectoriesFromStructure(pomFiles, rootPath);
        System.out.println("  Found " + rootDirectories.size() + " root directories");

        // Build module hierarchy
        System.out.println("Step 5: Building module hierarchy...");
        buildModuleHierarchy(modules);

        // Identify target modules
        System.out.println("Step 6: Identifying target modules...");
        List<TargetModule> targetModules = identifyTargetModules(modules);
        System.out.println("  Found " + targetModules.size() + " target modules");

        // Generate output
        System.out.println("Step 7: Generating dependency-data.js...");
        generateOutput(modules, rootDirectories, targetModules, rootPath);

        System.out.println();
        System.out.println("═══════════════════════════════════════════════════════════");
        System.out.println("  ✓ Complete! Output written to: " + output);
        System.out.println("═══════════════════════════════════════════════════════════");

        return 0;
    }

    private List<Path> findPomFiles(Path rootPath) throws IOException {
        List<Path> pomFiles = new ArrayList<>();

        List<PathMatcher> excludeMatchers = new ArrayList<>();
        if (excludePatterns != null && !excludePatterns.isEmpty()) {
            for (String pattern : excludePatterns.split(",")) {
                String trimmed = pattern.trim();
                if (!trimmed.isEmpty()) {
                    excludeMatchers.add(FileSystems.getDefault().getPathMatcher(
                        "glob:**/" + trimmed + "/**"));
                }
            }
        }

        Files.walkFileTree(rootPath, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                String fileName = file.getFileName().toString();

                // Check if this is a pom.xml
                if ("pom.xml".equals(fileName)) {
                    // Check exclusions
                    boolean excluded = false;
                    for (PathMatcher matcher : excludeMatchers) {
                        if (matcher.matches(file)) {
                            excluded = true;
                            break;
                        }
                    }

                    // Also exclude common non-project directories
                    String pathStr = file.toString().toLowerCase();
                    if (pathStr.contains("/target/") ||
                        pathStr.contains("/.git/") ||
                        pathStr.contains("/node_modules/") ||
                        pathStr.contains("/.idea/") ||
                        pathStr.contains("/.vscode/")) {
                        excluded = true;
                    }

                    if (!excluded) {
                        pomFiles.add(file);
                        if (verbose) {
                            System.out.println("  Found: " + rootPath.relativize(file.getParent()));
                        }
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });

        return pomFiles;
    }

    private Map<String, ModuleInfo> parseModules(List<Path> pomFiles, Path rootPath) {
        // Use path as key instead of artifactId to handle duplicates
        Map<String, ModuleInfo> modulesByPath = new LinkedHashMap<>();

        for (Path pomPath : pomFiles) {
            try {
                ModuleInfo module = parsePom(pomPath, rootPath);
                if (module != null) {
                    modulesByPath.put(module.path, module);
                }
            } catch (Exception e) {
                System.err.println("  Warning: Failed to parse " + pomPath + ": " + e.getMessage());
                if (verbose) {
                    e.printStackTrace();
                }
            }
        }

        // Store in context for later use
        this.modulesByPath = modulesByPath;

        // Also create a map by artifactId for dependency resolution (first occurrence wins)
        Map<String, ModuleInfo> modulesById = new LinkedHashMap<>();
        for (ModuleInfo module : modulesByPath.values()) {
            if (!modulesById.containsKey(module.artifactId)) {
                modulesById.put(module.artifactId, module);
            }
        }

        return modulesById;
    }

    private ModuleInfo parsePom(Path pomPath, Path rootPath) throws Exception {
        String content = Files.readString(pomPath);

        ModuleInfo module = new ModuleInfo();
        module.path = rootPath.relativize(pomPath.getParent()).toString();
        module.pomPath = pomPath.getParent().toString();

        // Parse artifactId - get the project's own artifactId, not parent's
        module.artifactId = extractOwnArtifactId(content);
        if (module.artifactId == null || module.artifactId.isEmpty()) {
            return null;
        }

        // Parse groupId (optional, for classification)
        module.groupId = extractXmlTag(content, "groupId");

        // Parse version
        module.version = extractXmlTag(content, "version");

        // Parse parent
        String parentBlock = extractXmlBlock(content, "<parent>", "</parent>");
        if (parentBlock != null) {
            module.parentArtifactId = extractXmlTag(parentBlock, "artifactId");
        }

        // Determine module type based on directory structure and artifactId
        module.type = determineModuleType(module);

        // Parse dependencies
        module.deps = parseDependencies(content);

        return module;
    }

    /**
     * Extract the project's own artifactId, not the parent's artifactId.
     * The own artifactId is the first one that appears AFTER any </parent> tag
     * or the first one if there's no parent.
     */
    private String extractOwnArtifactId(String content) {
        // Find parent block end position
        int parentEnd = content.indexOf("</parent>");
        int searchStart = parentEnd > 0 ? parentEnd : 0;

        // Find artifactId after parent block
        String openTag = "<artifactId>";
        String closeTag = "</artifactId>";

        int start = content.indexOf(openTag, searchStart);
        if (start == -1) {
            // No artifactId after parent, try from beginning (no parent block)
            start = content.indexOf(openTag);
            if (start == -1) return null;
        }

        int end = content.indexOf(closeTag, start);
        if (end == -1) return null;

        return content.substring(start + openTag.length(), end).trim();
    }

    private String determineModuleType(ModuleInfo module) {
        String artifactId = module.artifactId.toLowerCase();
        String path = module.path.toLowerCase();

        // Check path depth - if it's a single directory, likely a parent or root
        int pathDepth = module.path.split("/").length;

        // Check if this is a root-level directory (parent pom)
        if (pathDepth == 1) {
            return "parent";
        }

        // Check if path contains only the artifact (meaning it's a root module)
        if (path.endsWith(module.artifactId.toLowerCase().replace("-", "").replace("_", "")) ||
            module.artifactId.toLowerCase().replace("-", "").replace("_", "").contains(path.replace("/", ""))) {
            // Check if it has children (subdirectories with pom.xml)
            return "parent";
        }

        // Check for specific types based on artifactId suffix
        if (ENTITY_SUFFIXES.stream().anyMatch(artifactId::endsWith)) {
            return "entity";
        }
        if (CONTROLLER_SUFFIXES.stream().anyMatch(artifactId::endsWith)) {
            return "controller";
        }
        if (BIZ_SUFFIXES.stream().anyMatch(artifactId::endsWith)) {
            return "biz";
        }
        if (COMMON_SUFFIXES.stream().anyMatch(artifactId::endsWith)) {
            return "common";
        }
        if (PARENT_SUFFIXES.stream().anyMatch(artifactId::endsWith)) {
            return "parent";
        }

        // Default to core for main application modules
        return "core";
    }

    private String extractXmlTag(String content, String tagName) {
        String openTag = "<" + tagName + ">";
        String closeTag = "</" + tagName + ">";

        int start = content.indexOf(openTag);
        if (start == -1) return null;

        int end = content.indexOf(closeTag, start);
        if (end == -1) return null;

        return content.substring(start + openTag.length(), end).trim();
    }

    private String extractXmlBlock(String content, String startTag, String endTag) {
        int start = content.indexOf(startTag);
        if (start == -1) return null;

        int end = content.indexOf(endTag, start);
        if (end == -1) return null;

        return content.substring(start, end + endTag.length());
    }

    private List<String> parseDependencies(String pomContent) {
        List<String> deps = new ArrayList<>();

        // Find all dependency blocks
        int searchStart = 0;
        while (true) {
            int depStart = pomContent.indexOf("<dependency>", searchStart);
            if (depStart == -1) break;

            int depEnd = pomContent.indexOf("</dependency>", depStart);
            if (depEnd == -1) break;

            String depBlock = pomContent.substring(depStart, depEnd + 13);
            String artifactId = extractXmlTag(depBlock, "artifactId");

            if (artifactId != null && !artifactId.isEmpty()) {
                deps.add(artifactId);
            }

            searchStart = depEnd + 1;
        }

        return deps;
    }

    private void buildDependencyGraph(Map<String, ModuleInfo> modules) {
        // Use modulesByPath for complete dependency resolution
        for (ModuleInfo module : modulesByPath.values()) {
            List<String> resolvedDeps = new ArrayList<>();

            for (String dep : module.deps) {
                // Only include dependencies that are in our module map
                if (modules.containsKey(dep)) {
                    resolvedDeps.add(dep);
                }
            }

            module.resolvedDeps = resolvedDeps;
        }
    }

    private List<String> identifyRootDirectoriesFromStructure(List<Path> pomFiles, Path rootPath) {
        Set<String> roots = new LinkedHashSet<>();
        Set<String> rootPaths = new HashSet<>();

        // Collect all first-level directories that contain pom.xml
        for (Path pomPath : pomFiles) {
            Path parent = pomPath.getParent();
            Path relativePath = rootPath.relativize(parent);

            // Get the first directory component
            String firstDir = relativePath.getName(0).toString();

            // Skip the analyzer tool itself
            if ("maven-analyzer".equals(firstDir)) {
                continue;
            }

            // Check if this is a root directory (depth = 1)
            if (relativePath.getNameCount() == 1) {
                if (!rootPaths.contains(firstDir)) {
                    rootPaths.add(firstDir);
                    roots.add(firstDir);
                    if (verbose) {
                        System.out.println("  Root directory: " + firstDir);
                    }
                }
            }
        }

        return new ArrayList<>(roots);
    }

    private void buildModuleHierarchy(Map<String, ModuleInfo> modules) {
        // Build parent-children relationships based on path structure
        Map<String, List<String>> pathToChildren = new HashMap<>();

        // Group modules by their parent directory
        Map<String, List<ModuleInfo>> modulesByParentPath = new HashMap<>();
        for (ModuleInfo module : modulesByPath.values()) {
            String[] parts = module.path.split("/");
            if (parts.length > 1) {
                // Get parent path
                String parentPath = String.join("/", Arrays.copyOf(parts, parts.length - 1));
                modulesByParentPath.computeIfAbsent(parentPath, k -> new ArrayList<>()).add(module);
            }
        }

        // Build children list based on path hierarchy
        for (Map.Entry<String, List<ModuleInfo>> entry : modulesByParentPath.entrySet()) {
            String parentPath = entry.getKey();
            List<ModuleInfo> children = entry.getValue();

            // Find if there's a module at the parent path
            ModuleInfo parentModule = modulesByPath.get(parentPath);

            if (parentModule != null) {
                for (ModuleInfo child : children) {
                    if (!pathToChildren.containsKey(parentPath)) {
                        pathToChildren.put(parentPath, new ArrayList<>());
                    }
                    if (!pathToChildren.get(parentPath).contains(child.artifactId)) {
                        pathToChildren.get(parentPath).add(child.artifactId);
                    }
                }
            }
        }

        // Assign children to each module based on path
        for (ModuleInfo module : modulesByPath.values()) {
            module.children = pathToChildren.getOrDefault(module.path, new ArrayList<>());
        }
    }

    private List<TargetModule> identifyTargetModules(Map<String, ModuleInfo> modules) {
        List<TargetModule> targetModulesList = new ArrayList<>();

        // If user specified targets, use those
        if (this.targets != null && !this.targets.isEmpty()) {
            for (String targetId : this.targets.split(",")) {
                String trimmed = targetId.trim();
                if (modules.containsKey(trimmed)) {
                    ModuleInfo module = modules.get(trimmed);
                    targetModulesList.add(new TargetModule(trimmed,
                        formatName(trimmed), module.path, "User specified"));
                }
            }
            return targetModulesList;
        }

        // Auto-detect target modules
        Set<String> added = new HashSet<>();

        for (ModuleInfo module : modules.values()) {
            String lowerId = module.artifactId.toLowerCase();

            // Skip common non-target patterns
            if (lowerId.contains("common") ||
                lowerId.contains("entity") ||
                lowerId.contains("biz") ||
                lowerId.contains("controller") ||
                lowerId.contains("api") ||
                lowerId.contains("core") ||
                lowerId.contains("parent") ||
                lowerId.contains("model") ||
                lowerId.contains("util")) {
                continue;
            }

            // Look for application modules
            boolean isTarget =
                lowerId.endsWith("admin") ||
                lowerId.endsWith("web") ||
                lowerId.endsWith("server") ||
                lowerId.endsWith("starter") ||
                lowerId.endsWith("bootstrap") ||
                lowerId.endsWith("application") ||
                lowerId.equals("xxl-job-admin") ||
                lowerId.contains("maxkey") && !lowerId.endsWith("webs");

            if (isTarget && !added.contains(module.artifactId)) {
                added.add(module.artifactId);
                targetModulesList.add(new TargetModule(
                    module.artifactId,
                    formatName(module.artifactId),
                    module.path,
                    "Auto-detected"
                ));
            }
        }

        // Sort by name for consistent output
        targetModulesList.sort(Comparator.comparing(t -> t.id));

        return targetModulesList;
    }

    private String formatName(String artifactId) {
        // Convert artifact-id to Artifact Id
        return Arrays.stream(artifactId.split("[-_]"))
            .map(s -> s.substring(0, 1).toUpperCase() + s.substring(1))
            .collect(Collectors.joining(" "));
    }

    private void generateOutput(Map<String, ModuleInfo> modules,
                               List<String> rootDirectories,
                               List<TargetModule> targetModules,
                               Path rootPath) throws IOException {

        StringBuilder sb = new StringBuilder();

        // Header
        sb.append("/**\n");
        sb.append(" * JNPF 依赖分析数据文件\n");
        sb.append(" * Generated by Maven Dependency Analyzer\n");
        sb.append(" * Source directory: ").append(rootPath).append("\n");
        sb.append(" * Generated at: ").append(new Date()).append("\n");
        sb.append(" *\n");
        sb.append(" * 使用说明：\n");
        sb.append(" * 1. 此文件包含所有 Java 工程的依赖关系数据\n");
        sb.append(" * 2. HTML 页面通过引用此文件获取数据\n");
        sb.append(" * 3. 更新依赖关系时只需修改此文件\n");
        sb.append(" */\n\n");

        // ROOT_DIRECTORIES
        sb.append("// 根目录列表\n");
        sb.append("const ROOT_DIRECTORIES = [\n");
        for (String root : rootDirectories) {
            sb.append("    '").append(root).append("',\n");
        }
        sb.append("];\n\n");

        // MODULE_DATA - use modulesByPath for complete data
        sb.append("// 模块数据 - 按目录结构组织\n");
        sb.append("const MODULE_DATA = [\n");

        // Group modules by root directory using modulesByPath
        Map<String, List<ModuleInfo>> byRoot = new LinkedHashMap<>();
        for (String root : rootDirectories) {
            List<ModuleInfo> rootModules = new ArrayList<>();
            for (ModuleInfo module : modulesByPath.values()) {
                if (module.path.equals(root) || module.path.startsWith(root + "/")) {
                    rootModules.add(module);
                }
            }
            if (!rootModules.isEmpty()) {
                byRoot.put(root, rootModules);
            }
        }

        boolean firstRoot = true;
        for (Map.Entry<String, List<ModuleInfo>> entry : byRoot.entrySet()) {
            if (!firstRoot) sb.append("\n");
            firstRoot = false;

            sb.append("    // ==================== ").append(entry.getKey()).append(" ====================\n");

            // Sort modules by path depth, then by artifactId
            List<ModuleInfo> sorted = entry.getValue().stream()
                .sorted(Comparator.comparingInt((ModuleInfo m) -> m.path.split("/").length)
                    .thenComparing(m -> m.artifactId))
                .collect(Collectors.toList());

            for (ModuleInfo module : sorted) {
                sb.append("    { artifactId: '").append(module.artifactId).append("', ");
                sb.append("path: '").append(module.path.replace("\\", "/")).append("', ");
                sb.append("type: '").append(module.type).append("', ");

                // Calculate level
                int level = module.path.split("/").length;
                sb.append("level: ").append(level).append(", ");

                // Dependencies
                sb.append("deps: [");
                if (!module.resolvedDeps.isEmpty()) {
                    sb.append("\n");
                    for (int i = 0; i < module.resolvedDeps.size(); i++) {
                        sb.append("        '").append(module.resolvedDeps.get(i)).append("'");
                        if (i < module.resolvedDeps.size() - 1) sb.append(",");
                        sb.append("\n");
                    }
                    sb.append("    ], ");
                } else {
                    sb.append("], ");
                }

                // Children
                sb.append("children: [");
                if (!module.children.isEmpty()) {
                    sb.append("\n");
                    for (int i = 0; i < module.children.size(); i++) {
                        sb.append("        '").append(module.children.get(i)).append("'");
                        if (i < module.children.size() - 1) sb.append(",");
                        sb.append("\n");
                    }
                    sb.append("    ]");
                } else {
                    sb.append("]");
                }

                sb.append(" },\n");
            }
        }

        sb.append("];\n\n");

        // TARGET_MODULES
        sb.append("// 可分析的目标模块列表 (启动入口)\n");
        sb.append("const TARGET_MODULES = [\n");
        for (TargetModule target : targetModules) {
            sb.append("    { id: '").append(target.id).append("', ");
            sb.append("name: '").append(target.name).append("', ");
            sb.append("path: '").append(target.path.replace("\\", "/")).append("', ");
            sb.append("description: '").append(target.description).append("' },\n");
        }
        sb.append("];\n\n");

        // Export
        sb.append("// 导出供 HTML 使用\n");
        sb.append("if (typeof module !== 'undefined' && module.exports) {\n");
        sb.append("    module.exports = { ROOT_DIRECTORIES, MODULE_DATA, TARGET_MODULES };\n");
        sb.append("}\n");

        // Write to file
        Files.writeString(Paths.get(output), sb.toString());
    }

    // Inner classes
    private static class ModuleInfo {
        String artifactId;
        String groupId;
        String version;
        String parentArtifactId;
        String path;
        String pomPath;
        String type;
        List<String> deps = new ArrayList<>();
        List<String> resolvedDeps = new ArrayList<>();
        List<String> children = new ArrayList<>();
    }

    private static class TargetModule {
        String id;
        String name;
        String path;
        String description;

        TargetModule(String id, String name, String path, String description) {
            this.id = id;
            this.name = name;
            this.path = path;
            this.description = description;
        }
    }
}
