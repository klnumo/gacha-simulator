FROM eclipse-temurin:17-jdk-jammy as builder

# Установка SBT
RUN apt-get update && \
    apt-get install -y curl gnupg && \
    echo "deb https://repo.scala-sbt.org/scalasbt/debian all main" | tee /etc/apt/sources.list.d/sbt.list && \
    echo "deb https://repo.scala-sbt.org/scalasbt/debian /" | tee /etc/apt/sources.list.d/sbt_old.list && \
    curl -sL "https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x2EE0EA64E40A89B84B2DF73499E82A75642AC823" | gpg --no-default-keyring --keyring gnupg-ring:/etc/apt/trusted.gpg.d/scalasbt-release.gpg --import && \
    chmod 644 /etc/apt/trusted.gpg.d/scalasbt-release.gpg && \
    apt-get update && \
    apt-get install -y sbt

WORKDIR /app

# Копируем файлы проекта
COPY build.sbt .
COPY project project
COPY src src

# Собираем приложение
RUN sbt clean compile stage

# Финальный образ
FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

# Копируем собранное приложение
COPY --from=builder /app/target/universal/stage /app
# Копируем фронтенд
COPY frontend /app/frontend

EXPOSE 8080

CMD ["/app/bin/gacha-simulator"]
