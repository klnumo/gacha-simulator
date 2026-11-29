package com.gacha.models

// DTO для создания пользователя
case class CreateUserRequest(
  username: String,
  email: String,
  password: String
)

// DTO для входа
case class LoginRequest(
  username: String,
  password: String
)

// DTO для добавления валюты
case class AddCurrencyRequest(
  amount: Long
)

// DTO для ответа с пользователем
case class UserResponse(
  id: Long,
  username: String,
  email: String,
  role: String,
  currency: Long,
  level: Int,
  xp: Long,
  nextLevelXp: Long
)

// DTO для награды за игру
case class GameRewardRequest(
  score: Int
)

// DTO для запроса pull'а
case class PullRequest(
  userId: Long,
  count: Int, // 1 или 10
  bannerType: String = "standard"
)

// DTO для ответа с результатами pull'а
case class PullResponse(
  results: List[PullResult],
  remainingCurrency: Long,
  currentPityCounter: Int,
  level: Int = 1,
  xp: Long = 0,
  leveledUp: Boolean = false
)

// DTO для статистики
case class StatsResponse(
  stats: UserStats,
  recentPulls: List[PullHistory]
)

// DTO для коллекции
case class CollectionResponse(
  items: List[CollectionItem]
)

case class CollectionItem(
  item: Item,
  quantity: Int,
  firstObtainedAt: String
)

// DTO для ошибок
case class ErrorResponse(
  error: String,
  message: String
)

// DTO для изменения роли
case class UpdateRoleRequest(
  role: String
)

// DTO для подтверждения email
case class VerifyEmailRequest(
  email: String,
  code: String
)

// DTO для изменения инвентаря (Admin)
case class UpdateInventoryRequest(
  itemId: Long,
  quantity: Int
)

// DTO для установки валюты (Admin)
case class SetCurrencyRequest(
  amount: Long
)
