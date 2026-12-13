package dev.inertialhotbar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Конфиг: .minecraft/config/inertialhotbar.json
 * Файл перечитывается "на лету" (раз в секунду), перезапуск игры не нужен.
 */
public final class HotbarConfig {
    // --- положение (в GUI-пикселях, относительно стандартного места) ---
    public boolean enabled = true;
    public float offsetX = 0f;       // + вправо, - влево
    public float offsetY = 0f;       // + вниз, - вверх
    public float scale = 1.0f;

    // --- инерция ---
    public boolean swayEnabled = true;
    public float swayStrength = 1.2f;     // пикселей смещения на 1° поворота камеры
    public float swayMaxOffset = 28f;     // максимум смещения, px
    public float swayRotation = 0.12f;    // градусов наклона на 1 px смещения (можно < 0, чтобы развернуть)
    public float swayStiffness = 90f;     // жёсткость пружины (больше = быстрее возвращается)
    public float swayDamping = 0.45f;     // 0..1: меньше = дольше раскачивается, 1 = без колебаний

    // --- прозрачность ---
    public boolean fadeEnabled = true;
    public float activeOpacity = 1.0f;    // сразу после смены предмета
    public float idleOpacity = 0.35f;     // в простое
    public float idleDelaySeconds = 2.0f; // через сколько секунд без смены слота начать гаснуть
    public float fadeSpeed = 6.0f;        // скорость плавного перехода

    // ---------------------------------------------------------------------

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("inertialhotbar.json");

    private static HotbarConfig current = new HotbarConfig();
    private static long knownModified = Long.MIN_VALUE;
    private static long nextCheckNanos = 0L;

    public static HotbarConfig get() {
        return current;
    }

    public static void reloadIfChanged() {
        long now = System.nanoTime();
        if (now < nextCheckNanos) return;
        nextCheckNanos = now + 1_000_000_000L;
        try {
            if (!Files.exists(FILE)) {
                save(current);
            }
            long modified = Files.getLastModifiedTime(FILE).toMillis();
            if (modified != knownModified) {
                load();
            }
        } catch (IOException ignored) {
        }
    }

    public static void load() {
        try (Reader r = Files.newBufferedReader(FILE)) {
            HotbarConfig loaded = GSON.fromJson(r, HotbarConfig.class);
            if (loaded != null) {
                loaded.sanitize();
                current = loaded;
            }
            knownModified = Files.getLastModifiedTime(FILE).toMillis();
        } catch (Exception e) {
            // битый JSON — оставляем прежние значения
            try {
                knownModified = Files.getLastModifiedTime(FILE).toMillis();
            } catch (IOException ignored) {
            }
        }
    }

    private static void save(HotbarConfig cfg) {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE)) {
                GSON.toJson(cfg, w);
            }
        } catch (IOException ignored) {
        }
    }

    private void sanitize() {
        scale = clamp(scale, 0.25f, 4f);
        swayStrength = clamp(swayStrength, 0f, 20f);
        swayMaxOffset = clamp(swayMaxOffset, 0f, 200f);
        swayStiffness = clamp(swayStiffness, 5f, 1000f);
        swayDamping = clamp(swayDamping, 0.05f, 2f);
        activeOpacity = clamp(activeOpacity, 0f, 1f);
        idleOpacity = clamp(idleOpacity, 0f, 1f);
        idleDelaySeconds = clamp(idleDelaySeconds, 0f, 600f);
        fadeSpeed = clamp(fadeSpeed, 0.1f, 100f);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
