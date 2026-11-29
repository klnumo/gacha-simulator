name := "gacha-simulator"

version := "0.1.0"

scalaVersion := "2.13.12"

lazy val akkaVersion = "2.8.5"
lazy val akkaHttpVersion = "10.5.3"
lazy val circeVersion = "0.14.6"

libraryDependencies ++= Seq(
  // Akka HTTP для REST API
  "com.typesafe.akka" %% "akka-actor-typed" % akkaVersion,
  "com.typesafe.akka" %% "akka-stream" % akkaVersion,
  "com.typesafe.akka" %% "akka-http" % akkaHttpVersion,
  
  // JSON поддержка (Circe)
  "de.heikoseeberger" %% "akka-http-circe" % "1.39.2",
  "io.circe" %% "circe-core" % circeVersion,
  "io.circe" %% "circe-generic" % circeVersion,
  "io.circe" %% "circe-parser" % circeVersion,
  
  // PostgreSQL
  "org.postgresql" % "postgresql" % "42.7.1",
  "com.typesafe.slick" %% "slick" % "3.5.0",
  "com.typesafe.slick" %% "slick-hikaricp" % "3.5.0",
  
  // Redis
  "net.debasishg" %% "redisclient" % "3.42",
  
  // Конфигурация
  "com.typesafe" % "config" % "1.4.3",
  
  // Логирование
  "ch.qos.logback" % "logback-classic" % "1.4.14",
  "com.typesafe.scala-logging" %% "scala-logging" % "3.9.5",
  
  // Security
  "org.mindrot" % "jbcrypt" % "0.4",

  // Email
  "com.sun.mail" % "javax.mail" % "1.6.2",
  "com.azure" % "azure-communication-email" % "1.0.14",

  // Тестирование
  "org.scalatest" %% "scalatest" % "3.2.17" % Test,
  "com.typesafe.akka" %% "akka-http-testkit" % akkaHttpVersion % Test,
  "com.typesafe.akka" %% "akka-actor-testkit-typed" % akkaVersion % Test
)

enablePlugins(JavaAppPackaging)
enablePlugins(DockerPlugin)

// Docker настройки
dockerBaseImage := "eclipse-temurin:17-jre-jammy"
dockerExposedPorts := Seq(8080)
