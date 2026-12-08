# 生成 Modrinth 宣传图

需要 Python 3.10 或更高版本。默认使用 Fabric Loom 的 Minecraft 资源缓存，准备缓存需要 JDK 25 或更高版本。

在仓库根目录运行以下命令。

```sh
./gradlew downloadAssets
python -m pip install -r tools/showcase/requirements.txt
python tools/showcase/scene.py all
```

在 Windows 上使用 `gradlew.bat downloadAssets`。如果系统的 Python 命令是 `python3`，请用它替换示例中的 `python`。

脚本从 `gradle.properties` 读取 Minecraft 版本，并在 `GRADLE_USER_HOME` 下查找 Loom 缓存。默认 Gradle 用户目录是 `~/.gradle`。如果准备资源时设置了 `GRADLE_USER_HOME`，运行 Python 时使用同一路径。

`all` 生成 `build/showcase/showcase_en.png` 和 `build/showcase/showcase_zh.png`。可以指定 `en` 或 `zh` 只生成一种语言，省略时生成英文。用 `--output-dir` 指定其他输出目录。

## 使用现有 Minecraft 资源

已有与 `gradle.properties` 中的 Minecraft 版本匹配的客户端 JAR 和资源缓存时，可以跳过 Gradle 步骤并指定两处路径。

```sh
python tools/showcase/scene.py all --client-jar "/path/to/client.jar" --asset-index "/path/to/assets/indexes/34.json"
```

`34.json` 是 Minecraft 26.3 的启动器资源索引。索引所在的 `indexes/` 与存放资源文件的 `objects/` 应位于同一个 `assets/` 目录下。
