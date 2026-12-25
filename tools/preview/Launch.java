import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** Loads the game classes through the real mixin transformer, then starts the check with them. */
public class Launch {
    static class Loader extends ClassLoader {
        final IMixinTransformer t;
        Loader(IMixinTransformer t) { super(Launch.class.getClassLoader()); this.t = t; }
        @Override protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
            if (!(n.startsWith("net.minecraft.") || n.startsWith("com.mojang.") || n.startsWith("com.paintedprophunt.") || n.startsWith("net.neoforged.neoforge.") || n.startsWith("net.neoforged.fml.") || n.startsWith("net.caffeinemc.") || n.startsWith("net.fabricmc.fabric"))) return super.loadClass(n, resolve);
            synchronized (getClassLoadingLock(n)) {
                Class<?> c = findLoadedClass(n);
                if (c == null) try { byte[] in = MixinCheck.bytes(n), out = n.contains(".mixin.") ? in : t.transformClassBytes(n, n, in); out = open(out); c = defineClass(n, out, 0, out.length); } catch (java.io.IOException e) { throw new ClassNotFoundException(n, e); }
                return c;
            }
        }
    }
    /** What NeoForge's access transformers do for its own classes, for everything. */
    static byte[] open(byte[] in) {
        var n = new org.objectweb.asm.tree.ClassNode(); new org.objectweb.asm.ClassReader(in).accept(n, 0); n.access = n.access & ~6 | 1;
        n.methods.forEach(m -> { if ((m.access & 2) == 0) m.access = m.access & ~4 | 1; }); n.fields.forEach(f -> { if ((f.access & 2) == 0) f.access = f.access & ~4 | 1; }); n.innerClasses.forEach(i -> i.access = i.access & ~6 | 1);
        var w = new org.objectweb.asm.ClassWriter(0); n.accept(w); return w.toByteArray();
    }
    public static void main(String[] a) throws Exception {
        java.io.PrintStream out = System.out; System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream()));
        MixinBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT); Mixins.addConfiguration("paintedprophunt.render.mixins.json");
        var m = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class); m.setAccessible(true); m.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Loader l = new Loader(MixinCheck.factory.createTransformer()); Thread.currentThread().setContextClassLoader(l); System.setOut(out);
        l.loadClass("com.paintedprophunt.render.client.Check").getMethod("main", String[].class).invoke(null, (Object) a);
        System.exit(0);
    }
}
