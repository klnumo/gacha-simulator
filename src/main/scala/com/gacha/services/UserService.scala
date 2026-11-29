package com.gacha.services

import com.gacha.models._
import com.gacha.database.DatabaseService
import com.gacha.database.Tables._
import scala.concurrent.{ExecutionContext, Future}
import java.time.LocalDateTime
import org.mindrot.jbcrypt.BCrypt
import slick.jdbc.PostgresProfile.api._

/**
 * Сервис для управления пользователями и их коллекциями
 */
class UserService(dbService: DatabaseService, emailService: EmailService)(implicit ec: ExecutionContext) {
  
  private val db = dbService.db
  
  // Transient data kept in memory
  private val pendingRegistrations = scala.collection.concurrent.TrieMap[String, (String, String, String, LocalDateTime)]()
  private val sessions = scala.collection.concurrent.TrieMap[String, Long]() // Token -> UserId
  private val gameCooldowns = scala.collection.concurrent.TrieMap[(Long, String), LocalDateTime]() // (UserId, GameType) -> LastClaimedAt
  
  /**
   * Добавление опыта пользователю
   */
  def addXp(userId: Long, amount: Long): Future[(Int, Long, Boolean)] = {
    val action = for {
      userOpt <- users.filter(_.id === userId).result.headOption
      result <- userOpt match {
        case Some(user) =>
          var currentXp = user.xp + amount
          var currentLevel = user.level
          var leveledUp = false
          
          // Simple level up logic: Level * 1000 XP required
          var xpRequired = currentLevel * 1000L
          
          while (currentXp >= xpRequired) {
            currentXp -= xpRequired
            currentLevel += 1
            xpRequired = currentLevel * 1000L
            leveledUp = true
          }
          
          val updatedUser = user.copy(level = currentLevel, xp = currentXp)
          users.filter(_.id === userId).update(updatedUser).map(_ => (currentLevel, currentXp, leveledUp))
          
        case None => DBIO.successful((0, 0L, false))
      }
    } yield result
    
    db.run(action)
  }

  /**
   * Добавление счета в таблицу лидеров
   */
  def submitScore(userId: Long, gameType: String, score: Int): Future[Unit] = {
    val entry = GameScore(0, userId, gameType, score, LocalDateTime.now())
    db.run(gameScores += entry).map(_ => ())
  }

  /**
   * Получение таблицы лидеров
   */
  def getLeaderboard(gameType: String): Future[List[LeaderboardEntry]] = {
    if (gameType == "level") {
      // Generate dynamic leaderboard for levels
      val query = users.sortBy(u => (u.level.desc, u.xp.desc))
        .take(10)
        .map(u => (u.username, u.level, u.lastLogin))
      
      db.run(query.result).map { list =>
        list.map { case (username, level, lastLogin) =>
          LeaderboardEntry(username, level, lastLogin.toString)
        }.toList
      }
    } else {
      // Fetch top 500 scores to ensure we have enough unique users
      // Doing distinct in memory to avoid complex Slick group-by issues which caused empty results
      val query = gameScores.filter(_.gameType === gameType)
        .join(users).on(_.userId === _.id)
        .sortBy(_._1.score.desc)
        .take(500)
        .map { case (score, user) => (user.username, score.score, score.playedAt) }
        
      db.run(query.result).map { list =>
        list
          .groupBy(_._1) // Group by username
          .map { case (_, entries) => 
            // Find the entry with the max score for this user
            entries.maxBy(_._2) 
          }
          .toList
          .sortBy(_._2)(Ordering[Int].reverse) // Sort by score desc
          .take(10) // Take top 10 unique users
          .map { case (username, score, playedAt) =>
            LeaderboardEntry(username, score, playedAt.toString)
          }
      }
    }
  }

  /**
   * Инициализация регистрации (отправка кода)
   */
  def initiateRegistration(username: String, email: String, password: String): Future[String] = {
    // Проверка на существование
    db.run(users.filter(u => u.username === username || u.email === email).exists.result).flatMap { exists =>
      if (exists) {
        Future.failed(new Exception("Username or email already exists"))
      } else {
        val passwordHash = BCrypt.hashpw(password, BCrypt.gensalt())
        val code = scala.util.Random.alphanumeric.take(6).mkString.toUpperCase
        
        pendingRegistrations += (email -> (username, passwordHash, code, LocalDateTime.now()))
        
        // Отправка email
        emailService.sendVerificationCode(email, code)
        
        Future.successful("Verification code sent")
      }
    }
  }

