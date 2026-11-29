package com.gacha

import akka.actor.typed.ActorSystem
import akka.actor.typed.scaladsl.Behaviors
import akka.http.scaladsl.Http
import akka.http.scaladsl.server.Directives._
import akka.http.scaladsl.server.Route
import akka.http.scaladsl.model.HttpMethods._
import akka.http.scaladsl.model.headers._
import scala.concurrent.ExecutionContextExecutor
import scala.io.StdIn
import com.typesafe.config.ConfigFactory
import com.gacha.models._
import com.gacha.services.{GachaService, UserService, EmailService}
import com.gacha.routes.GachaRoutes
import com.gacha.database.{DatabaseService, Tables}
import slick.jdbc.PostgresProfile.api._
import java.time.LocalDateTime
import scala.util.{Success, Failure}

object Main {
  
  def main(args: Array[String]): Unit = {
    implicit val system: ActorSystem[Nothing] = ActorSystem(Behaviors.empty, "gacha-system")
    implicit val executionContext: ExecutionContextExecutor = system.executionContext
    
    val config = ConfigFactory.load()
    val host = config.getString("http.host")
    val port = config.getInt("http.port")
    
    // Инициализация базы данных
    val dbService = new DatabaseService()
    
    val serverFuture = for {
      _ <- dbService.init()
      items <- dbService.db.run(Tables.items.result)
    } yield {
      val itemPool = items.toList
      
      // Создание сервисов
      val emailService = new EmailService()
      val gachaService = GachaService(itemPool)
      val userService = new UserService(dbService, emailService)
      
      // Создание маршрутов
      val gachaRoutes = new GachaRoutes(gachaService, userService, itemPool)
      
      // CORS поддержка
      val corsHeaders = List(
        `Access-Control-Allow-Origin`.*,
        `Access-Control-Allow-Methods`(GET, POST, PUT, DELETE, OPTIONS),
        `Access-Control-Allow-Headers`("Content-Type", "Authorization", "X-User-Id"),
        `Access-Control-Max-Age`(86400)
      )
      
      def addCorsHeaders(route: Route): Route = {
        respondWithHeaders(corsHeaders) {
          route
        }
      }
      
      // Полный маршрут с CORS и health check
      val routes = addCorsHeaders {
        options {
          complete("")
        } ~
        pathPrefix("health") {
          get {
            complete("OK")
          }
        } ~ 
        gachaRoutes.routes ~
        // Serve static files (frontend)
        pathSingleSlash {
          getFromFile("/app/frontend/index.html")
        } ~
        getFromDirectory("/app/frontend")
      }
      
      // Запуск сервера
      Http().newServerAt(host, port).bind(routes)
    }
    
    // Обработка результата запуска
    serverFuture.onComplete {
      case Success(bindingFuture) =>
        bindingFuture.onComplete {
          case Success(_) =>
            println(s"""
              |╔═══════════════════════════════════════════════╗
              |║   Gacha Simulator Server Started!            ║
              |║   http://$host:$port                     ║
              |║                                               ║
              |║   Endpoints:                                  ║
              |║   - GET  /health                              ║
              |║   - POST /api/users/create                    ║
              |║   - GET  /api/users/{id}                      ║
              |║   - POST /api/gacha/pull                      ║
              |║   - GET  /api/gacha/items                     ║
              |║   - GET  /api/gacha/simulate/{count}          ║
              |║   - GET  /api/collection/{userId}             ║
              |║   - GET  /api/stats/{userId}                  ║
              |║                                               ║
              |║   Server is running. Ctrl+C to stop.          ║
              |╚═══════════════════════════════════════════════╝
            """.stripMargin)
          case Failure(ex) =>
            println(s"Failed to bind HTTP server: ${ex.getMessage}")
            system.terminate()
        }
      case Failure(ex) =>
        println(s"Failed to initialize database or start server: ${ex.getMessage}")
        system.terminate()
    }
    
    // Держим сервер запущенным
    scala.concurrent.Await.result(system.whenTerminated, scala.concurrent.duration.Duration.Inf)
  }
}
