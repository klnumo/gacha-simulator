package com.gacha.models

import java.time.LocalDateTime

// Перечисление редкости предметов
object Rarity extends Enumeration {
  type Rarity = Value
  val COMMON, RARE, EPIC, LEGENDARY = Value
  
  def probability(rarity: Rarity): Double = rarity match {
    case COMMON => 74.0
    case RARE => 20.0
    case EPIC => 5.0
    case LEGENDARY => 1.0
  }
  
  def fromString(s: String): Rarity = s.toUpperCase match {
    case "COMMON" => COMMON
    case "RARE" => RARE
    case "EPIC" => EPIC
    case "LEGENDARY" => LEGENDARY
    case _ => COMMON
  }
}

// Перечисление типов предметов
object ItemType extends Enumeration {
  type ItemType = Value
  val CHARACTER, WEAPON, ARMOR, ARTIFACT, CONSUMABLE = Value
  
  def fromString(s: String): ItemType = s.toUpperCase match {
    case "CHARACTER" => CHARACTER
    case "WEAPON" => WEAPON
    case "ARMOR" => ARMOR
    case "ARTIFACT" => ARTIFACT
    case "CONSUMABLE" => CONSUMABLE
    case _ => CONSUMABLE
  }
}

// Перечисление ролей пользователей
object UserRole extends Enumeration {
  type UserRole = Value
  val USER, ADMIN = Value
  
  def fromString(s: String): UserRole = s.toUpperCase match {
    case "ADMIN" => ADMIN
    case _ => USER
  }
}

// Модель предмета
case class Item(
  id: Long,
  name: String,
  description: String,
  rarity: Rarity.Rarity,
  itemType: ItemType.ItemType,
  imageUrl: String,
  createdAt: LocalDateTime = LocalDateTime.now()
)

// Модель пользователя
case class User(
  id: Long,
  username: String,
  email: String,
  passwordHash: String,
  role: UserRole.UserRole,
  currency: Long,
  level: Int = 1,
  xp: Long = 0,
  isVerified: Boolean = false,
  createdAt: LocalDateTime = LocalDateTime.now(),
  lastLogin: LocalDateTime = LocalDateTime.now()
)

// Модель записи коллекции пользователя
case class UserCollection(
  id: Long,
  userId: Long,
  itemId: Long,
  quantity: Int,
  firstObtainedAt: LocalDateTime = LocalDateTime.now()
)

// Модель истории pull'ов
case class PullHistory(
  id: Long,
  userId: Long,
  itemId: Long,
  rarity: Rarity.Rarity,
  bannerType: String,
  pulledAt: LocalDateTime = LocalDateTime.now(),
  pityCounter: Int
)

// Модель баннера
case class Banner(
  id: Long,
  name: String,
  description: String,
  bannerType: String,
  startDate: LocalDateTime,
  endDate: LocalDateTime,
  featuredItemIds: List[Long],
  isActive: Boolean,
  createdAt: LocalDateTime = LocalDateTime.now()
)

// Модель результата pull'а
case class PullResult(
  item: Item,
  isNew: Boolean,
  pityCounter: Int,
  wasPityTrigger: Boolean = false
)

// Модель записи в таблице лидеров
case class LeaderboardEntry(
  username: String,
  score: Int,
  date: String
)

// Модель статистики пользователя
case class UserStats(
  totalPulls: Int,
  legendaryCount: Int,
  epicCount: Int,
  rareCount: Int,
  commonCount: Int,
  uniqueItems: Int,
  totalItems: Int,
  averagePullsPerLegendary: Double
)
