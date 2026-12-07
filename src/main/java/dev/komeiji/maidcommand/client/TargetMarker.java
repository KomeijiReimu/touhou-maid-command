package dev.komeiji.maidcommand.client;

import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

record TargetMarker(float left, float top, float right, float bottom) {
    static TargetMarker project(RenderLevelStageEvent event, Entity target) {
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        boolean running = !target.level().tickRateManager().isEntityFrozen(target);
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(running);
        AABB box = target.getBoundingBox().move(target.getPosition(partialTick).subtract(target.position()));
        if (box.contains(eye)) {
            return null;
        }

        // The level pass uses camera-relative positions. Capture its matrices before the GUI switches to orthographic.
        Matrix4f viewProjection = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        Vector4f clip = new Vector4f();
        float left = 1;
        float top = 1;
        float right = 0;
        float bottom = 0;
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? box.minX : box.maxX;
            double y = (corner & 2) == 0 ? box.minY : box.maxY;
            double z = (corner & 4) == 0 ? box.minZ : box.maxZ;
            clip.set((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z), 1).mul(viewProjection);
            if (clip.w <= 0 || Math.abs(clip.z) > clip.w) {
                return null;
            }
            float u = (clip.x / clip.w + 1) * 0.5F;
            float v = (1 - clip.y / clip.w) * 0.5F;
            left = Math.min(left, u);
            top = Math.min(top, v);
            right = Math.max(right, u);
            bottom = Math.max(bottom, v);
        }
        if (left < 0 || top < 0 || right > 1 || bottom > 1) {
            return null;
        }

        // Occlusion belongs to target picking, not the owner's HUD for an existing lock.
        return new TargetMarker(left, top, right, bottom);
    }

    ScreenBounds toScreen(int screenWidth, int screenHeight, int spread) {
        float centerX = (left + right) * 0.5F * screenWidth;
        float centerY = (top + bottom) * 0.5F * screenHeight;
        float radiusX = Math.max(6, (right - left) * 0.5F * screenWidth) + 3 + spread;
        float radiusY = Math.max(6, (bottom - top) * 0.5F * screenHeight) + 3 + spread;
        int x0 = Math.round(centerX - radiusX);
        int y0 = Math.round(centerY - radiusY);
        int x1 = Math.round(centerX + radiusX);
        int y1 = Math.round(centerY + radiusY);
        if (x0 < 2 || y0 < 2 || x1 >= screenWidth - 2 || y1 >= screenHeight - 2) {
            return null;
        }
        return new ScreenBounds(x0, y0, x1, y1, Mth.clamp(Math.min(x1 - x0, y1 - y0) / 4, 6, 12));
    }

    record ScreenBounds(int left, int top, int right, int bottom, int leg) {
        boolean coincidesWith(ScreenBounds other) {
            return Math.abs(left - other.left) <= 2 && Math.abs(right - other.right) <= 2
                    && Math.abs(top - other.top) <= 2 && Math.abs(bottom - other.bottom) <= 2;
        }

        boolean overlapsCorners(int x, int y, int width, int height) {
            return x < right + 2 && x + width > left - 2 && y < bottom + 2 && y + height > top - 2
                    && (x < left + leg + 2 || x + width > right - leg - 2)
                    && (y < top + leg + 2 || y + height > bottom - leg - 2);
        }

        void draw(GuiGraphics graphics, boolean dashed, int color) {
            int inner = dashed ? 3 : leg;
            for (int corner = 0; corner < 4; corner++) {
                int dx = (corner & 1) == 0 ? 1 : -1;
                int dy = (corner & 2) == 0 ? 1 : -1;
                int x = dx > 0 ? left : right;
                int y = dy > 0 ? top : bottom;
                for (int padding = 1; padding >= 0; padding--) {
                    int ink = padding == 0 ? color : 0x8C1D1718;
                    stroke(graphics, x, y, x + dx * inner, y, padding, ink);
                    stroke(graphics, x, y, x, y + dy * inner, padding, ink);
                    if (dashed) {
                        stroke(graphics, x + dx * 5, y, x + dx * leg, y, padding, ink);
                        stroke(graphics, x, y + dy * 5, x, y + dy * leg, padding, ink);
                    }
                }
            }
        }

        private static void stroke(GuiGraphics graphics, int startX, int startY, int endX, int endY, int padding, int color) {
            graphics.fill(Math.min(startX, endX) - padding, Math.min(startY, endY) - padding,
                    Math.max(startX, endX) + 1 + padding, Math.max(startY, endY) + 1 + padding, color);
        }
    }
}
