package org.alku.life_contract.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.alku.life_contract.ClientDataStorage;
import org.alku.life_contract.airdrop.network.AirdropTrackClientHandler;
import org.joml.Matrix4f;
import xaero.common.HudMod;
import xaero.common.minimap.MinimapProcessor;
import xaero.hud.entity.EntityUtils;
import xaero.hud.gui.util.GuiUtils;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.hud.minimap.config.util.MinimapConfigClientUtils;

public final class XaeroBorderOverlayRenderer {
    private static final double MIN_SEGMENT_LENGTH = 0.01;

    private XaeroBorderOverlayRenderer() {}

    public static void render(MinimapProcessor processor, GuiGraphics graphics, int x, int y,
                              double screenScale, float partialTick) {
        var mc = Minecraft.getInstance();
        var camera = mc.getCameraEntity();
        if (mc.level == null || camera == null || mc.options.hideGui) return;
        var config = HudMod.INSTANCE.getHudConfigs().getClientConfigManager();
        int shape = config.getEffective(MinimapProfiledConfigOptions.SHAPE);
        int size = processor.getMinimapSize() / 2;
        double scale = GuiUtils.getMinimapScale(config) / screenScale;
        boolean north = MinimapConfigClientUtils.getEffectiveNorthLocked(size, shape);
        double yaw = north ? Math.PI : Math.toRadians(mc.gameRenderer.getMainCamera().getYRot());
        // Xaero 的地图纹理按半尺寸绘制，四周各有 9 像素的装饰边距。
        double centerX = ((int) (x / scale) + 9 + size / 2.0) * scale;
        double centerY = ((int) (y / scale) + 9 + size / 2.0) * scale;
        View view = new View(EntityUtils.getEntityX(camera, partialTick), EntityUtils.getEntityZ(camera, partialTick),
                processor.getMinimapZoom() * scale / 2, Math.sin(yaw), Math.cos(yaw),
                centerX, centerY, (size / 2.0 - 2) * scale, shape == 1);

        if (mc.level.dimension() == Level.OVERWORLD) {
            var border = mc.level.getWorldBorder();
            double next = BorderStatusHUD.predictedSize();
            drawBorder(graphics, view, border.getCenterX(), border.getCenterZ(), border.getSize(), 0xFFFF493F,
                    next > 0 ? 3 : 0);
            if (next > 0 && Math.abs(next - border.getSize()) > 0.1) {
                drawBorder(graphics, view, border.getCenterX(), border.getCenterZ(), next, 0xFF45F6DD, 12);
            }
        }

        var drops = AirdropTrackClientHandler.getTarget().drops();
        boolean portal = mc.level.dimension() == Level.OVERWORLD && ClientDataStorage.hasWaypoints();
        var bounty = EventHUD.bounty();
        boolean showTarget = bounty != null && mc.level.dimension().location().equals(bounty.dimension());
        if (!portal && drops.isEmpty() && !showTarget) return;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 205);
        for (long pos : drops) {
            Point point = view.marker(ChunkPos.getX(pos) + 0.5, ChunkPos.getZ(pos) + 0.5);
            drawDrop(graphics, (int) Math.round(point.x), (int) Math.round(point.y));
        }
        if (portal) {
            Point point = view.marker(ClientDataStorage.getPortalX() + 0.5, ClientDataStorage.getPortalZ() + 0.5);
            drawEye(graphics, (int) Math.round(point.x), (int) Math.round(point.y));
        }
        if (showTarget) {
            Point point = view.marker(bounty.position().getX() + 0.5, bounty.position().getZ() + 0.5);
            drawBounty(graphics, (int) Math.round(point.x), (int) Math.round(point.y));
            String coordinates = "悬赏 " + bounty.position().toShortString();
            int labelX = (int) Math.round(centerX);
            int labelY = (int) Math.round(centerY + (point.y < centerY ? view.radius - 15 : 6 - view.radius));
            int halfWidth = mc.font.width(coordinates) / 2 + 3;
            graphics.fill(labelX - halfWidth, labelY - 2, labelX + halfWidth, labelY + 10, 0xBC240710);
            graphics.drawCenteredString(mc.font, coordinates, labelX, labelY, 0xFFFFDADB);
        }
        graphics.pose().popPose();
    }

    private record View(double originX, double originZ, double zoom, double sin, double cos,
                        double cx, double cy, double radius, boolean round) {
        Point project(double x, double z) {
            double dx = (x - originX) * zoom;
            double dz = (z - originZ) * zoom;
            return new Point(cx - cos * dx - sin * dz, cy + sin * dx - cos * dz);
        }

        Point marker(double x, double z) {
            Point point = project(x, z);
            double dx = point.x - cx;
            double dy = point.y - cy;
            double extent = round ? Math.hypot(dx, dy) : Math.max(Math.abs(dx), Math.abs(dy));
            double limit = Math.max(0, radius - 8);
            if (extent <= limit) return point;
            return new Point(cx + dx * limit / extent, cy + dy * limit / extent);
        }
    }

    private static void drawBounty(GuiGraphics g, int x, int y) {
        g.renderOutline(x - 5, y - 5, 11, 11, 0xFF360610);
        g.renderOutline(x - 4, y - 4, 9, 9, 0xFFFF254D);
        g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFFFFF);
        g.fill(x, y - 6, x + 1, y - 2, 0xFFFFE9CD);
        g.fill(x, y + 3, x + 1, y + 7, 0xFFFFE9CD);
        g.fill(x - 6, y, x - 2, y + 1, 0xFFFFE9CD);
        g.fill(x + 3, y, x + 7, y + 1, 0xFFFFE9CD);
    }

    private static void drawEye(GuiGraphics g, int x, int y) {
        g.fill(x - 6, y - 2, x + 6, y + 2, 0xFF200E36);
        g.fill(x - 4, y - 4, x + 4, y + 4, 0xFF200E36);
        g.fill(x - 5, y - 1, x + 5, y + 1, 0xFFC87BFF);
        g.fill(x - 3, y - 3, x + 3, y + 3, 0xFFC87BFF);
        g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF86FFE9);
        g.fill(x - 1, y - 2, x + 1, y + 2, 0xFF180E32);
    }

    private static void drawDrop(GuiGraphics g, int x, int y) {
        g.fill(x - 5, y - 4, x + 5, y, 0xFF32200C);
        g.fill(x - 3, y - 5, x + 3, y - 3, 0xFF32200C);
        g.fill(x - 4, y - 3, x + 4, y - 1, 0xFFFFBE35);
        g.fill(x - 2, y - 4, x + 2, y - 1, 0xFFFFF1AD);
        g.fill(x - 3, y, x - 2, y + 2, 0xFFFFFFFF);
        g.fill(x + 2, y, x + 3, y + 2, 0xFFFFFFFF);
        g.fill(x - 3, y + 1, x + 3, y + 6, 0xFF32200C);
        g.fill(x - 2, y + 2, x + 2, y + 5, 0xFFFFAA21);
    }

    // 圈外指向最近的入圈点，圈内指向最近的边。两圈共用方向时错开箭头。
    private static void drawEdgeHint(GuiGraphics graphics, View view, double x, double z, double half,
                                     int color, int inset) {
        double dx = view.originX - x;
        double dz = view.originZ - z;
        double edgeX = Math.clamp(dx, -half, half);
        double edgeZ = Math.clamp(dz, -half, half);
        if (edgeX == dx && edgeZ == dz) {
            if (Math.abs(dx) > Math.abs(dz)) edgeX = Math.copySign(half, dx);
            else edgeZ = Math.copySign(half, dz);
        }
        Point edge = view.project(x + edgeX, z + edgeZ);
        double sx = edge.x - view.cx;
        double sy = edge.y - view.cy;
        double extent = view.round ? Math.hypot(sx, sy) : Math.max(Math.abs(sx), Math.abs(sy));
        if (extent < MIN_SEGMENT_LENGTH) return;
        double scale = Math.max(0, view.radius - inset) / extent;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(view.cx + sx * scale, view.cy + sy * scale, 202);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(sy, sx)));
        for (int i = -4; i <= 4; i++) {
            int tip = -Math.abs(i);
            graphics.fill(tip - 4, i - 1, tip + 1, i + 2, 0xFF180F18);
        }
        pose.translate(0, 0, 1);
        for (int i = -4; i <= 4; i++) {
            int tip = -Math.abs(i);
            graphics.fill(tip - 3, i, tip, i + 1, color);
        }
        pose.popPose();
    }

    private static void drawBorder(GuiGraphics graphics, View view, double x, double z, double size,
                                   int color, int hintInset) {
        double half = size / 2;
        Point[] corners = {
            view.project(x - half, z - half), view.project(x + half, z - half),
            view.project(x + half, z + half), view.project(x - half, z + half)
        };
        double left = view.cx - view.radius;
        double top = view.cy - view.radius;
        double right = view.cx + view.radius;
        double bottom = view.cy + view.radius;
        Point[][] segments = new Point[4][];
        boolean anyVisible = false;
        for (int i = 0; i < 4; i++) {
            segments[i] = view.round ? clipCircle(corners[i], corners[(i + 1) % 4], view)
                    : clip(corners[i], corners[(i + 1) % 4], left, top, right, bottom);
            // 退化的线段在 addSegment 里会被跳过、一个顶点都不会写，
            // 所以这里必须用同一个判定条件，避免出现“判定可见但缓冲区为空”的情况：
            // 那会让 BufferBuilder.buildOrThrow() 抛 IllegalStateException 崩掉客户端。
            if (segments[i] != null && segmentLength(segments[i]) >= MIN_SEGMENT_LENGTH) {
                anyVisible = true;
            }
        }
        if (!anyVisible) {
            if (hintInset > 0) drawEdgeHint(graphics, view, x, z, half, color, hintInset);
            return;
        }

        graphics.flush();
        graphics.enableScissor((int) left, (int) top, (int) Math.ceil(right), (int) Math.ceil(bottom));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = graphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Point[] segment : segments) {
            if (segment != null) {
                addSegment(buffer, matrix, segment, color);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
        graphics.disableScissor();
    }

    /** 把已经裁剪好的线段画成一条带粗细的四边形。 */
    private static void addSegment(BufferBuilder buffer, Matrix4f matrix, Point[] clipped, int color) {
        double dx = clipped[1].x - clipped[0].x;
        double dy = clipped[1].y - clipped[0].y;
        double length = Math.hypot(dx, dy);
        if (length < MIN_SEGMENT_LENGTH) return;
        // GUI 的 Y 轴向下，按屏幕坐标逆时针排列，避免正面被剔除。
        double nx = dy / length;
        double ny = -dx / length;
        vertex(buffer, matrix, clipped[0].x + nx, clipped[0].y + ny, color);
        vertex(buffer, matrix, clipped[0].x - nx, clipped[0].y - ny, color);
        vertex(buffer, matrix, clipped[1].x - nx, clipped[1].y - ny, color);
        vertex(buffer, matrix, clipped[1].x + nx, clipped[1].y + ny, color);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, double x, double y, int color) {
        buffer.addVertex(matrix, (float) x, (float) y, 200.0F).setColor(color);
    }

    private static double segmentLength(Point[] clipped) {
        return Math.hypot(clipped[1].x - clipped[0].x, clipped[1].y - clipped[0].y);
    }

    private static Point[] clipCircle(Point a, Point b, View view) {
        double dx = b.x - a.x, dy = b.y - a.y;
        double length = Math.hypot(dx, dy);
        if (length < MIN_SEGMENT_LENGTH) return null;
        dx /= length;
        dy /= length;
        double along = (view.cx - a.x) * dx + (view.cy - a.y) * dy;
        double offset = (view.cx - a.x) * dy - (view.cy - a.y) * dx;
        if (Math.abs(offset) >= view.radius) return null;
        double span = Math.sqrt(view.radius * view.radius - offset * offset);
        double start = Math.max(0, along - span), end = Math.min(length, along + span);
        if (start >= end) return null;
        return new Point[]{new Point(a.x + dx * start, a.y + dy * start),
                new Point(a.x + dx * end, a.y + dy * end)};
    }

    private static Point[] clip(Point a, Point b, double left, double top, double right, double bottom) {
        double dx = b.x - a.x, dy = b.y - a.y;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {a.x - left, right - a.x, a.y - top, bottom - a.y};
        double t0 = 0.0, t1 = 1.0;
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0.0) { if (q[i] < 0.0) return null; continue; }
            double r = q[i] / p[i];
            if (p[i] < 0.0) t0 = Math.max(t0, r); else t1 = Math.min(t1, r);
            if (t0 > t1) return null;
        }
        return new Point[]{new Point(a.x + t0 * dx, a.y + t0 * dy), new Point(a.x + t1 * dx, a.y + t1 * dy)};
    }

    private record Point(double x, double y) {}
}