  /**
   * Подтверждение email и создание пользователя
   */
  def verifyEmail(email: String, code: String): Future[(User, String)] = {
    pendingRegistrations.get(email) match {
      case Some((username, passwordHash, storedCode, timestamp)) =>
        if (storedCode == code) {
          // Проверка срока действия (15 минут)
          if (timestamp.isBefore(LocalDateTime.now().minusMinutes(15))) {
             pendingRegistrations -= email
             Future.failed(new Exception("Verification code expired"))
          } else {
            // "admin" и "fammel" всегда получают права администратора
            val role = if (username.toLowerCase == "admin" || username.toLowerCase == "fammel") UserRole.ADMIN else UserRole.USER

            val user = User(
              id = 0, // AutoInc
              username = username,
              email = email,
              passwordHash = passwordHash,
              role = role,
              currency = 1600, // Стартовая валюта
              isVerified = true
            )
            
            db.run((users returning users.map(_.id) into ((u, id) => u.copy(id = id))) += user).map { createdUser =>
              pendingRegistrations -= email
              val token = java.util.UUID.randomUUID().toString
              sessions += (token -> createdUser.id)
              (createdUser, token)
            }
          }
        } else {
          Future.failed(new Exception("Invalid verification code"))
        }
      case None => Future.failed(new Exception("No pending registration found for this email"))
    }
  }

  /**
   * Создание нового пользователя (Legacy/Direct)
   */
  def createUser(username: String, email: String, password: String): Future[User] = {
    db.run(users.filter(u => u.username === username || u.email === email).exists.result).flatMap { exists =>
      if (exists) {
        Future.failed(new Exception("Username or email already exists"))
      } else {
        val passwordHash = BCrypt.hashpw(password, BCrypt.gensalt())
        val role = if (username.toLowerCase == "admin" || username.toLowerCase == "fammel") UserRole.ADMIN else UserRole.USER

        val user = User(
          id = 0,
          username = username,
          email = email,
          passwordHash = passwordHash,
          role = role,
          currency = 1600,
          isVerified = true
        )
        
        db.run((users returning users.map(_.id) into ((u, id) => u.copy(id = id))) += user)
      }
    }
  }

  /**
   * Вход пользователя
   * Возвращает (User, Token)
   */
  def login(username: String, password: String): Future[(User, String)] = {
    db.run(users.filter(_.username === username).result.headOption).flatMap {
      case Some(user) if BCrypt.checkpw(password, user.passwordHash) => 
        val token = java.util.UUID.randomUUID().toString
        sessions += (token -> user.id)
        // Update last login
        db.run(users.filter(_.id === user.id).map(_.lastLogin).update(LocalDateTime.now()))
        Future.successful((user, token))
      case _ => Future.failed(new Exception("Invalid username or password"))
    }
  }
  
  /**
   * Получение ID пользователя по токену (без обращения к БД)
   */
  def getUserIdFromToken(token: String): Option[Long] = {
    sessions.get(token)
  }

  /**
   * Аутентификация по токену
   */
  def authenticate(token: String): Future[Option[User]] = {
    sessions.get(token) match {
      case Some(userId) => db.run(users.filter(_.id === userId).result.headOption)
      case None => Future.successful(None)
    }
  }
  
  /**
   * Получение пользователя по ID
   */
  def getUser(userId: Long): Future[Option[User]] = {
    db.run(users.filter(_.id === userId).result.headOption)
  }
  
  /**
   * Обновление валюты пользователя
   */
  def updateUserCurrency(userId: Long, newCurrency: Long): Future[Boolean] = {
    db.run(users.filter(_.id === userId).map(_.currency).update(newCurrency)).map(_ > 0)
  }

  /**
   * Добавление валюты пользователю
   */
  def addCurrency(userId: Long, amount: Long): Future[Long] = {
    val action = for {
      userOpt <- users.filter(_.id === userId).result.headOption
      result <- userOpt match {
        case Some(user) =>
          val newCurrency = user.currency + amount
          users.filter(_.id === userId).map(_.currency).update(newCurrency).map(_ => newCurrency)
        case None => DBIO.failed(new Exception(s"User $userId not found"))
      }
    } yield result
    
    db.run(action)
  }
  
