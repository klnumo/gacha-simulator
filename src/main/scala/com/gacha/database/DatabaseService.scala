package com.gacha.database

import slick.jdbc.PostgresProfile.api._
import scala.concurrent.{ExecutionContext, Future}
import com.gacha.database.Tables._
import com.gacha.models._
import java.time.LocalDateTime

class DatabaseService(implicit ec: ExecutionContext) {
  val db = Database.forConfig("database")

  def init(): Future[Unit] = {
    // Create tables if they don't exist
    val schema = users.schema ++ items.schema ++ userCollections.schema ++ pullHistories.schema ++ gameScores.schema
    db.run(schema.createIfNotExists).flatMap { _ =>
      // Check if items exist, if not, populate them
      db.run(items.length.result).flatMap { count =>
        if (count == 0) {
          populateInitialItems()
        } else {
          Future.successful(())
        }
      }
    }
  }

  private def populateInitialItems(): Future[Unit] = {
    val initialItems = Seq(
      Item(0, "Dragon Slayer Sword", "Legendary weapon forged in dragon fire", Rarity.LEGENDARY, ItemType.WEAPON, "/images/weapons/dragon_slayer.png"),
      Item(0, "Phoenix Feather", "Rare artifact of resurrection", Rarity.LEGENDARY, ItemType.ARTIFACT, "/images/artifacts/phoenix_feather.png"),
      Item(0, "Celestial Knight", "Elite warrior from the heavens", Rarity.LEGENDARY, ItemType.CHARACTER, "/images/characters/celestial_knight.png"),
      
      Item(0, "Thunder Blade", "Sword infused with lightning", Rarity.EPIC, ItemType.WEAPON, "/images/weapons/thunder_blade.png"),
      Item(0, "Shadow Cloak", "Grants stealth abilities", Rarity.EPIC, ItemType.ARTIFACT, "/images/artifacts/shadow_cloak.png"),
      Item(0, "Fire Mage", "Master of flame magic", Rarity.EPIC, ItemType.CHARACTER, "/images/characters/fire_mage.png"),
      Item(0, "Ice Shield", "Defensive artifact of ice", Rarity.EPIC, ItemType.ARTIFACT, "/images/artifacts/ice_shield.png"),
      
      Item(0, "Steel Sword", "Reliable weapon for warriors", Rarity.RARE, ItemType.WEAPON, "/images/weapons/steel_sword.png"),
      Item(0, "Healing Potion", "Restores health", Rarity.RARE, ItemType.CONSUMABLE, "/images/consumables/healing_potion.png"),
      Item(0, "Forest Ranger", "Skilled archer", Rarity.RARE, ItemType.CHARACTER, "/images/characters/forest_ranger.png"),
      Item(0, "Lucky Charm", "Increases drop rates", Rarity.RARE, ItemType.ARTIFACT, "/images/artifacts/lucky_charm.png"),
      
      Item(0, "Wooden Sword", "Basic training weapon", Rarity.COMMON, ItemType.WEAPON, "/images/weapons/wooden_sword.png"),
      Item(0, "Leather Armor", "Basic protection", Rarity.COMMON, ItemType.ARMOR, "/images/armor/leather_armor.png"),
      Item(0, "Novice Adventurer", "Starting character", Rarity.COMMON, ItemType.CHARACTER, "/images/characters/novice.png"),
      Item(0, "Bread", "Simple food item", Rarity.COMMON, ItemType.CONSUMABLE, "/images/consumables/bread.png"),
      Item(0, "Health Potion", "Small healing effect", Rarity.COMMON, ItemType.CONSUMABLE, "/images/consumables/health_potion.png")
    )
    
    db.run(items ++= initialItems).map(_ => ())
  }
}
