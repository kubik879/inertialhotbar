package dev.inertialhotbar;

/** Множитель прозрачности, который читает миксин. 1.0 = без изменений. */
public final class FadeState {
    public static volatile float alpha = 1.0f;

    private FadeState() {
    }
}
