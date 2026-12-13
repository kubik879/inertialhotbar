package dev.inertialhotbar;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3x2fStack;

/**
 * Ванильные элементы HUD оборачиваются: перед отрисовкой применяется общий сдвиг/наклон/масштаб,
 * после — откат. Сам хотбар рисует игра, мы только двигаем и (через миксин) делаем прозрачным.
 */
public final class InertialHotbarClient implements ClientModInitializer {

    /** Всё, что едет вместе с хотбаром. */
    private static final Identifier[] GROUP = {
            VanillaHudElements.HOTBAR,
            VanillaHudElements.ARMOR_BAR,
            VanillaHudElements.HEALTH_BAR,
            VanillaHudElements.FOOD_BAR,
            VanillaHudElements.AIR_BAR,
            VanillaHudElements.MOUNT_HEALTH,
            VanillaHudElements.INFO_BAR,
            VanillaHudElements.EXPERIENCE_LEVEL,
            VanillaHudElements.HELD_ITEM_TOOLTIP
    };

    // состояние анимации
    private static long lastUpdateNanos = 0L;
    private static long lastSwitchNanos = 0L;
    private static int lastSelected = -1;
    private static float alpha = Float.NaN;

    private static boolean hasLastRot = false;
    private static float lastYaw, lastPitch;
    private static float swayX, swayY, velX, velY;

    @Override
    public void onInitializeClient() {
        HotbarConfig.load();
        for (Identifier id : GROUP) {
            final boolean isHotbar = id.equals(VanillaHudElements.HOTBAR);
            HudElementRegistry.replaceElement(id,
                    original -> (graphics, delta) -> renderWrapped(original, isHotbar, graphics, delta));
        }
    }

    private static void renderWrapped(HudElement original, boolean isHotbar,
                                      GuiGraphicsExtractor g, DeltaTracker delta) {
        HotbarConfig.reloadIfChanged();
        HotbarConfig cfg = HotbarConfig.get();
        Minecraft mc = Minecraft.getInstance();

        if (!cfg.enabled || !(mc.getCameraEntity() instanceof Player player) || player.isSpectator()) {
            hasLastRot = false;
            original.extractRenderState(g, delta);
            return;
        }

        update(cfg, player);

        int cx = g.guiWidth() / 2;
        float pivotX = cx;
        float pivotY = g.guiHeight() - 11f;
        float angle = (float) Math.toRadians(swayX * cfg.swayRotation);

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(cfg.offsetX + swayX, cfg.offsetY + swayY);
        pose.translate(pivotX, pivotY);
        pose.rotate(angle);
        pose.scale(cfg.scale, cfg.scale);
        pose.translate(-pivotX, -pivotY);

        if (isHotbar) FadeState.alpha = Mth.clamp(alpha, 0f, 1f);
        try {
            original.extractRenderState(g, delta);
        } finally {
            FadeState.alpha = 1.0f;
            pose.popMatrix();
        }
    }

    // Вызывается из каждой обёртки; повторный вызов в том же кадре безвреден (dt≈0, дельты считаются от прошлых значений).
    private static void update(HotbarConfig cfg, Player player) {
        long now = System.nanoTime();
        float dt = lastUpdateNanos == 0L ? 0f : Mth.clamp((now - lastUpdateNanos) / 1.0e9f, 0f, 0.05f);
        lastUpdateNanos = now;

        int selected = player.getInventory().getSelectedSlot();
        if (selected != lastSelected) {
            lastSelected = selected;
            lastSwitchNanos = now;
        }

        updateFade(cfg, now, dt);
        updateSway(cfg, player, dt);
    }

    private static void updateFade(HotbarConfig cfg, long now, float dt) {
        if (Float.isNaN(alpha)) alpha = cfg.activeOpacity;

        float target = cfg.activeOpacity;
        if (cfg.fadeEnabled && (now - lastSwitchNanos) / 1.0e9 > cfg.idleDelaySeconds) {
            target = cfg.idleOpacity;
        }
        alpha += (target - alpha) * (1f - (float) Math.exp(-cfg.fadeSpeed * dt));
    }

    private static void updateSway(HotbarConfig cfg, Player player, float dt) {
        if (!cfg.swayEnabled) {
            swayX = swayY = velX = velY = 0f;
            hasLastRot = false;
            return;
        }

        float yaw = player.getYRot();
        float pitch = player.getXRot();
        if (!hasLastRot) {
            lastYaw = yaw;
            lastPitch = pitch;
            hasLastRot = true;
        }
        float dYaw = Mth.clamp(Mth.wrapDegrees(yaw - lastYaw), -90f, 90f);
        float dPitch = Mth.clamp(pitch - lastPitch, -90f, 90f);
        lastYaw = yaw;
        lastPitch = pitch;

        // Камера вправо/вниз -> элементы отстают влево/вверх
        swayX -= dYaw * cfg.swayStrength;
        swayY -= dPitch * cfg.swayStrength;

        float k = cfg.swayStiffness;
        float c = 2f * (float) Math.sqrt(k) * cfg.swayDamping;
        int steps = Math.max(1, (int) Math.ceil(dt * 240f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            velX += (-k * swayX - c * velX) * h;
            velY += (-k * swayY - c * velY) * h;
            swayX += velX * h;
            swayY += velY * h;
        }

        float max = cfg.swayMaxOffset;
        swayX = Mth.clamp(swayX, -max, max);
        swayY = Mth.clamp(swayY, -max, max);
    }
}
