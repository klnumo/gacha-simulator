package com.gacha.database

import com.gacha.models._
import slick.jdbc.PostgresProfile.api._
import java.time.LocalDateTime
import java.sql.Timestamp

object Tables {
  
  implicit val localDateTimeMapper = MappedColumnType.base[LocalDateTime, Timestamp](
    dt => Timestamp.valueOf(dt),
    ts => ts.toLocalDateTime
  )

  implicit val rarityMapper = MappedColumnType.base[Rarity.Rarity, String](
    e => e.toString,
    s => Rarity.fromString(s)
  )

  implicit val itemTypeMapper = MappedColumnType.base[ItemType.ItemType, String](
    e => e.toString,
    s => ItemType.fromString(s)
  )

  implicit val userRoleMapper = MappedColumnType.base[UserRole.UserRole, String](
    e => e.toString,
    s => UserRole.fromString(s)
  )

  class Users(tag: Tag) extends Table[User](tag, "users") {
    def id = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def username = column[String]("username", O.Unique)
    def email = column[String]("email", O.Unique)
    def passwordHash = column[String]("password_hash") // Note: init-db.sql might need update if column name differs
    def role = column[UserRole.UserRole]("role")
    def currency = column[Long]("currency")
    def level = column[Int]("level", O.Default(1))
    def xp = column[Long]("xp", O.Default(0L))
    def isVerified = column[Boolean]("is_verified", O.Default(false))
    def createdAt = column[LocalDateTime]("created_at")
    def lastLogin = column[LocalDateTime]("last_login")

    def * = (id, username, email, passwordHash, role, currency, level, xp, isVerified, createdAt, lastLogin) <> (User.tupled, User.unapply)
  }
  val users = TableQuery[Users]

  class Items(tag: Tag) extends Table[Item](tag, "items") {
    def id = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def name = column[String]("name")
    def description = column[String]("description")
    def rarity = column[Rarity.Rarity]("rarity")
    def itemType = column[ItemType.ItemType]("item_type")
    def imageUrl = column[String]("image_url")
    def createdAt = column[LocalDateTime]("created_at")

    def * = (id, name, description, rarity, itemType, imageUrl, createdAt) <> (Item.tupled, Item.unapply)
  }
  val items = TableQuery[Items]

  class UserCollections(tag: Tag) extends Table[UserCollection](tag, "user_collection") {
    def id = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def userId = column[Long]("user_id")
    def itemId = column[Long]("item_id")
    def quantity = column[Int]("quantity")
    def firstObtainedAt = column[LocalDateTime]("first_obtained_at")

    def * = (id, userId, itemId, quantity, firstObtainedAt) <> (UserCollection.tupled, UserCollection.unapply)
    
    def user = foreignKey("fk_collection_user", userId, users)(_.id, onDelete = ForeignKeyAction.Cascade)
    def item = foreignKey("fk_collection_item", itemId, items)(_.id, onDelete = ForeignKeyAction.Cascade)
  }
  val userCollections = TableQuery[UserCollections]

  class PullHistories(tag: Tag) extends Table[PullHistory](tag, "pull_history") {
    def id = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def userId = column[Long]("user_id")
    def itemId = column[Long]("item_id")
    def rarity = column[Rarity.Rarity]("rarity")
    def bannerType = column[String]("banner_type")
    def pulledAt = column[LocalDateTime]("pulled_at")
    def pityCounter = column[Int]("pity_counter")

    def * = (id, userId, itemId, rarity, bannerType, pulledAt, pityCounter) <> (PullHistory.tupled, PullHistory.unapply)

    def user = foreignKey("fk_history_user", userId, users)(_.id, onDelete = ForeignKeyAction.Cascade)
    def item = foreignKey("fk_history_item", itemId, items)(_.id, onDelete = ForeignKeyAction.Cascade)
  }
  val pullHistories = TableQuery[PullHistories]

  // New table for Game Scores (Leaderboards)
  case class GameScore(id: Long, userId: Long, gameType: String, score: Int, playedAt: LocalDateTime)

  class GameScores(tag: Tag) extends Table[GameScore](tag, "game_scores") {
    def id = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def userId = column[Long]("user_id")
    def gameType = column[String]("game_type")
    def score = column[Int]("score")
    def playedAt = column[LocalDateTime]("played_at")

    def * = (id, userId, gameType, score, playedAt) <> (GameScore.tupled, GameScore.unapply)
    
    def user = foreignKey("fk_score_user", userId, users)(_.id, onDelete = ForeignKeyAction.Cascade)
  }
  val gameScores = TableQuery[GameScores]
}
