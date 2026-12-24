package net.createkombinat.ponder;

import net.createkombinat.CreateKombinat;
import net.createkombinat.ResourceStack;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.world.phys.Vec3;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;

/** Ponder uses namespace-first keys and ignores .text() fallbacks outside editing mode. */
public final class PonderText {
    private static final String AUTHOR_PREFIX = "ponder." + CreateKombinat.MOD_ID + ".";
    public static final String SHARED_PREFIX = CreateKombinat.MOD_ID + ".ponder.shared.";
    private PonderText() { }

    public static ResourceLocation key(String authorKey) {
        if (!authorKey.startsWith(AUTHOR_PREFIX)) throw new IllegalArgumentException(authorKey);
        return CreateKombinat.location(authorKey.substring(AUTHOR_PREFIX.length()));
    }

    public static String title(String authorKey, String fallback) {
        String sharedKey = SHARED_PREFIX + key(authorKey).getPath();
        return I18n.exists(sharedKey) ? I18n.get(sharedKey) : fallback;
    }

    public static void caption(SceneBuilder scene, Vec3 target, String authorKey, int ticks, Object... arguments) {
        caption(scene, target, authorKey, ticks, PonderPalette.BLUE, arguments);
    }

    public static void caption(SceneBuilder scene, Vec3 target, String authorKey, int ticks, PonderPalette palette, Object... arguments) {
        String shared = SHARED_PREFIX + key(authorKey).getPath();
        int count = I18n.exists(shared + ".lesson_pages.count") ? Integer.parseInt(I18n.get(shared + ".lesson_pages.count")) : 1;
        for (int page = 0; page < count; page++) {
            String selected = I18n.exists(shared + ".lesson_pages.count") ? authorKey + ".lesson_pages." + page : authorKey;
            String text = I18n.get(SHARED_PREFIX + key(selected).getPath(), arguments);
            int readingTime = 35 + text.codePoints().map(point -> point > 255 ? 2 : 1).sum();
            int duration = Math.clamp(readingTime + 8, Math.clamp(ticks / count, 65, 90), 205);
            if (target != null) {
                var focus = scene.getScene().getSceneBuildingUtil().select().position(BlockPos.containing(target.add(0, -1e-5, 0)));
                scene.overlay().showOutline(palette, "lesson_focus", focus, duration);
                if (page == 0) scene.idle(6);
            }
            var window = scene.overlay().showText(duration).sharedText(key(selected), arguments);
            if (target == null) window.independent(40); else window.pointAt(target);
            window.placeNearTarget();
            if (page == 0) window.attachKeyFrame();
            scene.idle(duration + 12);
        }
    }

    public static void arrow(SceneBuilder scene, Vec3 from, Vec3 to, PonderPalette color) {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < .04) return;
        Vec3 direction = delta.normalize();
        Vec3 side = direction.cross(Math.abs(direction.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(.15);
        for (int i = 0; i < 6; i++) {
            scene.overlay().showBigLine(color, from.lerp(to, i / 6d), from.lerp(to, (i + 1) / 6d), 32 - i * 2);
            scene.idle(2);
        }
        Vec3 back = to.subtract(direction.scale(.25));
        scene.overlay().showBigLine(color, to, back.add(side), 20);
        scene.overlay().showBigLine(color, to, back.subtract(side), 20);
    }

    public static void build(SceneBuilder scene, SceneBuildingUtil util, int x0, int y0, int z0, int x1, int y1, int z1, Direction direction) {
        for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
            scene.world().showSection(util.select().fromTo(x0, y, z0, x1, y, z1), direction);
            scene.idle(Math.abs(y1-y0) > 6 ? 4 : 9);
        }
    }

    public static void register(SharedTextRegistrationHelper helper) {
        ResourceStack.object(PonderText.class, "/assets/" + CreateKombinat.MOD_ID + "/lang/en_us.json").entrySet().stream()
            .filter(entry -> entry.getKey().startsWith(SHARED_PREFIX))
            .forEach(entry -> helper.registerSharedText(entry.getKey().substring(SHARED_PREFIX.length()), entry.getValue().getAsString()));
    }
    /** Starts the scene at an absolute camera yaw (Ponder's default is 145, which looks at the north and west faces; -35 looks at the south and east faces). */
    public static void startYaw(SceneBuilder scene, float yaw) {
        scene.addInstruction(s -> s.getTransform().yRotation.startWithValue(yaw));
    }
}
