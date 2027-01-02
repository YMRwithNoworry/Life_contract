package org.alku.life_contract.border;
import net.neoforged.fml.common.EventBusSubscriber;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import org.alku.life_contract.Life_contract;
import org.alku.life_contract.PerfProfiler;
import org.alku.life_contract.endgame.StrongholdEndgameManager;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = Life_contract.MODID, bus = EventBusSubscriber.Bus.GAME)
public class BorderManager {
    private static BorderData currentBorder = null;
    private static ShrinkTask shrinkTask = null;
    private static final ServerBossEvent shrinkBossBar = new ServerBossEvent(
            Component.literal("边界收缩倒计时: 3:00"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private static final int GAME_BORDER_SHRINK_INTERVAL_SECONDS = 3 * 60;
    private static final double GAME_BORDER_SHRINK_PERCENTAGE = 10.0D;
    /**
     * 每次缩圈的过渡时长，单位是<b>毫秒</b>（30 秒）。
     * <p>
     * 注意：原版 {@code WorldBorder.lerpSizeBetween(from, to, duration)} 的第三个参数名字虽然叫 ticks，
     * 但 {@code MovingBorderExtent} 内部是用 {@code Util.getMillis()} 算进度的，实际单位是毫秒。
     * 之前这里传的是 {@code 30 * 20 = 600}，等于 0.6 秒 —— 看起来就是"瞬间缩圈"。
     */
    private static final long GAME_BORDER_SHRINK_DURATION_MILLIS = 30_000L;
    
    private static final int FINAL_COUNTDOWN_TICKS = 120 * 20;
    private static final int FINAL_SHRINK_TICKS = 30 * 20;
    private static final double FINAL_SIZE = 40.0D;

    public static class BorderData {
        private final ServerLevel level;
        private double centerX;
        private double centerZ;
        private double currentSize;
        private double targetSize;
        private final double initialSize;
        
        public BorderData(ServerLevel level, double centerX, double centerZ, double size) {
            this.level = level;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.currentSize = size;
            this.targetSize = size;
            this.initialSize = size;
        }
        
        public ServerLevel getLevel() { return level; }
        public double getCenterX() { return centerX; }
        public double getCenterZ() { return centerZ; }
        public double getCurrentSize() { return level.getWorldBorder().getSize(); }
        public double getInitialSize() { return initialSize; }
        
        public void setTargetSize(double targetSize) {
            this.targetSize = Math.max(10, targetSize);
        }
        
        public double getTargetSize() { return targetSize; }
        
        public AABB getBounds() {
            double halfSize = getCurrentSize() / 2;
            return new AABB(
                centerX - halfSize, level.getMinBuildHeight(), centerZ - halfSize,
                centerX + halfSize, level.getMaxBuildHeight(), centerZ + halfSize
            );
        }
        
        public boolean isInside(Vec3 pos) {
            double halfSize = getCurrentSize() / 2;
            return pos.x >= centerX - halfSize && pos.x <= centerX + halfSize &&
                   pos.z >= centerZ - halfSize && pos.z <= centerZ + halfSize;
        }
        
        public boolean isInside(BlockPos pos) {
            double halfSize = getCurrentSize() / 2;
            return pos.getX() >= centerX - halfSize && pos.getX() <= centerX + halfSize &&
                   pos.getZ() >= centerZ - halfSize && pos.getZ() <= centerZ + halfSize;
        }
        
        public double getDistanceToBorder(Vec3 pos) {
            double halfSize = getCurrentSize() / 2;
            double dx = Math.max(Math.abs(pos.x - centerX) - halfSize, 0);
            double dz = Math.max(Math.abs(pos.z - centerZ) - halfSize, 0);
            return Math.sqrt(dx * dx + dz * dz);
        }
        
        public void updateSize(double newSize) {
            this.currentSize = Math.max(10, newSize);
            this.targetSize = currentSize;
            applyToLevel();
        }

        /** @param durationMillis 过渡时长（毫秒），原版这个参数就是按毫秒算的 */
        public void transitionSize(double newSize, long durationMillis) {
            double boundedTargetSize = Math.max(10.0D, newSize);
            this.targetSize = boundedTargetSize;
            net.minecraft.world.level.border.WorldBorder worldBorder = level.getWorldBorder();
            worldBorder.lerpSizeBetween(worldBorder.getSize(), boundedTargetSize, Math.max(1L, durationMillis));
        }
        
        public void applyToLevel() {
            net.minecraft.world.level.border.WorldBorder worldBorder = level.getWorldBorder();
            worldBorder.setCenter(centerX, centerZ);
            worldBorder.setSize(currentSize);
        }
    }
    
    public static class ShrinkTask {
        private final BorderData border;
        private final int intervalSeconds;
        private final double shrinkPercentage;
        private final int totalDurationSeconds;
        private long lastShrinkTick;
        private long startTick;
        private boolean running;
        private int shrinkCount;
        private int finalTicksLeft = -1;
        private boolean paused;
        
        public ShrinkTask(BorderData border, int intervalSeconds, double shrinkPercentage, int totalDurationSeconds) {
            this.border = border;
            this.intervalSeconds = intervalSeconds;
            this.shrinkPercentage = shrinkPercentage;
            this.totalDurationSeconds = totalDurationSeconds;
            this.running = true;
            this.shrinkCount = 0;
        }
        
        public void start(long currentTick) {
            this.startTick = currentTick;
            this.lastShrinkTick = currentTick;
            this.running = true;
        }
        
        public void tick(long currentTick) {
            if (!running || paused) return;
            if (finalTicksLeft >= 0) {
                if (finalTicksLeft == 0) return;
                finalTicksLeft--;
                if (finalTicksLeft == FINAL_SHRINK_TICKS) {
                    StrongholdEndgameManager.activatePortal();
                    performShrink(FINAL_SIZE);
                } else if (finalTicksLeft == 0) {
                    border.updateSize(FINAL_SIZE);
                    shrinkBossBar.setVisible(false);
                }
                return;
            }
            
            long elapsedTicks = currentTick - startTick;
            long elapsedSeconds = elapsedTicks / 20;
            
            if (totalDurationSeconds > 0 && elapsedSeconds >= totalDurationSeconds) {
                stopShrink();
                return;
            }
            
            long ticksSinceLastShrink = currentTick - lastShrinkTick;
            if (ticksSinceLastShrink >= intervalSeconds * 20) {
                performShrink(border.getCurrentSize() * (1 - shrinkPercentage / 100.0));
                lastShrinkTick = currentTick;
            }
        }
        
        private void performShrink(double newSize) {
            border.transitionSize(newSize, GAME_BORDER_SHRINK_DURATION_MILLIS);
            shrinkCount++;
            
            broadcastMessage(Component.literal("§c[边界] §f开始收缩，30 秒后缩至: §e" +
                String.format("%.1f", newSize) + " §f格"));

            // 每次缩圈给还在圈内的玩家发一点升华：把"经济收入"绑在缩圈节奏上，
            // 玩家每经历一次缩圈就多一笔可以立刻花掉的钱。
            for (net.minecraft.server.level.ServerPlayer player : border.getLevel().getPlayers(p -> true)) {
                if (player.isSpectator() || player.isCreative()) {
                    continue;
                }
                org.alku.life_contract.market.SublimationRewards.award(player,
                        org.alku.life_contract.market.SublimationRewards.SHRINK_REWARD,
                        "gui.life_contract.shop.reason.shrink");
            }
        }
        
        public void stop() {
            running = false;
        }
        
        public boolean isRunning() { return running; }
        public int getShrinkCount() { return shrinkCount; }
        public int getIntervalSeconds() { return intervalSeconds; }
        public double getShrinkPercentage() { return shrinkPercentage; }
        public int getTotalDurationSeconds() { return totalDurationSeconds; }
        public BorderData getBorder() { return border; }

        public int getSecondsUntilNextShrink(long currentTick) {
            long elapsedTicks = Math.max(0, currentTick - lastShrinkTick);
            return (int) Math.max(0, intervalSeconds - elapsedTicks / 20);
        }
    }
    
    public static boolean createBorder(ServerPlayer centerPlayer, double size) {
        if (centerPlayer == null) return false;
        
        ServerLevel level = centerPlayer.serverLevel();
        double centerX = centerPlayer.getX();
        double centerZ = centerPlayer.getZ();
        
        return createBorder(level, centerX, centerZ, size);
    }
    
    public static boolean createBorder(ServerLevel level, double centerX, double centerZ, double size) {
        if (StrongholdEndgameManager.isUnbounded(level)) return false;
        stopShrink();
        currentBorder = new BorderData(level, centerX, centerZ, size);
        currentBorder.applyToLevel();
        return true;
    }

    /** 开局边界：中心为末地要塞传送门，边长 {@value #GAME_BORDER_INITIAL_SIZE} 格。 */
    public static final double GAME_BORDER_INITIAL_SIZE = 300.0D;

    public static boolean startGameBorder(ServerLevel level, double centerX, double centerZ) {
        if (!createBorder(level, centerX, centerZ, GAME_BORDER_INITIAL_SIZE)) {
            return false;
        }
        return startShrink(GAME_BORDER_SHRINK_INTERVAL_SECONDS, GAME_BORDER_SHRINK_PERCENTAGE, 0);
    }
    
    public static boolean startShrink(int intervalSeconds, double shrinkPercentage, int totalDurationSeconds) {
        if (currentBorder == null) return false;
        if (shrinkTask != null && shrinkTask.isRunning()) {
            shrinkTask.stop();
        }
        
        shrinkTask = new ShrinkTask(currentBorder, intervalSeconds, shrinkPercentage, totalDurationSeconds);
        shrinkBossBar.setVisible(true);
        shrinkTask.start(currentBorder.getLevel().getGameTime());
        for (ServerPlayer player : currentBorder.getLevel().players()) {
            shrinkBossBar.addPlayer(player);
        }
        updateShrinkBossBar(currentBorder.getLevel().getGameTime());
        
        return true;
    }
    
    public static boolean inFinalCountdown() {
        return isShrinking() && shrinkTask.finalTicksLeft >= 0;
    }

    public static boolean beginFinalCountdown() {
        if (!isShrinking() || inFinalCountdown()) return false;
        shrinkTask.finalTicksLeft = FINAL_COUNTDOWN_TICKS;
        // 停下可能还在进行的常规缩圈，直到倒计时进入最后 30 秒。
        currentBorder.updateSize(currentBorder.getCurrentSize());
        updateShrinkBossBar(currentBorder.getLevel().getGameTime());
        for (ServerPlayer player : currentBorder.getLevel().players()) {
            syncPlayerBorderStatus(player);
        }
        return true;
    }

    public static void pauseFinalCountdown(boolean paused) {
        if (!inFinalCountdown()) return;
        shrinkTask.paused = paused;
        int remaining = shrinkTask.finalTicksLeft;
        if (remaining > 0 && remaining <= FINAL_SHRINK_TICKS) {
            if (paused) {
                currentBorder.updateSize(currentBorder.getCurrentSize());
            } else {
                currentBorder.transitionSize(FINAL_SIZE, remaining * 50L);
            }
        }
    }

    public static void stopShrink() {
        if (shrinkTask != null) {
            shrinkTask.stop();
            shrinkTask = null;
        }
        shrinkBossBar.removeAllPlayers();
        if (currentBorder != null) {
            for (ServerPlayer player : currentBorder.getLevel().players()) {
                org.alku.life_contract.NetworkHandler.sendToPlayer(player, BorderStatusPayload.INACTIVE);
            }
        }
    }
    
    public static void resetBorder() {
        stopShrink();
        if (currentBorder != null) {
            net.minecraft.world.level.border.WorldBorder worldBorder = currentBorder.getLevel().getWorldBorder();
            worldBorder.setCenter(0, 0);
            worldBorder.setSize(60000000);
            currentBorder = null;
        }
    }
    
    public static BorderData getCurrentBorder() { return currentBorder; }
    public static ShrinkTask getShrinkTask() { return shrinkTask; }
    public static boolean hasBorder() { return currentBorder != null; }
    public static boolean isShrinking() { return shrinkTask != null && shrinkTask.isRunning(); }

    private static void syncPlayerBorderStatus(ServerPlayer player) {
        if (!isPlayerInBorderLevel(player)) {
            org.alku.life_contract.NetworkHandler.sendToPlayer(player, BorderStatusPayload.INACTIVE);
            return;
        }

        net.minecraft.world.level.border.WorldBorder worldBorder = currentBorder.getLevel().getWorldBorder();
        double predictedSize = inFinalCountdown() ? FINAL_SIZE : Math.max(10.0D,
                currentBorder.getTargetSize() * (1.0D - shrinkTask.getShrinkPercentage() / 100.0D));
        double halfSize = predictedSize / 2.0D;
        double centerX = worldBorder.getCenterX();
        double centerZ = worldBorder.getCenterZ();
        double minX = centerX - halfSize;
        double maxX = centerX + halfSize;
        double minZ = centerZ - halfSize;
        double maxZ = centerZ + halfSize;
        double targetX = Math.max(minX, Math.min(maxX, player.getX()));
        double targetZ = Math.max(minZ, Math.min(maxZ, player.getZ()));
        double dx = targetX - player.getX();
        double dz = targetZ - player.getZ();
        double distance = Math.hypot(dx, dz);
        boolean inside = dx == 0.0D && dz == 0.0D;
        // 归一化方向向量，客户端据此绘制随视角旋转的指向箭头
        float dirX = 0.0F;
        float dirZ = 0.0F;
        if (!inside && distance > 1.0E-4D) {
            dirX = (float) (dx / distance);
            dirZ = (float) (dz / distance);
        }
        org.alku.life_contract.NetworkHandler.sendToPlayer(player,
                new BorderStatusPayload(true, inside, inside ? "" : directionTo(dx, dz),
                        inside ? 0 : (int) Math.ceil(distance), dirX, dirZ, predictedSize));
    }

    private static String directionTo(double dx, double dz) {
        String horizontal = dx < 0 ? "西" : dx > 0 ? "东" : "";
        String vertical = dz < 0 ? "北" : dz > 0 ? "南" : "";
        if (horizontal.isEmpty()) return vertical;
        if (vertical.isEmpty()) return horizontal;
        return horizontal + vertical;
    }

    private static void updateShrinkBossBar(long currentTick) {
        if (shrinkTask == null || !shrinkTask.isRunning()) return;
        if (inFinalCountdown()) {
            int ticks = shrinkTask.finalTicksLeft;
            int secondsLeft = (ticks + 19) / 20;
            String phase = ticks > FINAL_SHRINK_TICKS ? "决赛圈倒计时" : "末地门已开，决赛圈收缩中";
            shrinkBossBar.setName(Component.literal(String.format("%s %d:%02d", phase, secondsLeft / 60, secondsLeft % 60)));
            shrinkBossBar.setProgress((float) ticks / FINAL_COUNTDOWN_TICKS);
            return;
        }
        int remaining = shrinkTask.getSecondsUntilNextShrink(currentTick);
        int minutes = remaining / 60;
        int seconds = remaining % 60;
        shrinkBossBar.setName(Component.literal(String.format("边界收缩倒计时: %d:%02d", minutes, seconds)));
        shrinkBossBar.setProgress(shrinkTask.getIntervalSeconds() <= 0 ? 0.0F
                : (float) remaining / shrinkTask.getIntervalSeconds());
    }
    
    private static void broadcastMessage(Component message) {
        if (currentBorder == null) return;
        
        for (ServerPlayer player : currentBorder.getLevel().getPlayers(p -> true)) {
            player.sendSystemMessage(message);
        }
    }
    
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long perfStart = PerfProfiler.begin();
        try {
            tickShrinkTask();
        } finally {
            PerfProfiler.end("BorderManager", perfStart);
        }
    }

    private static void tickShrinkTask() {
        if (shrinkTask == null || !shrinkTask.isRunning()) return;

        long currentTick = currentBorder.getLevel().getGameTime();
        shrinkTask.tick(currentTick);
        if (shrinkTask != null && shrinkTask.isRunning() && currentTick % 20 == 0) {
            updateShrinkBossBar(currentTick);
            for (ServerPlayer player : currentBorder.getLevel().getServer().getPlayerList().getPlayers()) {
                syncPlayerBorderStatus(player);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isPlayerInBorderLevel(player)) {
            shrinkBossBar.addPlayer(player);
            syncPlayerBorderStatus(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (currentBorder == null || !isShrinking()) {
            shrinkBossBar.removePlayer(player);
        } else if (player.serverLevel() == currentBorder.getLevel()) {
            shrinkBossBar.addPlayer(player);
            syncPlayerBorderStatus(player);
        } else {
            shrinkBossBar.removePlayer(player);
            syncPlayerBorderStatus(player);
        }
    }

    private static boolean isPlayerInBorderLevel(ServerPlayer player) {
        return currentBorder != null && isShrinking() && player.serverLevel() == currentBorder.getLevel();
    }
}