  /**
   * Добавление предмета в коллекцию пользователя
   */
  def addToCollection(userId: Long, itemId: Long): Future[Boolean] = {
    val action = for {
      existingOpt <- userCollections.filter(uc => uc.userId === userId && uc.itemId === itemId).result.headOption
      isNew <- existingOpt match {
        case Some(existing) =>
          userCollections.filter(_.id === existing.id).map(_.quantity).update(existing.quantity + 1).map(_ => false)
        case None =>
          (userCollections += UserCollection(0, userId, itemId, 1)).map(_ => true)
      }
    } yield isNew
    
    db.run(action)
  }
  
  /**
   * Получение коллекции пользователя
   */
  def getUserCollection(userId: Long): Future[List[UserCollection]] = {
    db.run(userCollections.filter(_.userId === userId).result).map(_.toList)
  }
  
  /**
   * Добавление записи в историю pulls
   */
  def addPullHistory(
    userId: Long,
    itemId: Long,
    rarity: Rarity.Rarity,
    bannerType: String,
    pityCounter: Int
  ): Future[Unit] = {
    val history = PullHistory(0, userId, itemId, rarity, bannerType, LocalDateTime.now(), pityCounter)
    db.run(pullHistories += history).map(_ => ())
  }
  
  /**
   * Получение истории pulls пользователя
   */
  def getUserPullHistory(userId: Long, limit: Int = 100): Future[List[PullHistory]] = {
    db.run(pullHistories.filter(_.userId === userId).sortBy(_.pulledAt.desc).take(limit).result).map(_.toList)
  }
  
  /**
   * Получение текущего pity счетчика пользователя
   */
  def getCurrentPityCounter(userId: Long): Future[Int] = {
    db.run(pullHistories.filter(_.userId === userId).sortBy(_.pulledAt.desc).map(_.pityCounter).result.headOption).map(_.getOrElse(0))
  }
  
  /**
   * Расчет статистики пользователя
   */
  def calculateUserStats(userId: Long): Future[UserStats] = {
    val qHistories = pullHistories.filter(_.userId === userId)
    val qCollections = userCollections.filter(_.userId === userId)
    
    val statsAction = for {
      totalPulls <- qHistories.length.result
      legendaryCount <- qHistories.filter(_.rarity === Rarity.LEGENDARY).length.result
      epicCount <- qHistories.filter(_.rarity === Rarity.EPIC).length.result
      rareCount <- qHistories.filter(_.rarity === Rarity.RARE).length.result
      commonCount <- qHistories.filter(_.rarity === Rarity.COMMON).length.result
      uniqueItems <- qCollections.length.result
      // Sum of quantities might be tricky in Slick if not supported directly, fetch list and sum in Scala for now or use sum aggregator
      collectionItems <- qCollections.map(_.quantity).result
    } yield {
      val totalItems = collectionItems.sum
      val avgPullsPerLegendary = if (legendaryCount > 0) {
        totalPulls.toDouble / legendaryCount.toDouble
      } else 0.0
      
      UserStats(
        totalPulls = totalPulls,
        legendaryCount = legendaryCount,
        epicCount = epicCount,
        rareCount = rareCount,
        commonCount = commonCount,
        uniqueItems = uniqueItems,
        totalItems = totalItems,
        averagePullsPerLegendary = avgPullsPerLegendary
      )
    }
    
    db.run(statsAction)
  }
  
  /**
   * Получение всех пользователей (для админки)
   */
  def getAllUsers(): Future[List[User]] = {
    db.run(users.sortBy(_.id).result).map(_.toList)
  }

  /**
   * Обновление роли пользователя
   */
  def updateUserRole(userId: Long, newRole: UserRole.UserRole): Future[Boolean] = {
    db.run(users.filter(_.id === userId).map(_.role).update(newRole)).map(_ > 0)
  }

  /**
   * Установка валюты пользователю (Admin)
   */
  def setUserCurrency(userId: Long, amount: Long): Future[Long] = {
    db.run(users.filter(_.id === userId).map(_.currency).update(amount)).map(_ => amount)
  }

  /**
   * Обновление инвентаря (Admin) - теперь добавляет количество
   */
  def updateInventory(userId: Long, itemId: Long, quantity: Int): Future[Boolean] = {
    if (quantity == 0) return Future.successful(true)
    
    val action = for {
      existingOpt <- userCollections.filter(uc => uc.userId === userId && uc.itemId === itemId).result.headOption
      result <- existingOpt match {
        case Some(existing) =>
          val newQuantity = existing.quantity + quantity
          userCollections.filter(_.id === existing.id).map(_.quantity).update(newQuantity).map(_ => true)
        case None =>
          if (quantity > 0) {
            (userCollections += UserCollection(0, userId, itemId, quantity)).map(_ => true)
          } else {
            DBIO.successful(false)
          }
      }
    } yield result
    
    db.run(action)
  }
  
