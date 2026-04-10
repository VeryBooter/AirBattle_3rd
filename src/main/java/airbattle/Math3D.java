/*
 * EN: Shared 3D math/vector utility helpers used across simulation and rendering code.
 * 中文：仿真与渲染共用的 3D 数学与向量工具函数集合。
 */
package airbattle;

import java.util.Random;

public final class Math3D {
    private Math3D() {}

    public record Vec3(double x, double y, double z) {}

    public static Vec3 add(Vec3 a, Vec3 b) {
        return new Vec3(a.x + b.x, a.y + b.y, a.z + b.z);
    }

    public static Vec3 sub(Vec3 a, Vec3 b) {
        return new Vec3(a.x - b.x, a.y - b.y, a.z - b.z);
    }

    public static Vec3 scale(Vec3 v, double s) {
        return new Vec3(v.x * s, v.y * s, v.z * s);
    }

    public static double magnitude(Vec3 v) {
        return Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z);
    }

    public static double distance(Vec3 a, Vec3 b) {
        return magnitude(sub(a, b));
    }

    public static double clamp(double value) {
        return clamp(value, 0.0, 1.0);
    }

    public static double clamp(double value, double low, double high) {
        if (value < low) {
            return low;
        }
        if (value > high) {
            return high;
        }
        return value;
    }

    public static Vec3 withNoise(Vec3 value, double sigma, Random rng) {
        return new Vec3(
                value.x + rng.nextGaussian() * sigma,
                value.y + rng.nextGaussian() * sigma,
                value.z + rng.nextGaussian() * sigma);
    }
}
