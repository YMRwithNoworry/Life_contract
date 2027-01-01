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

const source = "src/main/java/org/alku/life_contract/";
const compat = read(source + "compat/CaerulaArborCompat.java");
const game = read(source + "events/GameEventManager.java");
const revive = read(source + "revive/ReviveTeammateSystem.java");
const condition = read(source + "accessory/AccessoryCondition.java");

for (const file of ["PlayerLivesSystem.java", "client/LifePointsHUD.java"]) {
  if (fs.existsSync(path.join(root, source, file))) throw new Error("Duplicate life system: " + file);
}
for (const text of ["setLifePoint", "resetLives", "LifeContractLives", "LivingDamageEvent.Pre"]) {
  if ([compat, game, revive, condition].some(body => body.includes(text))) {
    throw new Error("Life Contract must leave LP management to Caerula Arbor: " + text);
  }
}

requireText(compat, "CaerulaUtil$PlayerData", "native LP interface");
requireText(compat, 'getMethod("getLifePoint", Player.class)', "native LP reader");
requireText(game, "CaerulaArborCompat.getLifePoints(player)", "nameplate source");
requireText(condition, "CaerulaArborCompat.getLifePoints(player)", "accessory source");
requireText(condition, "lp >= 0 && lp <= 2", "exclude unavailable LP");
requireText(revive, "event.isCanceled()", "respect native death prevention");
requireText(revive, "GameEventManager.isPlayerPartOfGame(deadPlayer.getUUID())", "participant gate");
requireText(revive, "deadPlayer.setGameMode(GameType.SPECTATOR)", "elimination");
requireText(revive, "teammate.setGameMode(GameType.SURVIVAL)", "revival");
console.log("Caerula Arbor LP integration checks passed.");
