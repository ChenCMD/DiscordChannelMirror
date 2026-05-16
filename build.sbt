val scala3Version = "3.8.3"

lazy val root = project
  .in(file("."))
  .enablePlugins(JavaAppPackaging, DockerPlugin)
  .settings(
    name    := "Discord Channel Mirror",
    version := "1.0.0",

    scalaVersion  := scala3Version,
    usePipelining := true,
    scalacOptions ++= Seq(
      "-deprecation",
      "-feature",
      "-unchecked",
      "-Xkind-projector:underscores",
      "-no-indent",
      "-Wunused:all",
      "-source:future"
    ),

    libraryDependencies ++= Seq(
      "org.typelevel" %% "cats-effect"    % "3.6.3",
      "org.typelevel" %% "log4cats-slf4j" % "2.7.0",
      "org.slf4j"      % "slf4j-simple"   % "2.0.17",
      "net.dv8tion"    % "JDA"            % "6.4.1"
    ),

    Compile / run / fork := true,
    Compile / packageDoc / publishArtifact := false,
    Compile / mainClass := Some("com.github.chencmd.discordchannelmirror.Main"),

    Docker / packageName := "discord-channel-mirror",
    Docker / version     := version.value,

    semanticdbEnabled := true,
    semanticdbVersion := scalafixSemanticdb.revision
  )
