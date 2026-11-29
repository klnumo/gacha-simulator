package com.gacha

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import com.gacha.models._
import com.gacha.services.GachaService

class GachaServiceTest extends AnyFlatSpec with Matchers {
  
  val testItems: List[Item] = List(
    Item(1, "Legendary Item", "Test", Rarity.LEGENDARY, ItemType.WEAPON, ""),
    Item(2, "Epic Item", "Test", Rarity.EPIC, ItemType.WEAPON, ""),
    Item(3, "Rare Item", "Test", Rarity.RARE, ItemType.WEAPON, ""),
    Item(4, "Common Item", "Test", Rarity.COMMON, ItemType.WEAPON, "")
  )
  
  val gachaService = new GachaService(testItems, pityEnabled = true, guaranteedLegendaryAt = 90)
  
  "GachaService" should "perform single pull" in {
    val (item, pityCounter, _) = gachaService.performSinglePull(0)
    
    item should not be null
    pityCounter should be > 0
  }
  
  it should "guarantee legendary at pity limit" in {
    val (item, pityCounter, wasPityTrigger) = gachaService.performSinglePull(89)
    
    item.rarity shouldBe Rarity.LEGENDARY
    pityCounter shouldBe 0
    wasPityTrigger shouldBe true
  }
  
  it should "calculate correct cost" in {
    gachaService.calculateCost(1) shouldBe 160
    gachaService.calculateCost(10) shouldBe 1600
  }
  
  it should "simulate pulls with approximately correct probabilities" in {
    val simulation = gachaService.simulatePulls(10000)
    
    val legendaryCount = simulation.getOrElse(Rarity.LEGENDARY, 0)
    val epicCount = simulation.getOrElse(Rarity.EPIC, 0)
    
    // Проверяем, что вероятности примерно соответствуют ожидаемым
    // (с учетом pity системы legendary должно быть больше 1%)
    legendaryCount should be > 50 // минимум 0.5%
    epicCount should be > 300 // минимум 3%
  }
}
