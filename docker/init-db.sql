-- Инициализация базы данных для Gacha Simulator

-- Таблица пользователей
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) DEFAULT 'USER',
    currency BIGINT DEFAULT 1600,
    level INT DEFAULT 1,
    xp BIGINT DEFAULT 0,
    is_verified BOOLEAN DEFAULT false,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_login TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Таблица рекордов игр
CREATE TABLE IF NOT EXISTS game_scores (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    game_type VARCHAR(50) NOT NULL,
    score INT NOT NULL,
    played_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Таблица предметов в игре
CREATE TABLE IF NOT EXISTS items (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    rarity VARCHAR(20) NOT NULL, -- COMMON, RARE, EPIC, LEGENDARY
    item_type VARCHAR(50) NOT NULL, -- CHARACTER, WEAPON, ARTIFACT, etc.
    image_url VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Таблица коллекции пользователя (инвентарь)
CREATE TABLE IF NOT EXISTS user_collection (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    item_id BIGINT REFERENCES items(id) ON DELETE CASCADE,
    quantity INT DEFAULT 1,
    first_obtained_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, item_id)
);

-- Таблица истории pulls
CREATE TABLE IF NOT EXISTS pull_history (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    item_id BIGINT REFERENCES items(id) ON DELETE CASCADE,
    rarity VARCHAR(20) NOT NULL,
    banner_type VARCHAR(50) DEFAULT 'standard',
    pulled_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    pity_counter INT DEFAULT 0 -- Счетчик для pity системы
);

-- Таблица баннеров (event gacha)
CREATE TABLE IF NOT EXISTS banners (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    banner_type VARCHAR(50) DEFAULT 'standard',
    start_date TIMESTAMP NOT NULL,
    end_date TIMESTAMP NOT NULL,
    featured_item_ids BIGINT[], -- Массив ID предметов с повышенным шансом
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Таблица ежедневных наград
CREATE TABLE IF NOT EXISTS daily_rewards (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    last_claimed_date DATE,
    streak_days INT DEFAULT 0,
    UNIQUE(user_id)
);

-- Индексы для оптимизации
CREATE INDEX idx_user_collection_user_id ON user_collection(user_id);
CREATE INDEX idx_pull_history_user_id ON pull_history(user_id);
CREATE INDEX idx_pull_history_user_rarity ON pull_history(user_id, rarity);
CREATE INDEX idx_items_rarity ON items(rarity);
CREATE INDEX idx_banners_active ON banners(is_active);

-- Вставка тестовых предметов
INSERT INTO items (name, description, rarity, item_type, image_url) VALUES
-- Legendary (SSR)
('Dragon Slayer Sword', 'Legendary weapon forged in dragon fire', 'LEGENDARY', 'WEAPON', '/images/weapons/dragon_slayer.png'),
('Phoenix Feather', 'Rare artifact of resurrection', 'LEGENDARY', 'ARTIFACT', '/images/artifacts/phoenix_feather.png'),
('Celestial Knight', 'Elite warrior from the heavens', 'LEGENDARY', 'CHARACTER', '/images/characters/celestial_knight.png'),

-- Epic (SR)
('Thunder Blade', 'Sword infused with lightning', 'EPIC', 'WEAPON', '/images/weapons/thunder_blade.png'),
('Shadow Cloak', 'Grants stealth abilities', 'EPIC', 'ARTIFACT', '/images/artifacts/shadow_cloak.png'),
('Fire Mage', 'Master of flame magic', 'EPIC', 'CHARACTER', '/images/characters/fire_mage.png'),
('Ice Shield', 'Defensive artifact of ice', 'EPIC', 'ARTIFACT', '/images/artifacts/ice_shield.png'),

-- Rare (R)
('Steel Sword', 'Reliable weapon for warriors', 'RARE', 'WEAPON', '/images/weapons/steel_sword.png'),
('Healing Potion', 'Restores health', 'RARE', 'CONSUMABLE', '/images/consumables/healing_potion.png'),
('Forest Ranger', 'Skilled archer', 'RARE', 'CHARACTER', '/images/characters/forest_ranger.png'),
('Lucky Charm', 'Increases drop rates', 'RARE', 'ARTIFACT', '/images/artifacts/lucky_charm.png'),

-- Common (N)
('Wooden Sword', 'Basic training weapon', 'COMMON', 'WEAPON', '/images/weapons/wooden_sword.png'),
('Leather Armor', 'Basic protection', 'COMMON', 'ARMOR', '/images/armor/leather_armor.png'),
('Novice Adventurer', 'Starting character', 'COMMON', 'CHARACTER', '/images/characters/novice.png'),
('Bread', 'Simple food item', 'COMMON', 'CONSUMABLE', '/images/consumables/bread.png'),
('Health Potion', 'Small healing effect', 'COMMON', 'CONSUMABLE', '/images/consumables/health_potion.png');

-- Вставка тестового пользователя
INSERT INTO users (username, email, currency) VALUES
('TestPlayer', 'test@gacha.com', 5000);

-- Вставка стандартного баннера
INSERT INTO banners (name, description, banner_type, start_date, end_date, is_active) VALUES
('Standard Banner', 'Permanent banner with all items', 'standard', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '100 years', true);

COMMIT;
