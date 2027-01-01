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

const manager = read("src/main/java/org/alku/life_contract/events/WorldEventManager.java");
const payload = read("src/main/java/org/alku/life_contract/events/EventSyncPayload.java");
const hud = read("src/main/java/org/alku/life_contract/client/EventHUD.java");
const bubbles = read("src/main/java/org/alku/life_contract/client/SafeBubbleRenderer.java");
const events = read("src/main/java/org/alku/life_contract/events/GameEventManager.java");
const network = read("src/main/java/org/alku/life_contract/NetworkHandler.java");
const client = read("src/main/java/org/alku/life_contract/ClientDataStorage.java");
const commands = read("src/main/java/org/alku/life_contract/ContractCommands.java");

// 事件节奏：净化裂隙第 9 分钟、剩 3 人进入终局过载
requireText(manager, "PURIFICATION_RIFT_MINUTE = 9", "purification rift timing");
requireText(manager, "ENDGAME_PLAYER_COUNT = 3", "endgame overload player threshold");
requireText(manager, "SAFE_BUBBLE_COUNT = 3", "safe bubble count");
requireText(manager, "SAFE_BUBBLE_RADIUS = 15.0D", "safe bubble radius");
requireText(manager, "ENDGAME_BORDER_DAMAGE_MULTIPLIER = 2.0D", "border damage multiplier");

// 固定时间点事件每局只触发一次
requireText(manager, "private static boolean purificationRiftScheduled;", "rift one-shot flag");

// 终局过载重写世界边界伤害
requireText(manager, "event.getSource().is(DamageTypes.OUTSIDE_BORDER)", "border damage source check");
requireText(manager, "event.setAmount(event.getAmount() * (float) ENDGAME_BORDER_DAMAGE_MULTIPLIER)",
  "border damage scaling");

// 净化裂隙：泡内持续给予生命回复与饱和
requireText(manager, "refreshBubbleEffect(player, MobEffects.REGENERATION, 1)", "bubble regeneration");
requireText(manager, "refreshBubbleEffect(player, MobEffects.SATURATION, 2)", "bubble saturation");

// 孢潮推进、孢子雨与「缓慢感染」效果已经移除，别被加回来
for (const removed of ["sporeSurge", "SporeSurge", "SPORE_SURGE", "spore_surge", "孢潮推进", "sporeRain", "SPORE_RAIN", "孢子雨", "SLOW_INFECTION", "slow_infection"]) {
  for (const [name, source] of [["WorldEventManager", manager], ["EventSyncPayload", payload],
                                ["EventHUD", hud], ["ClientDataStorage", client], ["ContractCommands", commands]]) {
    if (source.includes(removed)) {
      throw new Error(name + " still references the removed feature: " + removed);
    }
  }
}

const bounty = read("src/main/java/org/alku/life_contract/events/ScavengerBounty.java");
const map = read("src/main/java/org/alku/life_contract/client/XaeroBorderOverlayRenderer.java");
requireText(bounty, "DURATION_TICKS = 5 * 60 * 20", "five-minute bounty");
requireText(bounty, "HEALTH_REWARD = 10.0", "ten health points");
for (const effect of ["GLOWING, 0", "MOVEMENT_SPEED, 1", "DAMAGE_RESISTANCE, 0"]) {
  requireText(bounty, "refresh(target, MobEffects." + effect, "bounty effect");
}
requireText(manager, "ScavengerBounty.reward(killer)", "bounty payout");
requireText(manager, "bounty.targetId.equals(victim.getUUID())", "only the marked death pays");
requireText(payload, "buf.writeBlockPos(target.position())", "bounty coordinates");
requireText(map, "drawBounty(graphics", "bounty minimap icon");
requireText(commands, "WorldEventManager.triggerBounty()", "bounty command");

// 同步与 UI 接线
requireText(payload, 'NetworkHandler.type("event_status")', "event payload id");
requireText(network, "EventSyncPayload.STREAM_CODEC", "event payload registration");
requireText(hud, "public static void update(EventSyncPayload payload)", "client event state update");
requireText(network, "EventHUD.update(payload)", "event payload handler wiring");
requireText(client, "setEventData(", "client event data setter");
requireText(client, "getBubblePositions()", "client bubble positions");
requireText(bubbles, "RenderLevelStageEvent", "safe bubble world rendering");
requireText(bubbles, "ClientDataStorage.isPurificationRiftActive()", "bubble render gate");

// 对局生命周期挂接
requireText(events, "WorldEventManager.startGame(gameLevel", "event manager start hook");
requireText(events, "WorldEventManager.reset()", "event manager reset hook");

// 管理指令
requireText(commands, 'Commands.literal("event")', "event command root");
requireText(commands, "WorldEventManager.forceTriggerPurificationRift(level)", "force trigger command");
requireText(commands, "WorldEventManager.stopPurificationRift()", "stop event command");

console.log("World event verification passed.");
