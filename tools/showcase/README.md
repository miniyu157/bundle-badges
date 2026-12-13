# 生成 Modrinth 宣传图

用于生成中英文宣传图 (默认输出至 `build/showcase/showcase_en.png` 和 `build/showcase/showcase_zh.png`)。需要 Python 3.10 或更高版本。默认复用 Fabric Loom 的 Minecraft 资源缓存，准备缓存需要 JDK 25 或更高版本。

在仓库根目录依次准备资源、安装依赖并生成图片:

```sh
./gradlew :26.4:downloadAssets
python -m pip install -r tools/showcase/requirements.txt
python tools/showcase/scene.py all --minecraft 26.4
```

如需改用 26.3 的资源，将上述命令中的 `26.4` 替换为 `26.3`。在 Windows 上使用 `gradlew.bat :26.4:downloadAssets`。如果系统的 Python 命令是 `python3`，请用它替换示例中的 `python`。

`--minecraft` 会从对应 `versions/<target>/target.properties` 读取 `minecraft_version`，并在 `GRADLE_USER_HOME` 下查找 Loom 缓存 (默认 Gradle 用户目录为 `~/.gradle`)。如果准备资源时设置了自定义的 `GRADLE_USER_HOME`，运行 Python 时请保持同一路径。

把命令中的 `all` 换成 `en` 或 `zh` 可只生成单语言版本 (省略该参数时默认生成英文)，可用 `--output-dir` 指定其他输出目录。

## 使用现有 Minecraft 资源

如果本地已有与目标版本匹配的客户端 JAR 和资源缓存，安装完 Python 依赖后，可以跳过 `./gradlew :<target>:downloadAssets` 并直接指定两处路径 (此时可省略 `--minecraft`):

```sh
python tools/showcase/scene.py all --client-jar "/path/to/client.jar" --asset-index "/path/to/assets/indexes/36.json"
```

例如 `.minecraft/assets/indexes/36.json` 对应 Minecraft 26.4，`.minecraft/assets/indexes/34.json` 对应 Minecraft 26.3。索引所在的 `indexes/` 与存放资源文件的 `objects/` 必须位于同一个 `assets/` 目录下。
