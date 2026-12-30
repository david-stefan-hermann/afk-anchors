package afkanchors.client.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * A chunk seen from above as a 16 × 16 picture, in map colours with a little relief: a block higher than its
 * northern or western neighbour is lit, one lower is shaded. Drawn from what the client has of the chunk, so only
 * chunks near the player get a picture; under a ceiling (the Nether) the picture is of the anchor's level.
 */
public final class ChunkTile implements AutoCloseable {
    private final TextureResources texture;

    private ChunkTile(TextureResources texture) {
        this.texture = texture;
    }

    /** Null when the client does not have the chunk. */
    public static ChunkTile of(ClientLevel level, ChunkPos chunk, int anchorY) {
        if (!level.hasChunk(chunk.x(), chunk.z())) return null;
        boolean ceiling = level.dimensionType().hasCeiling();
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, 16, 16, false);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int bx = chunk.getMinBlockX() + x, bz = chunk.getMinBlockZ() + z;
                int y = top(level, bx, bz, ceiling, anchorY), north = top(level, bx, bz - 1, ceiling, anchorY), west = top(level, bx - 1, bz, ceiling, anchorY);
                BlockState state = level.getBlockState(new BlockPos(bx, y, bz));
                MapColor colour = state.getMapColor(level, new BlockPos(bx, y, bz));
                int rgb = colour == null ? MapColor.NONE.col : colour.col;
                int r = (rgb >> 16) & 255, gr = (rgb >> 8) & 255, b = rgb & 255;
                if (rgb == 0) {
                    r = gr = b = 24;
                }
                if (y > north || y > west) {
                    r = Math.min(255, r * 5 / 4 + 8);
                    gr = Math.min(255, gr * 5 / 4 + 8);
                    b = Math.min(255, b * 5 / 4 + 8);
                } else if (y < north || y < west) {
                    r = r * 3 / 4;
                    gr = gr * 3 / 4;
                    b = b * 3 / 4;
                }
                image.setPixel(x, z, 0xFF000000 | (r << 16) | (gr << 8) | b);
            }
        }
        return new ChunkTile(TextureResources.from2dImage(() -> "AFK Anchors map tile", image));
    }

    /** The y of the block seen from above: the surface, or under a ceiling the first block below the anchor's level. */
    private static int top(ClientLevel level, int x, int z, boolean ceiling, int anchorY) {
        if (!ceiling) return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, anchorY + 1, z);
        for (int tries = 0; tries < 8 && level.getBlockState(pos).isAir(); tries++) pos.setY(pos.getY() - 1);
        return pos.getY();
    }

    public void draw(GuiGraphicsExtractor g, int x, int y, int size) {
        g.blit(texture.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST),
                x, y, x + size, y + size, 0f, 1f, 0f, 1f);
    }

    @Override
    public void close() {
        texture.close();
    }
}
