package net.createkombinat.block.entity;


/** Normalized solids distribution. Only the tanks own transferable material. */
public final class SuspensionField {
    private final int n;
    private final boolean mixer;
    private final float[] vx, vz, concentration, sludgeDepth, turbulence, radius, dx, dz;
    private final int[] cells;
    private int count;
    private float phase, overflow;

    public SuspensionField(int width, boolean mixer) {
        this.mixer = mixer;
        n = Math.max(6, width * 2);
        int size = n * n;
        cells = new int[size];
        vx = new float[size];
        vz = new float[size];
        concentration = new float[size];
        sludgeDepth = new float[size];
        turbulence = new float[size];
        radius = new float[size];
        dx = new float[size];
        dz = new float[size];
        for (int i = 0; i < size; i++) {
            float x = i % n + .5f - n / 2f, z = i / n + .5f - n / 2f;
            float r = (float) Math.hypot(x, z);
            radius[i] = r / (n / 2f);
            if (radius[i] > 1) continue;
            dx[i] = x / r;
            dz[i] = z / r;
            cells[count++] = i;
        }
    }

    public void seed(float density, float bed) {
        for (int k = 0; k < count; k++) {
            int i = cells[k];
            concentration[i] = Math.clamp(density * (mixer ? 1 : 1 - radius[i]), 0f, 1f);
            sludgeDepth[i] = mixer ? 0 : Math.clamp(bed, 0f, 1f);
        }
    }

    public void step(float feed, float rpm, float drain) {
        float flow = Math.clamp(feed, 0f, 6f);
        float speed = Math.min(1, Math.abs(rpm) / (mixer ? 32 : 4));
        phase = (phase + rpm * ((float) Math.PI / 600)) % (2 * (float) Math.PI);
        float cos = (float) Math.cos(phase), sin = (float) Math.sin(phase);
        float reach = Math.max(.18f, 4.5f / n);
        for (int k = 0; k < count; k++) {
            int i = cells[k];
            float r = radius[i];
            float blade = Math.max(0, 1 - 4 * Math.abs(dx[i] * sin - dz[i] * cos));
            float drag = speed * (.12f + .88f * blade);
            float spin = Math.copySign(drag * (mixer ? .34f : .062f), rpm);
            float radial = Math.min(.31f, flow * (n / 30f) * (.105f - .052f * r));
            if (mixer) radial *= .15f;
            vx[i] += .22f * (dx[i] * radial - dz[i] * spin - vx[i]);
            vz[i] += .22f * (dz[i] * radial + dx[i] * spin - vz[i]);
            turbulence[i] = Math.min(1, radial * 3 + (mixer ? speed : drag * .23f));
            if (r < reach)
                concentration[i] += Math.min(1, .74f * flow) * (1 - concentration[i]);
        }
        // Alternate sweep order to avoid a persistent directional bias.
        boolean reverse = sin < 0;
        for (int k = 0; k < count; k++) {
            int i = cells[reverse ? count - k - 1 : k];
            if (i % n != n - 1 && radius[i + 1] <= 1)
                transfer(i, i + 1, vx[i], vx[i + 1], speed);
            if (i + n < radius.length && radius[i + n] <= 1)
                transfer(i, i + n, vz[i], vz[i + n], speed);
        }
        float sum = 0;
        int rim = 0;
        for (int k = 0; k < count; k++) {
            int i = cells[k];
            if (mixer) {
                concentration[i] *= 1 - Math.clamp(drain * .005f, 0f, 1f);
                continue;
            }
            float settled = Math.min(1 - sludgeDepth[i], concentration[i] * .046f * (1 - turbulence[i]));
            concentration[i] -= settled;
            sludgeDepth[i] += settled * .012f;
            if (radius[i] < reach) sludgeDepth[i] *= 1 - speed * Math.clamp(drain * .15f, 0f, 1f);
            if (radius[i] > 1 - 2f / n) {
                sum += concentration[i];
                rim++;
                concentration[i] *= 1 - Math.min(.14f, .08f * flow);
            }
        }
        overflow = rim == 0 ? 0 : sum / rim;
    }

    private void transfer(int i, int j, float a, float b, float speed) {
        float v = (a + b) * .5f;
        float diffusion = .009f + (mixer ? .075f : .024f) * (turbulence[i] + turbulence[j]);
        float amount = v * concentration[v > 0 ? i : j] + diffusion * (concentration[i] - concentration[j]);
        amount = Math.clamp(amount, -Math.min(concentration[j], 1 - concentration[i]),
            Math.min(concentration[i], 1 - concentration[j]));
        concentration[i] -= amount;
        concentration[j] += amount;
        if (mixer || speed == 0) return;
        int outer = radius[i] > radius[j] ? i : j, inner = outer == i ? j : i;
        if (radius[i] == radius[j]) return;
        float scraped = Math.min(1 - sludgeDepth[inner], sludgeDepth[outer] * .12f * speed);
        sludgeDepth[outer] -= scraped;
        sludgeDepth[inner] += scraped;
    }

    public float overflow() { return overflow; }
    public float concentration(float x, float z) { return sample(concentration, x, z); }
    public float sludgeDepth(float x, float z) { return sample(sludgeDepth, x, z); }

    private float sample(float[] field, float x, float z) {
        float u = Math.clamp((x + 1) * n * .5f - .5f, 0f, n - 1f);
        float v = Math.clamp((z + 1) * n * .5f - .5f, 0f, n - 1f);
        int col = Math.min(n - 2, (int) u), row = Math.min(n - 2, (int) v);
        int i = row * n + col;
        u -= col;
        v -= row;
        return (1 - v) * ((1 - u) * field[i] + u * field[i + 1])
            + v * ((1 - u) * field[i + n] + u * field[i + n + 1]);
    }

    public byte[] snapshot() {
        byte[] bytes = new byte[2 * count + 2];
        bytes[0] = (byte) Math.round(phase * 128 / Math.PI);
        for (int k = 0; k < count; k++) {
            bytes[2 * k + 1] = (byte) Math.round(concentration[cells[k]] * 255);
            bytes[2 * k + 2] = (byte) Math.round(sludgeDepth[cells[k]] * 255);
        }
        bytes[bytes.length - 1] = (byte) Math.round(overflow * 255);
        return bytes;
    }

    public void restore(byte[] bytes) {
        if (bytes.length != 2 * count + 2) return;
        overflow = (bytes[bytes.length - 1] & 255) / 255f;
        phase = bytes[0] * (float) Math.PI / 128;
        for (int k = 0; k < count; k++) {
            concentration[cells[k]] = (bytes[2 * k + 1] & 255) / 255f;
            sludgeDepth[cells[k]] = (bytes[2 * k + 2] & 255) / 255f;
        }
    }
}
