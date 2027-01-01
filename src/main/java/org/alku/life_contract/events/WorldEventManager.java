package org.alku.life_contract.events;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.PerfProfiler;
import org.alku.life_contract.NetworkHandler;
import org.alku.life_contract.world.SurfaceFinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;

/**
 * 游戏事件系统（对应 `杂物/table-7b913f6a-5239-449c-947d-9da551655309.csv` 的设计）：
 * <ul>
 *     <li>净化裂隙：第 9 分钟生成 3 个安全气泡，泡内玩家持续获得生命回复与饱和</li>
 *     <li>终局过载：剩 3 人时缩圈伤害 +100%</li>
 * </ul>
 * 事件随对局进行，暂停游戏时同步暂停。
 */
@EventBusSubscriber(modid = Life_contract.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class WorldEventManager {

    private static final int PURIFICATION_RIFT_MINUTE = 9;
    private static final int ENDGAME_PLAYER_COUNT = 3;

    private static final int SAFE_BUBBLE_COUNT = 3;
    private static final double SAFE_BUBBLE_RADIUS = 15.0D;
    private static final int SAFE_BUBBLE_DURATION_SECONDS = 60;

    private static final int RANDOM_EVENT_CHECK_INTERVAL = 300;
    private static final int RANDOM_EVENT_MIN_INTERVAL = 300;
    private static final double RANDOM_EVENT_CHANCE = 0.3D;

    /** 缩圈伤害倍率：终局过载下 2.0 表示 +100%。 */
    private static final double ENDGAME_BORDER_DAMAGE_MULTIPLIER = 2.0D;

    private static final int BUBBLE_EFFECT_DURATION_TICKS = 60;
    private static final int BUBBLE_EFFECT_REFRESH_MARGIN_TICKS = 20;
    private static final int BUBBLE_OUTLINE_INTERVAL_TICKS = 8;

    private static final String[] EVENT_NAMES = {
        "bounty", "purification_rift", "endgame_overload"
    };

    private static final Random RANDOM = new Random();

    private static boolean active;
    private static ServerLevel level;
    private static int initialPlayerCount;
    private static ScavengerBounty bounty;
    private static int eliminations;
    private static final Map<UUID, Integer> kills = new HashMap<>();
    private static final Map<UUID, Integer> deaths = new HashMap<>();

    private static boolean purificationRiftActive;
    private static boolean purificationRiftScheduled;
    private static boolean purificationRiftStopped;

    private static boolean endgameOverloadActive;
    private static boolean endgameOverloadStopped;

    private static final List<SafeBubble> safeBubbles = new ArrayList<>();

    private static long lastRandomEventTick = -1L;
    private static EventSyncPayload lastSync;

    private WorldEventManager() {
    }

    /** 安全气泡：泡内不受感染生物侵扰，并持续给予队友恢复效果。 */
    public static final class SafeBubble {
        private final Vec3 position;
        private final double radius;
        private final int colorIndex;
        private int durationTicks;

        private SafeBubble(Vec3 position, double radius, int durationTicks, int colorIndex) {
            this.position = position;
            this.radius = radius;
            this.durationTicks = durationTicks;
            this.colorIndex = colorIndex;
        }

        public Vec3 getPosition() { return position; }
        public double getRadius() { return radius; }
        public int getColorIndex() { return colorIndex; }
        public int getDurationTicks() { return durationTicks; }
        public boolean isInside(Vec3 pos) { return position.distanceTo(pos) <= radius; }

        public AABB getBounds() {
            return new AABB(
                position.x - radius, position.y - radius, position.z - radius,
                position.x + radius, position.y + radius, position.z + radius
            );
        }
    }

    // ==================== 生命周期 ====================

    /** 对局开始时清空上一局的事件状态。 */
    public static void startGame(ServerLevel gameLevel, int participantCount) {
        resetBounties();
        active = true;
        level = gameLevel;
        initialPlayerCount = participantCount;

        purificationRiftActive = false;
        purificationRiftScheduled = false;
        purificationRiftStopped = false;

        endgameOverloadActive = false;
        endgameOverloadStopped = false;

        safeBubbles.clear();
        lastRandomEventTick = -1L;
        lastSync = null;
    }

    /** 对局结束时清理所有事件。 */
    public static void reset() {
        resetBounties();
        purificationRiftActive = false;
        purificationRiftScheduled = false;
        purificationRiftStopped = false;
        endgameOverloadActive = false;
        endgameOverloadStopped = false;
        safeBubbles.clear();
        lastRandomEventTick = -1L;
        lastSync = null;
        active = false;
        // 先同步清空后的状态，再释放关卡引用
        syncToClients();
        level = null;
    }

    public static boolean isRunning() {
        return active;
    }

    // ==================== 状态查询 ====================

    public static boolean isPurificationRiftActive() {
        return purificationRiftActive && !safeBubbles.isEmpty();
    }

    public static int getSafeBubbleRemainingSeconds() {
        return safeBubbles.isEmpty() ? 0 : safeBubbles.get(0).getDurationTicks() / 20;
    }

    public static List<SafeBubble> getSafeBubbles() {
        return Collections.unmodifiableList(safeBubbles);
    }

    public static boolean isEndgameOverloadActive() {
        return endgameOverloadActive;
    }

    // ==================== 事件触发（管理指令可调用） ====================

    public static void forceTriggerPurificationRift(ServerLevel targetLevel) {
        level = targetLevel;
        purificationRiftScheduled = true;
        purificationRiftStopped = false;
        triggerPurificationRift();
        syncToClients();
    }

    public static void forceTriggerEndgameOverload(ServerLevel targetLevel) {
        level = targetLevel;
        endgameOverloadStopped = false;
        triggerEndgameOverload();
        syncToClients();
    }

    public static void stopPurificationRift() {
        purificationRiftActive = false;
        purificationRiftStopped = true;
        safeBubbles.clear();
        broadcast(Component.literal("§a[游戏事件] §f净化裂隙已停止。"));
        syncToClients();
    }

    public static void stopEndgameOverload() {
        endgameOverloadActive = false;
        endgameOverloadStopped = true;
        broadcast(Component.literal("§a[游戏事件] §f终局过载已停止。"));
        syncToClients();
    }

    public static String[] eventNames() {
        return EVENT_NAMES.clone();
    }

    // ==================== 主循环 ====================

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long perfStart = PerfProfiler.begin();
        try {
            tickEvents(event);
        } finally {
            PerfProfiler.end("WorldEventManager", perfStart);
        }
    }

    private static void tickEvents(ServerTickEvent.Post event) {
        if (level == null || event.getServer() != level.getServer()) return;

        long currentTick = level.getGameTime();
        if (bounty != null) {
            ServerPlayer target = bountyTarget();
            if (target == null || !target.isAlive() || !isActiveGamePlayer(target)) {
                finishBounty("目标已离场，悬赏结束。");
            } else if (!bounty.tick(target, GameEventManager.isGamePaused())) {
                finishBounty("目标存活了 5 分钟，悬赏到期。");
            } else if (currentTick % 5 == 0) {
                syncToClients();
            }
        }
        // 对局进行中才按时间推进自动事件；管理指令强制触发的事件不受此限制
        if (active) {
            if (!GameEventManager.isGameActive() || GameEventManager.isGamePaused()) return;
            tickScheduledEvents(currentTick, GameEventManager.getElapsedSeconds());
        }

        tickSafeBubbles(currentTick);

        // 同步只在可见状态变化时发包，这里放缓检查频率即可
        if (bounty == null && currentTick % 10L == 0L) {
            syncToClients();
        }
    }

    /** 按对局时间推进的事件时间表。 */
    private static void tickScheduledEvents(long currentTick, long elapsedSeconds) {
        if (!purificationRiftActive && !purificationRiftScheduled && !purificationRiftStopped
                && elapsedSeconds >= PURIFICATION_RIFT_MINUTE * 60L) {
            purificationRiftScheduled = true;
            triggerPurificationRift();
        }

        if (!endgameOverloadActive && !endgameOverloadStopped && initialPlayerCount > ENDGAME_PLAYER_COUNT) {
            int survivors = getSurvivalPlayers().size();
            if (survivors > 0 && survivors <= ENDGAME_PLAYER_COUNT) {
                triggerEndgameOverload();
            }
        }

        if (elapsedSeconds > 0 && currentTick % RANDOM_EVENT_CHECK_INTERVAL == 0
                && (lastRandomEventTick < 0L || currentTick - lastRandomEventTick >= RANDOM_EVENT_MIN_INTERVAL)) {
            tryTriggerRandomEvent(currentTick);
        }

        if (purificationRiftActive && safeBubbles.isEmpty()) {
            purificationRiftActive = false;
        }

    }

    private static void tryTriggerRandomEvent(long currentTick) {
        if (RANDOM.nextDouble() > RANDOM_EVENT_CHANCE) return;
        boolean canOpenRift = !purificationRiftActive && !purificationRiftStopped;
        if (bounty == null && (!canOpenRift || RANDOM.nextBoolean()) && triggerBounty()) {
            lastRandomEventTick = currentTick;
            return;
        }
        if (!canOpenRift) return;
        triggerPurificationRift();
        broadcast(Component.literal("§b[随机事件] §f净化裂隙突然开启！"));
        lastRandomEventTick = currentTick;
    }

    // ==================== 清道夫悬赏 ====================

    private static ServerPlayer bountyTarget() {
        return bounty == null || level == null ? null : level.getServer().getPlayerList().getPlayer(bounty.targetId);
    }

    private static void resetBounties() {
        ServerPlayer target = bountyTarget();
        if (target != null) bounty.clearEffects(target);
        bounty = null;
        eliminations = 0;
        kills.clear();
        deaths.clear();
    }

    public static boolean triggerBounty() {
        if (!active || bounty != null || GameEventManager.isGamePaused()) return false;
        var candidates = new ArrayList<ServerPlayer>();
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (GameEventManager.isPlayerPartOfGame(player.getUUID()) && player.isAlive()
                    && isActiveGamePlayer(player)) candidates.add(player);
        }
        if (candidates.size() < 2) return false;
        Collections.shuffle(candidates, RANDOM);
        ServerPlayer target = Collections.max(candidates, java.util.Comparator.comparingDouble(player -> {
            UUID id = player.getUUID();
            return (double) kills.getOrDefault(id, 0) / Math.max(1, deaths.getOrDefault(id, 0));
        }));
        bounty = new ScavengerBounty(target);
        announceBounty("目标 §c" + target.getGameProfile().getName() + "§f，限时 5 分钟。击杀奖励 §a+10 生命上限§f。");
        syncToClients();
        return true;
    }

    public static void stopBounty() {
        finishBounty("管理员已停止悬赏。");
    }

    private static void announceBounty(String message) {
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("§6[清道夫悬赏] §f" + message), false);
    }

    private static void finishBounty(String message) {
        if (bounty == null) return;
        ServerPlayer target = bountyTarget();
        if (target != null) bounty.clearEffects(target);
        bounty = null;
        announceBounty(message);
        syncToClients();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && bounty != null
                && bounty.targetId.equals(player.getUUID())) {
            finishBounty("目标已下线，悬赏结束。");
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer original && event.getEntity() instanceof ServerPlayer player) {
            ScavengerBounty.copyReward(original, player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!active || !(event.getEntity() instanceof ServerPlayer victim)
                || !GameEventManager.isPlayerPartOfGame(victim.getUUID())) return;
        deaths.merge(victim.getUUID(), 1, Integer::sum);
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer player
                && player != victim ? player : null;
        if (killer != null) kills.merge(killer.getUUID(), 1, Integer::sum);

        boolean wasTarget = bounty != null && bounty.targetId.equals(victim.getUUID());
        if (wasTarget) {
            if (killer != null) {
                ScavengerBounty.reward(killer);
                finishBounty("§e" + killer.getGameProfile().getName() + "§f 击杀了目标 §c"
                        + victim.getGameProfile().getName() + "§f，永久获得 §a+10 生命上限§f。");
            } else {
                finishBounty("目标死亡，无人获得奖励。");
            }
        }
        if (victim.isSpectator()) {
            eliminations++;
            if (eliminations % 2 == 0 && !wasTarget) triggerBounty();
        }
    }

    // ==================== 净化裂隙 ====================

    private static void triggerPurificationRift() {
        broadcast(Component.literal("§b[净化裂隙] §f安全气泡已在圈内生成，泡内可安心恢复！"));

        WorldBorder border = level.getWorldBorder();
        if (border.getSize() <= 0.0D) return;

        double halfSize = border.getSize() / 2.0D;
        String[] colorNames = {"§f白色", "§a绿色", "§b蓝色"};

        for (int i = 0; i < SAFE_BUBBLE_COUNT; i++) {
            double x = border.getCenterX() + (RANDOM.nextDouble() - 0.5D) * halfSize * 0.8D;
            double z = border.getCenterZ() + (RANDOM.nextDouble() - 0.5D) * halfSize * 0.8D;
            // 安全气泡同样要用 SurfaceFinder：高度图偏高时泡泡会飘到天上
            double y = SurfaceFinder.findSurfaceY(level, (int) x, (int) z);

            safeBubbles.add(new SafeBubble(new Vec3(x, y, z), SAFE_BUBBLE_RADIUS,
                SAFE_BUBBLE_DURATION_SECONDS * 20, i));

            broadcast(Component.literal("§b  气泡" + (i + 1) + ": §fX:" + (int) x + " Y:" + (int) y
                + " Z:" + (int) z + " §7(半径 " + (int) SAFE_BUBBLE_RADIUS + " 格, " + colorNames[i] + "§7)"));
            level.sendParticles(bubbleParticle(i), x, y + 1.0D, z, 50, 3.0D, 2.0D, 3.0D, 0.05D);
        }
        purificationRiftActive = true;
    }

    private static void tickSafeBubbles(long currentTick) {
        if (safeBubbles.isEmpty()) return;

        Iterator<SafeBubble> iterator = safeBubbles.iterator();
        while (iterator.hasNext()) {
            SafeBubble bubble = iterator.next();
            bubble.durationTicks--;
            if (bubble.durationTicks <= 0) {
                iterator.remove();
                continue;
            }

            // 泡内效果每 10 tick 补一次即可（效果持续 60 tick），不必每 tick 做实体查询
            if (currentTick % 10L == 0L) {
                AABB bounds = bubble.getBounds();
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, bounds)) {
                    if (!isActiveGamePlayer(player)) continue;
                    refreshBubbleEffect(player, MobEffects.REGENERATION, 1);
                    refreshBubbleEffect(player, MobEffects.SATURATION, 2);
                }
            }

            if (currentTick % BUBBLE_OUTLINE_INTERVAL_TICKS == 0L) {
                drawBubbleOutline(bubble);
            }
        }

        if (safeBubbles.isEmpty()) {
            purificationRiftActive = false;
        }
    }

    /** 泡内玩家持续保持生命回复与饱和，仅在效果即将结束时续期，避免每刻刷包。 */
    private static void refreshBubbleEffect(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier
                && current.getDuration() > BUBBLE_EFFECT_REFRESH_MARGIN_TICKS) {
            return;
        }
        player.addEffect(new MobEffectInstance(effect, BUBBLE_EFFECT_DURATION_TICKS, amplifier, false, true));
    }

    private static void drawBubbleOutline(SafeBubble bubble) {
        Vec3 center = bubble.getPosition();
        double radius = bubble.getRadius();
        ParticleOptions particle = bubbleParticle(bubble.getColorIndex());

        int points = 24;
        for (int i = 0; i < points; i++) {
            double angle = 2.0D * Math.PI * i / points;
            double x = center.x + radius * Math.cos(angle);
            double z = center.z + radius * Math.sin(angle);
            level.sendParticles(particle, x, center.y + 1.0D, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(particle, x, center.y + 5.0D, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        for (int i = 0; i <= 6; i++) {
            double y = center.y + i * 10.0D / 6.0D;
            for (double angle : new double[]{0.0D, Math.PI / 2.0D, Math.PI, 3.0D * Math.PI / 2.0D}) {
                level.sendParticles(particle,
                    center.x + radius * Math.cos(angle), y, center.z + radius * Math.sin(angle),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
        level.sendParticles(ParticleTypes.HEART, center.x, center.y + 1.0D, center.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    private static ParticleOptions bubbleParticle(int colorIndex) {
        ParticleOptions[] particles = {
            ParticleTypes.END_ROD,
            ParticleTypes.TOTEM_OF_UNDYING,
            ParticleTypes.SOUL_FIRE_FLAME
        };
        return particles[Math.floorMod(colorIndex, particles.length)];
    }

    // ==================== 终局过载 ====================

    private static void triggerEndgameOverload() {
        endgameOverloadActive = true;
        broadcast(Component.literal("§4[终局过载] §f只剩 3 人！缩圈伤害 +100%！"));
    }

    /** 终局过载期间，世界边界造成的伤害翻倍。 */
    @SubscribeEvent
    public static void onBorderDamage(LivingIncomingDamageEvent event) {
        if (!active || !endgameOverloadActive) return;
        if (!event.getSource().is(DamageTypes.OUTSIDE_BORDER)) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!GameEventManager.isPlayerPartOfGame(player.getUUID())) return;
        event.setAmount(event.getAmount() * (float) ENDGAME_BORDER_DAMAGE_MULTIPLIER);
    }

    // ==================== 工具方法 ====================

    private static List<ServerPlayer> getSurvivalPlayers() {
        if (level == null) return new ArrayList<>();
        return level.getPlayers(WorldEventManager::isActiveGamePlayer);
    }

    private static boolean isActiveGamePlayer(ServerPlayer player) {
        GameType gameType = player.gameMode.getGameModeForPlayer();
        return gameType == GameType.SURVIVAL || gameType == GameType.ADVENTURE;
    }

    private static void broadcast(Component message) {
        if (level == null) return;
        for (ServerPlayer player : level.getPlayers(p -> true)) {
            player.sendSystemMessage(message);
        }
    }

    private static void syncToClients() {
        if (level == null) return;

        List<EventSyncPayload.Bubble> bubbles = new ArrayList<>(safeBubbles.size());
        for (SafeBubble bubble : safeBubbles) {
            Vec3 pos = bubble.getPosition();
            bubbles.add(new EventSyncPayload.Bubble(
                (int) pos.x, (int) pos.y, (int) pos.z, (float) bubble.getRadius(), bubble.getColorIndex()));
        }

        ServerPlayer target = bountyTarget();
        EventSyncPayload.Bounty mark = target == null ? null : bounty.snapshot(target);
        // 只有可见状态发生变化时才发包，避免空转刷屏
        var payload = new EventSyncPayload(
            GameEventManager.isGameActive(),
            isPurificationRiftActive(),
            getSafeBubbleRemainingSeconds(),
            bubbles,
            isEndgameOverloadActive(), mark);
        if (payload.equals(lastSync)) return;
        lastSync = payload;
        NetworkHandler.sendToAllPlayers(payload);
    }
}
