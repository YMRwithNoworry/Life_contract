package org.alku.life_contract.mutation;
import net.neoforged.fml.common.EventBusSubscriber;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.minecraft.core.registries.BuiltInRegistries;
import org.alku.life_contract.*;
import org.alku.life_contract.follower.FollowerEvents;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = Life_contract.MODID)
public final class MutationCombatEvents {
 private static final String TEAM="LifeContractMutationTeam",APPLIED="LifeContractMutationStats";
 @SubscribeEvent public static void onJoin(EntityJoinLevelEvent e){if(e.getLevel().isClientSide||!(e.getEntity() instanceof Mob m)||m.getPersistentData().getBoolean(APPLIED))return;UUID team=resolveTeam(m);if(team==null||m.getServer()==null)return;MutationSavedData.TeamState s=MutationSavedData.get(m.getServer()).state(team);int armor=s.level(MutationNode.ARMOR);var armorAttr=m.getAttribute(Attributes.ARMOR);var healthAttr=m.getAttribute(Attributes.MAX_HEALTH);if(armor>0&&armorAttr!=null&&healthAttr!=null){armorAttr.setBaseValue(m.getAttributeValue(Attributes.ARMOR)+armor*2);healthAttr.setBaseValue(m.getAttributeValue(Attributes.MAX_HEALTH)*(1+armor*.2));m.setHealth(m.getMaxHealth());}m.getPersistentData().putBoolean(APPLIED,true);m.getPersistentData().putUUID(TEAM,team);}
 /** 「锋刃」各等级的攻击加成（常量数组，避免每次伤害事件都分配一个新数组）。 */
 private static final float[] BLADE_BONUS = {0.0F, 0.15F, 0.30F, 0.50F};

 @SubscribeEvent
 public static void onHurt(LivingDamageEvent.Pre e) {
  Entity a = e.getSource().getEntity();
  // 环境伤害没有来源实体，直接跳过，省掉一次队伍解析
  if (a == null || a instanceof Player || e.getEntity().getServer() == null) return;
  UUID team = resolveTeam(a);
  if (team == null) return;
  int lv = MutationSavedData.get(e.getEntity().getServer()).state(team).level(MutationNode.BLADE);
  if (lv <= 0 || lv >= BLADE_BONUS.length) return;
  e.setNewDamage(e.getNewDamage() * (1.0F + BLADE_BONUS[lv]));
 }
 /** 「标记」集火扫描的节流间隔：标记本身持续 200 tick，不必每一发子弹都扫一遍 64³ 范围。 */
 private static final long MARK_AGGRO_INTERVAL_TICKS = 10;
 private static final Map<UUID, Long> MARK_AGGRO_LAST_TICK = new HashMap<>();

 @SubscribeEvent
 public static void onPlayerAttack(LivingIncomingDamageEvent e) {
  if (!(e.getSource().getEntity() instanceof ServerPlayer p)) return;
  MutationSavedData.TeamState s = MutationService.state(p);
  if (s.level(MutationNode.MARK) == 0) return;

  long now = p.level().getGameTime();
  long last = MARK_AGGRO_LAST_TICK.getOrDefault(p.getUUID(), -1000L);
  if (now - last >= MARK_AGGRO_INTERVAL_TICKS) {
   MARK_AGGRO_LAST_TICK.put(p.getUUID(), now);
   UUID teamId = MutationService.teamId(p);
   for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, e.getEntity().getBoundingBox().inflate(32),
           mob -> teamOfMob(mob).equals(teamId))) {
    m.setTarget(e.getEntity());
   }
  }
  // 标记本身每次命中都要刷新，保证 10 秒内周围己方生物持续集火
  e.getEntity().getPersistentData().putLong("LifeContractMarkedUntil", now + 200);
 }

 @SubscribeEvent
 public static void onPlayerLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
  MARK_AGGRO_LAST_TICK.remove(e.getEntity().getUUID());
 }
 /** 供 /contract perf 查看标记节流表规模。 */
 public static String debugSummary(){return String.valueOf(MARK_AGGRO_LAST_TICK.size());}

 public static UUID resolveTeam(Entity entity) {
  if (entity instanceof ServerPlayer player) return MutationService.teamId(player);
  if (!(entity instanceof Mob mob)) return null;
  UUID owner = FollowerEvents.getOwnerUUID(mob);
  if (owner != null && mob.getServer() != null) {
   ServerPlayer player = mob.getServer().getPlayerList().getPlayer(owner);
   if (player != null) return MutationService.teamId(player);
  }
  if (mob.getPersistentData().hasUUID(TEAM)) return mob.getPersistentData().getUUID(TEAM);
  ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
  if (id == null) return null;
  ServerPlayer modOwner = ContractEvents.findPlayerForContractMod(mob.getServer(), id.getNamespace());
  return modOwner == null ? null : MutationService.teamId(modOwner);
 }
 private static UUID teamOfMob(Mob m){UUID id=resolveTeam(m);return id==null?new UUID(0,0):id;}
}
