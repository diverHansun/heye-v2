#!/bin/sh
set -eu
cd "$(dirname "$0")"

# Finder 启动的终端可能没有加载 Homebrew 和 IDE 安装的 JDK。
export PATH="$PATH:/opt/homebrew/bin:/usr/local/bin"
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
java_17_or_newer() {
    "$1" -version 2>&1 | grep -Eq 'version "(1[7-9]|[2-9][0-9])[."-]'
}
if ! java_17_or_newer java; then
    for home in "$HOME"/Library/Java/JavaVirtualMachines/*/Contents/Home \
                /Library/Java/JavaVirtualMachines/*/Contents/Home \
                /opt/homebrew/opt/openjdk@*/libexec/openjdk.jdk/Contents/Home \
                /usr/local/opt/openjdk@*/libexec/openjdk.jdk/Contents/Home; do
        if java_17_or_newer "$home/bin/java"; then
            export JAVA_HOME="$home" PATH="$home/bin:$PATH"
            break
        fi
    done
fi
if ! java_17_or_newer java; then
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

export HEYE_LOCAL_REDIS="${HEYE_LOCAL_REDIS:-true}"
echo "启动后访问 http://127.0.0.1:${SERVER_PORT:-18080}/ ，按 Ctrl+C 停止。"
exec java -Dfile.encoding=UTF-8 -jar "$app"
