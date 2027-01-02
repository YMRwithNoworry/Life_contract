const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");

function read(relativePath) {
  return fs.readFileSync(path.join(root, relativePath), "utf8");
}

function requireText(source, text, label) {
  if (!source.includes(text)) {
    throw new Error(`${label}: missing ${text}`);
  }
}

const modClass = read("src/main/java/org/alku/life_contract/Life_contract.java");
const damage = read("src/main/java/org/alku/life_contract/PlayerDamageReduction.java");

// 玩家生命上限 40
requireText(modClass, "public static final double PLAYER_MAX_HEALTH = 40.0D;", "player max health constant");
requireText(modClass, "EntityAttributeModificationEvent event", "attribute modification listener");
requireText(modClass, "event.add(EntityType.PLAYER,", "player attribute override");
requireText(modClass, "Attributes.MAX_HEALTH,", "max health attribute target");

// 玩家挖掘速度 5.0 倍（原版 Player#getDigSpeed 末尾乘 BLOCK_BREAK_SPEED）
requireText(modClass, "public static final double PLAYER_BLOCK_BREAK_SPEED = 5.0D;",
  "player block break speed constant");
requireText(modClass, "Attributes.BLOCK_BREAK_SPEED,", "block break speed attribute target");
requireText(modClass, "PLAYER_BLOCK_BREAK_SPEED);", "block break speed attribute value");
requireText(modClass, "modEventBus.addListener(ModEvents::onEntityAttributeModification)",
  "attribute modification listener registration");

requireText(damage, "public static final float ENVIRONMENT_DAMAGE_MULTIPLIER = 0.4F;",
  "environment damage multiplier");
requireText(damage, "event.setNewDamage(event.getNewDamage() * ENVIRONMENT_DAMAGE_MULTIPLIER);",
  "environment damage scaling");

requireText(damage, "blockTaczDamage(LivingIncomingDamageEvent event)", "disabled damage source");
requireText(damage, '"tacz".equals(key.location().getNamespace())', "blocked damage type");
requireText(damage, "BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType())", "projectile registry check");
requireText(damage, "event.setCanceled(true)", "cancel disabled damage");
requireText(damage, "source.getEntity() instanceof LivingEntity", "full damage from mobs and players");

console.log("Player health and gun damage verification passed.");
