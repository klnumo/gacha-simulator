package com.gacha.routes

import akka.http.scaladsl.server.Directives._
import akka.http.scaladsl.server.{Route, Directive, Directive1}
import akka.http.scaladsl.model.StatusCodes
import de.heikoseeberger.akkahttpcirce.FailFastCirceSupport._
import io.circe.generic.auto._
import io.circe.syntax._
import io.circe.{Encoder, Json}
import scala.concurrent.{ExecutionContext, Future}
import com.gacha.models._
import com.gacha.services.{GachaService, UserService}
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object JsonEncoders {
  implicit val localDateTimeEncoder: Encoder[LocalDateTime] = 
    Encoder.encodeString.contramap[LocalDateTime](_.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
  
  implicit val rarityEncoder: Encoder[Rarity.Rarity] = 
    Encoder.encodeString.contramap[Rarity.Rarity](_.toString)
    
  implicit val userRoleEncoder: Encoder[UserRole.UserRole] = 
    Encoder.encodeString.contramap[UserRole.UserRole](_.toString)
    
  implicit val itemTypeEncoder: Encoder[ItemType.ItemType] = 
    Encoder.encodeString.contramap[ItemType.ItemType](_.toString)
}

/**
 * REST API маршруты для gacha системы
 */
class GachaRoutes(
  gachaService: GachaService,
  userService: UserService,
  itemPool: List[Item]
)(implicit ec: ExecutionContext) {
  
  import JsonEncoders._
  import akka.http.scaladsl.model.HttpMethods._
  import akka.http.scaladsl.model.headers._
  
  // Helper directive for authentication
  private def authenticated: Directive1[User] = {
    optionalHeaderValueByName("Authorization").flatMap {
      case Some(token) if token.startsWith("Bearer ") =>
        val actualToken = token.stripPrefix("Bearer ")
        onSuccess(userService.authenticate(actualToken)).flatMap {
          case Some(user) => provide(user)
          case None => Directive { _ => complete(StatusCodes.Unauthorized, ErrorResponse("unauthorized", "Invalid token")) }
        }
      case _ => Directive { _ => complete(StatusCodes.Unauthorized, ErrorResponse("unauthorized", "Missing or invalid Authorization header")) }
    }
  }

  // Helper directive for lightweight authentication (returns only UserId)
  private def authenticatedId: Directive1[Long] = {
    optionalHeaderValueByName("Authorization").flatMap {
      case Some(token) if token.startsWith("Bearer ") =>
        val actualToken = token.stripPrefix("Bearer ")
        userService.getUserIdFromToken(actualToken) match {
          case Some(userId) => provide(userId)
          case None => Directive { _ => complete(StatusCodes.Unauthorized, ErrorResponse("unauthorized", "Invalid token")) }
        }
      case _ => Directive { _ => complete(StatusCodes.Unauthorized, ErrorResponse("unauthorized", "Missing or invalid Authorization header")) }
    }
  }
  
  val routes: Route = {
    pathPrefix("api") {
      userRoutes ~ adminRoutes ~ gachaRoutes ~ collectionRoutes ~ statsRoutes ~ gameRoutes
    }
  }
  
  /**
   * Маршруты для администратора
   */
  private def adminRoutes: Route = pathPrefix("admin") {
    authenticated { admin =>
      authorize(admin.role == UserRole.ADMIN) {
        // GET /api/admin/users - список всех пользователей
        path("users") {
          get {
            onSuccess(userService.getAllUsers()) { users =>
              complete(users.map(u => UserResponse(
                id = u.id,
                username = u.username,
                email = u.email,
                role = u.role.toString,
                currency = u.currency,
                level = u.level,
                xp = u.xp,
                nextLevelXp = u.level * 1000L
              )))
            }
          }
        } ~
        // POST /api/admin/users/{id}/role - изменить роль
        path("users" / LongNumber / "role") { targetUserId =>
          post {
            entity(as[UpdateRoleRequest]) { request =>
              val newRole = if (request.role == "ADMIN") UserRole.ADMIN else UserRole.USER
              onSuccess(userService.updateUserRole(targetUserId, newRole)) { success =>
                if (success) complete(StatusCodes.OK, Json.obj("status" -> Json.fromString("updated")))
                else complete(StatusCodes.NotFound, ErrorResponse("not_found", "User not found"))
              }
            }
          }
        } ~
        // POST /api/admin/users/{id}/currency - добавить валюту любому пользователю
        path("users" / LongNumber / "currency") { targetUserId =>
          post {
            entity(as[AddCurrencyRequest]) { request =>
              onSuccess(userService.addCurrency(targetUserId, request.amount)) { newBalance =>
                complete(Json.obj("currency" -> Json.fromLong(newBalance)))
              }
            }
          }
        } ~
        // POST /api/admin/users/{id}/currency/set - установить валюту
        path("users" / LongNumber / "currency" / "set") { targetUserId =>
          post {
            entity(as[SetCurrencyRequest]) { request =>
              onSuccess(userService.setUserCurrency(targetUserId, request.amount)) { newBalance =>
                complete(Json.obj("currency" -> Json.fromLong(newBalance)))
              }
            }
          }
        } ~
        // POST /api/admin/users/{id}/inventory - изменить инвентарь
        path("users" / LongNumber / "inventory") { targetUserId =>
          post {
            entity(as[UpdateInventoryRequest]) { request =>
              onSuccess(userService.updateInventory(targetUserId, request.itemId, request.quantity)) { success =>
                complete(Json.obj("status" -> Json.fromString("updated")))
              }
            }
          }
        } ~
        // POST /api/admin/users/{id}/reset - сброс статистики пользователя
        path("users" / LongNumber / "reset") { targetUserId =>
          post {
            onSuccess(userService.resetUser(targetUserId)) { success =>
              complete(Json.obj("status" -> Json.fromString("reset_completed")))
            }
          }
        } ~
        // POST /api/admin/leaderboard/clear - очистка таблицы лидеров
        path("leaderboard" / "clear") {
          post {
            onSuccess(userService.clearLeaderboard()) { success =>
              complete(Json.obj("status" -> Json.fromString("leaderboard_cleared")))
            }
          }
        }
      }
    }
  }

  /**
   * Маршруты для работы с пользователями
   */
  private def userRoutes: Route = pathPrefix("users") {
    // POST /api/users/register - начать регистрацию
    path("register") {
      post {
        entity(as[CreateUserRequest]) { request =>
          onSuccess(userService.initiateRegistration(request.username, request.email, request.password)) { message =>
            complete(StatusCodes.OK, Json.obj("message" -> Json.fromString(message)))
          }
        }
      }
    } ~
    // POST /api/users/verify - подтвердить email
    path("verify") {
      post {
        entity(as[VerifyEmailRequest]) { request =>
          onSuccess(userService.verifyEmail(request.email, request.code)) { case (user, token) =>
            complete(StatusCodes.Created, Json.obj(
              "id" -> Json.fromLong(user.id),
              "username" -> Json.fromString(user.username),
              "email" -> Json.fromString(user.email),
              "role" -> Json.fromString(user.role.toString),
              "currency" -> Json.fromLong(user.currency),
              "token" -> Json.fromString(token)
            ))
          }
        }
      }
    } ~
    // POST /api/users/create - создать пользователя (Legacy, теперь вызывает initiateRegistration)
    path("create") {
      post {
        entity(as[CreateUserRequest]) { request =>
          // Для совместимости со старым фронтендом, если он еще не обновлен,
          // мы можем либо вернуть ошибку, либо (для теста) создать сразу.
          // Но по требованию "люди регистрировались с подтвержденных имейлов",
          // мы должны заставить их использовать verify.
          // Поэтому перенаправляем на логику регистрации.
          onSuccess(userService.initiateRegistration(request.username, request.email, request.password)) { message =>
             complete(StatusCodes.Accepted, Json.obj(
               "message" -> Json.fromString("Verification code sent. Please verify at /api/users/verify"),
               "action" -> Json.fromString("verify_required")
             ))
          }
        }
      }
    } ~
    // POST /api/users/login - вход
    path("login") {
      post {
        entity(as[LoginRequest]) { request =>
          onSuccess(userService.login(request.username, request.password)) { case (user, token) =>
            complete(StatusCodes.OK, Json.obj(
              "id" -> Json.fromLong(user.id),
              "username" -> Json.fromString(user.username),
              "email" -> Json.fromString(user.email),
              "role" -> Json.fromString(user.role.toString),
              "currency" -> Json.fromLong(user.currency),
              "token" -> Json.fromString(token)
            ))
          }
        }
      }
    } ~
    // GET /api/users/{id} - получить пользователя
    path(LongNumber) { userId =>
      get {
        onSuccess(userService.getUser(userId)) {
          case Some(user) => complete(UserResponse(
            id = user.id,
            username = user.username,
            email = user.email,
            role = user.role.toString,
            currency = user.currency,
            level = user.level,
            xp = user.xp,
            nextLevelXp = user.level * 1000L
          ))
          case None => complete(StatusCodes.NotFound, 
            ErrorResponse("not_found", s"User $userId not found"))
        }
      }
    } ~
    // POST /api/users/{id}/currency/add - добавить валюту (ADMIN ONLY)
    path(LongNumber / "currency" / "add") { userId =>
      post {
        authenticated { admin =>
          authorize(admin.role == UserRole.ADMIN) {
            entity(as[AddCurrencyRequest]) { request =>
              onSuccess(userService.addCurrency(userId, request.amount)) { newBalance =>
                complete(Json.obj("currency" -> Json.fromLong(newBalance)))
              }
            }
          }
        }
      }
    }
  }

  /**
   * Маршруты для игр
   */
  private def gameRoutes: Route = pathPrefix("games") {
    // POST /api/games/flappy/reward - награда за Flappy Bird
    path("flappy" / "reward") {
      post {
        authenticatedId { userId =>
          entity(as[GameRewardRequest]) { request =>
            // FIX: Security check to prevent cheating
            val maxScore = 50 
            val safeScore = Math.min(Math.max(0, request.score), maxScore)
            
            // Dynamic Cooldown: ~1.5 seconds per point required + base buffer
            // If you claim 50 points, you must have played for at least 75 seconds since last claim
            val requiredTime = Math.max(10, (safeScore * 1.5).toInt)

            if (!userService.checkAndSetGameCooldown(userId, "flappy", requiredTime)) {
              complete(StatusCodes.TooManyRequests, ErrorResponse("rate_limit", s"You are playing too fast! Wait ${requiredTime}s between games."))
            } else {
              val currencyReward = safeScore * 10
              val xpReward = safeScore * 5
              
              val resultFuture = for {
                _ <- userService.addCurrency(userId, currencyReward)
                (newLevel, newXp, leveledUp) <- userService.addXp(userId, xpReward)
                _ <- userService.submitScore(userId, "flappy", safeScore)
                updatedUser <- userService.getUser(userId)
              } yield (updatedUser, leveledUp)
              
              onSuccess(resultFuture) { case (updatedUserOpt, leveledUp) =>
                // We need to fetch currency if user not found (should not happen due to auth)
                // But updatedUserOpt is Option[User]
                val currentCurrency = updatedUserOpt.map(_.currency).getOrElse(0L) // Fallback 0 is safe-ish here as user must exist
                
                complete(Json.obj(
                  "reward" -> Json.fromInt(currencyReward),
                  "xp" -> Json.fromLong(xpReward),
                  "currency" -> Json.fromLong(currentCurrency),
                  "leveledUp" -> Json.fromBoolean(leveledUp),
                  "note" -> Json.fromString(if (request.score > maxScore) "Score capped for security" else "OK")
                ))
              }
            }
          }
        }
      }
    } ~
    // POST /api/games/snake/reward - награда за Snake
    path("snake" / "reward") {
      post {
        authenticatedId { userId =>
          entity(as[GameRewardRequest]) { request =>
            // FIX: Security check
            val maxScore = 100
            val safeScore = Math.min(Math.max(0, request.score), maxScore)
            
            // Dynamic Cooldown: ~2.0 seconds per point required (Snake is slower)
            val requiredTime = Math.max(15, (safeScore * 2.0).toInt)

            if (!userService.checkAndSetGameCooldown(userId, "snake", requiredTime)) {
              complete(StatusCodes.TooManyRequests, ErrorResponse("rate_limit", s"You are playing too fast! Wait ${requiredTime}s between games."))
            } else {
              val currencyReward = safeScore * 5
              val xpReward = safeScore * 10
              
              val resultFuture = for {
                _ <- userService.addCurrency(userId, currencyReward)
                (newLevel, newXp, leveledUp) <- userService.addXp(userId, xpReward)
                _ <- userService.submitScore(userId, "snake", safeScore)
                updatedUser <- userService.getUser(userId)
              } yield (updatedUser, leveledUp)
              
              onSuccess(resultFuture) { case (updatedUserOpt, leveledUp) =>
                val currentCurrency = updatedUserOpt.map(_.currency).getOrElse(0L)
                
                complete(Json.obj(
                  "reward" -> Json.fromInt(currencyReward),
                  "xp" -> Json.fromLong(xpReward),
                  "currency" -> Json.fromLong(currentCurrency),
                  "leveledUp" -> Json.fromBoolean(leveledUp),
                  "note" -> Json.fromString(if (request.score > maxScore) "Score capped for security" else "OK")
                ))
              }
            }
          }
        }
      }
    } ~
    // GET /api/games/leaderboard/{gameType}
    path("leaderboard" / Segment) { gameType =>
      get {
        onSuccess(userService.getLeaderboard(gameType)) { leaderboard =>
          complete(leaderboard)
        }
      }
    }
  }
  
  /**
   * Маршруты для gacha pulls
   */
  private def gachaRoutes: Route = pathPrefix("gacha") {
    // POST /api/gacha/pull - выполнить pull
    path("pull") {
      post {
        authenticated { user =>
          entity(as[PullRequest]) { request =>
            val userId = user.id
            
            // Проверка валюты
            val cost = gachaService.calculateCost(request.count)
            
            val pullFuture = if (user.currency < cost) {
              Future.failed(new Exception("Insufficient currency"))
            } else {
              for {
                // Получение текущего pity счетчика
                currentPity <- userService.getCurrentPityCounter(userId)
                
                // Выполнение pulls (теперь возвращает список пар Item + Pity)
                pulls = gachaService.performMultiplePulls(request.count, currentPity)
                
                // Начисление опыта за крутки (10 XP за каждую крутку)
                xpReward = request.count * 10L

                // Оптимизированная обработка транзакции
                (results, newCurrency, finalPity, newLevel, newXp, leveledUp) <- userService.processGachaPull(
                  userId,
                  pulls,
                  request.bannerType,
                  cost,
                  xpReward
                )
                
              } yield PullResponse(results, newCurrency, finalPity, newLevel, newXp, leveledUp)
            }
            
            onSuccess(pullFuture) { response =>
              complete(StatusCodes.OK, response)
            }
          }
        }
      }
    } ~
    // GET /api/gacha/items - получить все доступные предметы
    path("items") {
      get {
        complete(itemPool)
      }
    } ~
    // GET /api/gacha/simulate/{count} - симуляция pulls
    path("simulate" / IntNumber) { count =>
      get {
        val simulation = gachaService.simulatePulls(count)
        val results = simulation.map { case (rarity, cnt) => 
          Json.obj("rarity" -> Json.fromString(rarity.toString), "count" -> Json.fromInt(cnt))
        }.toList
        complete(results)
      }
    }
  }
  
  /**
   * Маршруты для коллекции
   */
  private def collectionRoutes: Route = pathPrefix("collection") {
    // GET /api/collection/{userId} - получить коллекцию пользователя
    path(LongNumber) { userId =>
      get {
        val collectionFuture = for {
          collections <- userService.getUserCollection(userId)
          items = collections.map { uc =>
            val item = itemPool.find(_.id == uc.itemId).get
            CollectionItem(item, uc.quantity, uc.firstObtainedAt.toString)
          }
        } yield CollectionResponse(items)
        
        onSuccess(collectionFuture) { response =>
          complete(response)
        }
      }
    }
  }
  
  /**
   * Маршруты для статистики
   */
  private def statsRoutes: Route = pathPrefix("stats") {
    // GET /api/stats/{userId} - получить статистику пользователя
    path(LongNumber) { userId =>
      get {
        val statsFuture = for {
          stats <- userService.calculateUserStats(userId)
          history <- userService.getUserPullHistory(userId, 20)
        } yield StatsResponse(stats, history)
        
        onSuccess(statsFuture) { response =>
          complete(response)
        }
      }
    }
  }
}
