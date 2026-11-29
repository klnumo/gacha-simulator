package com.gacha.services

import com.gacha.models._
import scala.util.Random

/**
 * Сервис для выполнения gacha pulls с учетом вероятностей и pity системы
 */
class GachaService(
  itemPool: List[Item],
  pityEnabled: Boolean = true,
  guaranteedLegendaryAt: Int = 90,
  softPityStart: Int = 75
) {
  
  private val random = new Random()
  
  /**
   * Выполняет один pull
   * @param pityCounter текущий счетчик pity
   * @return выбранный предмет и обновленный счетчик pity
   */
  def performSinglePull(pityCounter: Int): (Item, Int, Boolean) = {
    val newPityCounter = pityCounter + 1
    
    // Проверка гарантированного legendary
    if (pityEnabled && newPityCounter >= guaranteedLegendaryAt) {
      val legendaryItem = selectItemByRarity(Rarity.LEGENDARY)
      return (legendaryItem, 0, true) // Сброс pity, триггер pity
    }
    
    // Расчет вероятности с учетом soft pity
    val adjustedProbability = if (pityEnabled && newPityCounter >= softPityStart) {
      calculateSoftPityProbability(newPityCounter)
    } else {
      1.0 // Стандартная вероятность legendary (1%)
    }
    
    val rarity = determineRarity(adjustedProbability)
    val item = selectItemByRarity(rarity)
    
    // Сброс pity счетчика если выпал legendary
    val finalPityCounter = if (rarity == Rarity.LEGENDARY) 0 else newPityCounter
    
    (item, finalPityCounter, false)
  }
  
  /**
   * Выполняет несколько pulls (1 или 10)
   * Возвращает список пар (Предмет, Pity после этого предмета)
   */
  def performMultiplePulls(count: Int, initialPityCounter: Int): List[(Item, Int)] = {
    var currentPity = initialPityCounter
    (1 to count).map { _ =>
      val (item, newPity, _) = performSinglePull(currentPity)
      currentPity = newPity
      (item, newPity)
    }.toList
  }
  
  /**
   * Определяет редкость на основе вероятностей
   */
  private def determineRarity(legendaryBoost: Double = 1.0): Rarity.Rarity = {
    val roll = random.nextDouble() * 100.0
    
    val legendaryChance = Rarity.probability(Rarity.LEGENDARY) * legendaryBoost
    val epicChance = Rarity.probability(Rarity.EPIC)
    val rareChance = Rarity.probability(Rarity.RARE)
    
    if (roll < legendaryChance) {
      Rarity.LEGENDARY
    } else if (roll < legendaryChance + epicChance) {
      Rarity.EPIC
    } else if (roll < legendaryChance + epicChance + rareChance) {
      Rarity.RARE
    } else {
      Rarity.COMMON
    }
  }
  
  /**
   * Выбирает случайный предмет указанной редкости
   */
  private def selectItemByRarity(rarity: Rarity.Rarity): Item = {
    val itemsOfRarity = itemPool.filter(_.rarity == rarity)
    
    if (itemsOfRarity.isEmpty) {
      // Fallback на common если предметов нужной редкости нет
      itemPool.filter(_.rarity == Rarity.COMMON).headOption.getOrElse(itemPool.head)
    } else {
      itemsOfRarity(random.nextInt(itemsOfRarity.length))
    }
  }
  
  /**
   * Расчет увеличенной вероятности для soft pity
   * Линейно увеличивается от softPityStart до guaranteedLegendaryAt
   */
  private def calculateSoftPityProbability(pityCounter: Int): Double = {
    val baseProbability = 1.0
    val maxBoost = 10.0 // 10x увеличение к гарантированному pull
    
    val progress = (pityCounter - softPityStart).toDouble / (guaranteedLegendaryAt - softPityStart).toDouble
    val boost = 1.0 + (maxBoost - 1.0) * progress
    
    baseProbability * boost
  }
  
  /**
   * Расчет стоимости pull'а
   */
  def calculateCost(count: Int): Long = count match {
    case 1 => 160
    case 10 => 1600
    case _ => count * 160L
  }
  
  /**
   * Симуляция множественных pulls для анализа (для тестирования)
   */
  def simulatePulls(totalPulls: Int): Map[Rarity.Rarity, Int] = {
    var pityCounter = 0
    val results = (1 to totalPulls).map { _ =>
      val (item, newPity, _) = performSinglePull(pityCounter)
      pityCounter = newPity
      item.rarity
    }
    
    results.groupBy(identity).view.mapValues(_.size).toMap
  }
}

object GachaService {
  /**
   * Создает GachaService с настройками по умолчанию
   */
  def apply(items: List[Item]): GachaService = 
    new GachaService(items, pityEnabled = true, guaranteedLegendaryAt = 90, softPityStart = 75)
}
