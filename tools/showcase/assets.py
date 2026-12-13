"""Minecraft resources from a client JAR and a local asset cache."""

import io
import json
import os
from pathlib import Path

from PIL import Image


def _read_property(path, key_name):
    with path.open(encoding='utf-8') as properties:
        for line in properties:
            key, _, value = line.partition('=')
            if key.strip() == key_name:
                return value.strip()
    return None


def minecraft_targets(repo_root):
    raw = _read_property(repo_root / 'gradle.properties', 'minecraft_targets')
    if not raw:
        return []
    return [target.strip() for target in raw.split(',') if target.strip()]


def loom_cache(repo_root, target):
    if not target:
        raise ValueError('Specify --minecraft, or provide both --client-jar and --asset-index')
    # Accept only a target directory name, never an arbitrary relative path.
    if Path(target).name != target or target in ('.', '..'):
        raise ValueError(f'Invalid Minecraft target: {target}')
    version = _read_property(repo_root / 'versions' / target / 'target.properties', 'minecraft_version')
    if not version:
        raise ValueError(f'minecraft_version is missing for target {target}')

    gradle_home = Path(os.environ.get('GRADLE_USER_HOME') or Path.home() / '.gradle').expanduser()
    cache = gradle_home / 'caches' / 'fabric-loom'
    return cache, version


def loom_asset_index(cache, version):
    metadata = cache / version / 'mojang_minecraft_info.json'
    with metadata.open(encoding='utf-8') as source:
        asset_id = json.load(source)['assetIndex']['id']
    index_name = version if asset_id == version else f'{version}-{asset_id}'
    return cache / 'assets' / 'indexes' / f'{index_name}.json'


class MinecraftAssets:
    def __init__(self, client, asset_index):
        self.client = client
        with asset_index.open(encoding='utf-8') as source:
            self.index = json.load(source)['objects']
        self.objects = asset_index.parent.parent / 'objects'
        self.textures = {}

    def read(self, path):
        key = 'minecraft/' + path
        if key in self.index:
            digest = self.index[key]['hash']
            return (self.objects / digest[:2] / digest).read_bytes()
        try:
            return self.client.read('assets/' + key)
        except KeyError as error:
            raise ValueError(f'Minecraft resource {key} is missing from {self.client.filename}') from error

    def texture(self, path):
        if path not in self.textures:
            data = self.read(f'textures/{path}.png')
            with Image.open(io.BytesIO(data)) as image:
                self.textures[path] = image.convert('RGBA')
        return self.textures[path]