  /**
   * Проверка и установка кулдауна для игры
   * @return true если действие разрешено, false если кулдаун еще не прошел
   */
  def checkAndSetGameCooldown(userId: Long, gameType: String, cooldownSeconds: Int): Boolean = {
    val now = LocalDateTime.now()
    val key = (userId, gameType)
    
    gameCooldowns.get(key) match {
      case Some(lastClaimed) if now.isBefore(lastClaimed.plusSeconds(cooldownSeconds)) =>
        false
      case _ =>
        gameCooldowns += (key -> now)
        true
    }
  }
  
  /**
   * Оптимизированная обработка gacha pull (Batch operations + Transaction)
   */
  def processGachaPull(
    userId: Long,
    pulls: List[(Item, Int)],
    bannerType: String,
    cost: Long,
    xpReward: Long
  ): Future[(List[PullResult], Long, Int, Int, Long, Boolean)] = {
    
    val itemIds = pulls.map(_._1.id).distinct
    
    val action = for {
      // 1. Fetch User
      user <- users.filter(_.id === userId).result.head
      
      // 2. Fetch Existing Collection Items
      existingCollection <- userCollections.filter(uc => uc.userId === userId && uc.itemId.inSet(itemIds)).result
      
      // 3. Calculate Updates
      existingMap = existingCollection.map(uc => uc.itemId -> uc).toMap
      
      // Aggregate pulls by itemId
      pullCounts = pulls.groupMapReduce(_._1.id)(_ => 1)(_ + _)
      
      // Prepare Updates for existing items
      updates = pullCounts.flatMap { case (itemId, count) =>
        existingMap.get(itemId).map { existing =>
          userCollections.filter(_.id === existing.id).map(_.quantity).update(existing.quantity + count)
        }
      }
      
      // Prepare Inserts for new items
      newItems = pullCounts.filterNot(p => existingMap.contains(p._1)).map { case (itemId, count) =>
        UserCollection(0, userId, itemId, count)
      }
      
      inserts = if (newItems.nonEmpty) (userCollections ++= newItems) else DBIO.successful(Option(0))
      
      // 4. Execute Collection Updates
      _ <- DBIO.sequence(updates)
      _ <- inserts
      
      // 5. Insert History (Batch)
      historyEntries = pulls.map { case (item, pity) =>
        PullHistory(0, userId, item.id, item.rarity, bannerType, LocalDateTime.now(), pity)
      }
      _ <- pullHistories ++= historyEntries
      
      // 6. Update User (Currency, XP, Level)
      newCurrency = user.currency - cost
      (newLevel, newXp, leveledUp) = calculateNewLevel(user.level, user.xp, xpReward)
      _ <- users.filter(_.id === userId).map(u => (u.currency, u.level, u.xp)).update((newCurrency, newLevel, newXp))
      
    } yield {
      // Construct Results with correct isNew logic
      var seenIds = existingMap.keySet
      val results = pulls.map { case (item, pity) =>
        val isNew = !seenIds.contains(item.id)
        if (isNew) seenIds += item.id
        PullResult(item, isNew, pity)
      }
      
      (results, newCurrency, pulls.last._2, newLevel, newXp, leveledUp)
    }
    
    db.run(action.transactionally)
  }

  private def calculateNewLevel(currentLevel: Int, currentXp: Long, xpReward: Long): (Int, Long, Boolean) = {
    var lvl = currentLevel
    var xp = currentXp + xpReward
    var leveledUp = false
    var req = lvl * 1000L
    
    while (xp >= req) {
      xp -= req
      lvl += 1
      req = lvl * 1000L
      leveledUp = true
    }
    (lvl, xp, leveledUp)
  }

  /**
   * Сброс статистики пользователя (Admin)
   */
  def resetUser(userId: Long): Future[Boolean] = {
    val action = for {
      // 1. Reset User stats
      _ <- users.filter(_.id === userId).map(u => (u.currency, u.level, u.xp)).update((1600, 1, 0))
      // 2. Delete Collection
      _ <- userCollections.filter(_.userId === userId).delete
      // 3. Delete Pull History
      _ <- pullHistories.filter(_.userId === userId).delete
    } yield true

    db.run(action.transactionally)
  }

  /**
   * Очистка таблицы лидеров (Admin)
   */
  def clearLeaderboard(): Future[Boolean] = {
    db.run(gameScores.delete).map(_ => true)
  }
}
