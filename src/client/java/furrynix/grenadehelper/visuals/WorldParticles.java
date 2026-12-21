package furrynix.grenadehelper.visuals;

import furrynix.grenadehelper.config.UiSettings;
import furrynix.grenadehelper.ui.core.Colors;

import java.util.Random;

/** Recycles a fixed set of world-space sprites; camera movement never drags live particles along. */
final class WorldParticles {
    static final int CAPACITY = 250;
    private static final int SHAPES = 6;
    private final Random random = new Random();
    final Particle[] slots = new Particle[CAPACITY];
    int count;

    WorldParticles() {
        for (int i = 0; i < slots.length; i++) {
            slots[i] = new Particle();
        }
    }

    void clear() {
        count = 0;
    }

    void update(UiSettings.Particles settings, double x, double y, double z, float seconds, boolean reduceMotion) {
        int target = settings.enabled ? Math.min(CAPACITY, settings.count) : 0;
        float travel = reduceMotion ? 0F : seconds * settings.speed * 0.01F;
        for (int i = 0; i < target; i++) {
            Particle p = slots[i];
            if (i < count) {
                p.advance(settings.drift, seconds, travel);
                double dx = p.x - x, dy = p.y - y, dz = p.z - z;
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (p.age < p.life && distance > 2 && distance < 20) {
                    p.alpha = fade(p.age, p.life, (float) distance);
                    continue;
                }
            }
            p.spawn(random, x, y, z, settings.drift);
        }
        count = target;
    }

    static float fade(float age, float life, float distance) {
        float time = Math.min(age, life - age) / 0.7F;
        float range = Math.min((distance - 2F) / 1.5F, (20F - distance) / 4F);
        float t = Math.clamp(Math.min(time, range), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    static final class Particle {
        double x, y, z;
        float age, life, alpha;
        int shape, rainbow;
        private float vx, vz, speed, phase;

        private void spawn(Random random, double cx, double cy, double cz, UiSettings.Drift drift) {
            double distance = 2.5 + random.nextDouble() * 15.5;
            double height = random.nextDouble() * 5.0 + switch (drift) {
                case FLOAT -> -0.5;
                case FALL -> 1.5;
                case RISE -> -1.5;
            };
            height = Math.min(height, distance * 0.8);
            double planar = Math.sqrt(distance * distance - height * height);
            double angle = random.nextDouble() * Math.TAU;
            x = cx + Math.cos(angle) * planar;
            y = cy + height;
            z = cz + Math.sin(angle) * planar;
            vx = random.nextFloat() * 0.6F - 0.3F;
            vz = random.nextFloat() * 0.6F - 0.3F;
            speed = 0.4F + random.nextFloat() * 0.6F;
            phase = random.nextFloat() * (float) Math.TAU;
            life = 5F + random.nextFloat() * 6F;
            age = alpha = 0F;
            shape = random.nextInt(SHAPES);
            rainbow = Colors.fromHsv(random.nextFloat(), 0.48F, 1F);
        }

        private void advance(UiSettings.Drift drift, float seconds, float travel) {
            age += seconds;
            if (travel == 0F) {
                return;
            }
            x += vx * travel;
            z += vz * travel;
            float step = speed * travel;
            y += switch (drift) {
                case RISE -> step;
                case FALL -> -step;
                case FLOAT -> 0.45 * (Math.sin(phase + step) - Math.sin(phase));
            };
            phase += step;
        }
    }
}
