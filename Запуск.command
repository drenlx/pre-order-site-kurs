#!/bin/bash
set -e
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR/backend"

if [ -d "/Users/dren/Library/Java/JavaVirtualMachines/openjdk-26.0.2.1/Contents/Home" ]; then
  export JAVA_HOME="/Users/dren/Library/Java/JavaVirtualMachines/openjdk-26.0.2.1/Contents/Home"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

JAR="target/preorder-v3-1.0.0.jar"
if [ ! -f "$JAR" ]; then
  echo "Сборка FORMA v3 (чистая Java 17 без Spring Boot)..."
  ./mvnw -B package -DskipTests
fi

echo "Запуск FORMA v3 (Pure Java 17 HttpServer + JDBC + Промокоды SQL)..."
echo "Сайт:       http://localhost:8080"
echo "phpMyAdmin: http://localhost/phpmyadmin (БД forma_v3)"
java -jar "$JAR" "$@"
