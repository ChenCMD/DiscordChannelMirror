FROM sbtscala/scala-sbt:eclipse-temurin-21.0.8_9_1.11.6_3.7.2 AS builder

WORKDIR /workspace

COPY project ./project
COPY build.sbt alias.sbt .scalafix.conf .scalafmt.conf ./
COPY src ./src

RUN sbt --batch stage

FROM eclipse-temurin:21-jre

RUN groupadd --system app \
  && useradd --system --gid app --home-dir /opt/discord-channel-mirror --shell /usr/sbin/nologin app

WORKDIR /opt/discord-channel-mirror

COPY --from=builder --chown=app:app /workspace/target/universal/stage/ ./

USER app

ENTRYPOINT ["/bin/sh", "-c", "test -n \"$DISCORD_BOT_TOKEN\" || { echo 'DISCORD_BOT_TOKEN environment variable is required' >&2; exit 1; }; exec /opt/discord-channel-mirror/bin/discord-channel-mirror"]
