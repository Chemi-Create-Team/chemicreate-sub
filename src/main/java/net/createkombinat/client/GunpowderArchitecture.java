package net.createkombinat.client;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import static net.minecraft.world.level.block.Blocks.*;

/** Service road, glazed dispatch hall and lighting gantries around the working line. */
final class GunpowderArchitecture {
    private final ServerLevel level;
    private GunpowderArchitecture(ServerLevel level) { this.level = level; }
    static void build(ServerLevel level) { new GunpowderArchitecture(level).build(); }

    private void put(int x, int y, int z, Block block) {
        var pos = new BlockPos(x, y - 60, z);
        var old = level.getBlockState(pos);
        if (old.isAir() || old.is(GRASS_BLOCK) || old.is(DIRT) || old.is(IRON_BLOCK) && z == 20)
            level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private void build() {
        var beam = POLISHED_DEEPSLATE;
        var trim = CYAN_CONCRETE;
        for (int x = -8; x <= 104; x++) for (int z = -20; z <= 30; z++) {
            boolean road = z >= 23 || z <= -15 || x <= -4 || x >= 100;
            var tile = road ? GRAY_CONCRETE : x % 12 == 0 || z % 12 == 0 ? STONE_BRICKS : SMOOTH_STONE;
            if (z == 26 || z == -18) tile = x % 6 < 3 ? WHITE_CONCRETE : GRAY_CONCRETE;
            if (z == 22 || z == -14 || x == -3 || x == 99) tile = (x + z & 2) == 0 ? YELLOW_CONCRETE : BLACK_CONCRETE;
            if (z == 6 || z == -12) tile = x % 8 == 0 ? SEA_LANTERN : trim;
            put(x, -1, z, tile);
        }
        for (int x = 12; x <= 44; x++) {
            for (int y = 0; y <= 6; y++)
                put(x, y, 20, x % 4 == 0 || y == 0 ? beam : y == 6 ? trim : LIGHT_BLUE_STAINED_GLASS);
            for (int z = 8; z <= 20; z++)
                put(x, 8, z, z == 8 || z == 20 || x % 8 == 4 ? beam : TINTED_GLASS);
            put(x, 7, 21, x % 4 == 2 ? SEA_LANTERN : trim);
            put(x, 6, 21, beam);
        }
        // A backlit bay number on the south side.
        String[] glyph = {"1010001110010","1100001010110","1001101010010","1100001010010","1010001110111"};
        for (int x = 0; x < 17; x++) for (int y = 0; y < 7; y++)
            put(20+x, y, 21, x >= 2 && x < 15 && y > 0 && y < 6 && glyph[5-y].charAt(x-2)=='1' ? SEA_LANTERN : BLACK_CONCRETE);
        for (int x = -2; x <= 98; x += 20) {
            for (int z : new int[]{-13, 7}) {
                for (int y = 0; y < 13; y++) {
                    put(x, y, z, y == 2 || y == 10 ? YELLOW_CONCRETE : beam);
                    put(x+1, y, z, y < 2 ? POLISHED_ANDESITE : y == 9 ? SEA_LANTERN : trim);
                }
                for (int i = 1; i <= 3; i++) put(x, 8+i, z+(z<0?i:-i), beam);
            }
            for (int z = -13; z <= 7; z++) {
                put(x, 12, z, beam);
                put(x+1, 12, z, trim);
                put(x, 11, z, z % 4 == 0 ? SEA_LANTERN : POLISHED_ANDESITE);
            }
        }
        for (int x = -2; x <= 98; x++) {
            put(x, 12, -13, beam);
            put(x, 11, -12, CUT_COPPER);
            put(x, 10, -12, OXIDIZED_COPPER);
            put(x, 12, 7, beam);
            put(x, 11, 7, x % 5 == 0 ? SEA_LANTERN : trim);
        }
    }
}
