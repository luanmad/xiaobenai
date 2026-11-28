# 小笨AI

小笨AI（复刻小猿AI）Android App + 题库管理后台源码。

- `app/`：Android 原生 Java App（无 Gradle，使用 build.sh 手编）
- `admin/admin.py`：题库后台（单文件，内置页面）
- `data/seed.json`：题库数据（227 考点 / 1588 题，版本 2026112707）
- `build.sh`：构建与签名脚本

## 构建

```
export JAVA_HOME=/path/to/jdk17
bash build.sh
```

## 后台

```
python3 admin/admin.py --home ./data --port 8080
# http://localhost:8080/admin?theme=light&zoom=110
```

> 二进制资源（图标、题库配图、Paddle Lite so/jar、签名 keystore）未纳入本仓库，
> 完整可构建包见交付 zip。
