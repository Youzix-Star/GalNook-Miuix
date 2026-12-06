# GalNook 补丁目录（bd/）

仓库 https://github.com/Xiao-youyu/GalNook 的目录约定：`android/` 放软件源码，`bd/` 放补丁。
这个目录就是要提交到 `bd/` 的内容。App 里第一次进本地模式时会弹窗，从
`https://raw.githubusercontent.com/Xiao-youyu/GalNook/main/bd/local-runtime.json` 读取清单，
应用内直接下载 `local-runtime.zip`，应用内下载、校验 SHA-256、解压到
App 私有目录，然后自动探测本机模拟器并写入 `config.json`。不下载补丁无法进入本地模式。

## 目录

- `engines/`：放引擎与资源文件（按需放入，例如 Kirikiri/ONScripter 的运行时、字体、封面缓存）。
  该目录会被整体打进 zip，解压后就是 App 的 `files/local_runtime/`。
- `pack.sh`：打包脚本，生成 `local-runtime.zip` 并输出 `local-runtime.json` 清单。
- `local-runtime.json`：清单模板，字段如下。

```json
{
  "version": "1.0.0",
  "url": "local-runtime.zip",
  "sha256": "<zip 的 SHA-256>",
  "size": 12345678,
  "notes": "首次发布"
}
```

## 发布步骤

1. 把要随补丁发布的文件放进 `engines/`。
2. 运行 `./pack.sh 1.0.0 Xiao-youyu/GalNook`，得到 `local-runtime.zip` 与 `local-runtime.json`。
3. 把这两个文件和 `engines/` 一起提交到仓库的 `bd/` 目录（清单里写相对文件名即可）。
4. App 默认读 `https://raw.githubusercontent.com/Xiao-youyu/GalNook/main/bd/local-runtime.json`，
   下载地址按清单所在目录自动解析成 `.../bd/local-runtime.zip`。
5. 需要换仓库或分支时，在 App 的「设置 → 通用 → 本地模式补丁」里改清单地址即可。

## 注意

- 补丁只放在 App 私有目录，卸载即清理，不会写公共存储。
- 校验不过（SHA-256 不一致）会直接报错并删除临时文件，不会解压。
- zip 内的路径含 `..` 的条目会被跳过，避免目录穿越。
