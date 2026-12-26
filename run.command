#!/bin/sh
set -eu
cd "$(dirname "$0")"

if ! java -version >/dev/null 2>&1; then
    echo "请安装 JDK 17 或 21，或在项目目录执行 docker compose up -d --build --wait app。" >&2
    exit 1
fi

app=target/heye-1.0.0.jar
if [ ! -f "$app" ]; then
    if [ -f heye.jar ]; then
        app=heye.jar
    elif [ -f mvnw ]; then
        echo "首次启动，从源码构建商城，请保持网络连接。"
        sh ./mvnw -B -ntp -DskipTests package
    else
        echo "缺少应用 JAR 和 Maven Wrapper，请检查项目是否解压完整。" >&2
        exit 1
    fi
fi

echo "启动后访问 http://127.0.0.1:${SERVER_PORT:-18080}/ ，按 Ctrl+C 停止。"
exec java -Dfile.encoding=UTF-8 -jar "$app"
