import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.PrintWriter;

/** Writes every vanilla block with its default state, property values and per-state facts (light, opacity, collision boxes) for the preview tools. */
public class Dump {
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void main(String[] a) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        // An empty mod list is enough for NeoForge's registry hooks outside the game.
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.server.Bootstrap.bootStrap();
        try (PrintWriter w = new PrintWriter(a[0], "UTF-8")) {
            for (Block b : BuiltInRegistries.BLOCK) {
                StringBuilder s = new StringBuilder("B " + BuiltInRegistries.BLOCK.getKey(b));
                for (Property p : b.getStateDefinition().getProperties()) {
                    s.append(' ').append(p.getName()).append('=').append(p.getName(b.defaultBlockState().getValue(p))).append(':');
                    s.append(String.join("|", p.getPossibleValues().stream().map(v -> p.getName((Comparable) v)).toList().toString().replaceAll("[\\[\\] ]", "").split(",")));
                }
                w.println(s);
                for (BlockState st : b.getStateDefinition().getPossibleStates()) {
                    StringBuilder o = new StringBuilder("S ");
                    for (Property p : st.getProperties()) o.append(p.getName()).append('=').append(p.getName(st.getValue(p))).append(',');
                    o.append(' ').append(st.getLightEmission()).append(' ').append(st.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 1 : 0).append(' ').append(st.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)).append(' ');
                    VoxelShape c; try { c = st.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()); } catch (Throwable t) { c = net.minecraft.world.phys.shapes.Shapes.empty(); }
                    c.forAllBoxes((x, y, z, X, Y, Z) -> o.append(String.format(java.util.Locale.ROOT, "%.4g,%.4g,%.4g,%.4g,%.4g,%.4g;", x, y, z, X, Y, Z)));
                    w.println(o);
                }
            }
        }
    }
}
