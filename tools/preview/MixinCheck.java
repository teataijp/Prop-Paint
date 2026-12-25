import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import org.objectweb.asm.util.CheckClassAdapter;
import org.spongepowered.asm.launch.MixinBootstrap; import org.spongepowered.asm.launch.platform.container.*; import org.spongepowered.asm.logging.*; import org.spongepowered.asm.mixin.*; import org.spongepowered.asm.mixin.transformer.*; import org.spongepowered.asm.service.*;
import java.io.*; import java.util.*;

/** Applies every mixin config of the mod to the real game classes, client side included, and verifies the result. No game needed. Args: config names. */
public class MixinCheck {
    static IMixinTransformerFactory factory;
    static InputStream res(String n) { return MixinCheck.class.getClassLoader().getResourceAsStream(n); }
    public static byte[] bytes(String name) throws ClassNotFoundException, IOException { try (InputStream in = res(name.replace('.', '/') + ".class")) { if (in == null) throw new ClassNotFoundException(name); return in.readAllBytes(); } }

    public static class Boot implements IMixinServiceBootstrap { public String getName() { return "Check"; } public String getServiceClassName() { return "MixinCheck$Service"; } public void bootstrap() {} }
    public static class Props implements IGlobalPropertyService {
        record K(String n) implements IPropertyKey {} static final Map<IPropertyKey, Object> M = new HashMap<>();
        public IPropertyKey resolveKey(String n) { return new K(n); } @SuppressWarnings("unchecked") public <T> T getProperty(IPropertyKey k) { return (T) M.get(k); } public void setProperty(IPropertyKey k, Object v) { M.put(k, v); }
        @SuppressWarnings("unchecked") public <T> T getProperty(IPropertyKey k, T d) { return (T) M.getOrDefault(k, d); } public String getPropertyString(IPropertyKey k, String d) { Object o = M.get(k); return o == null ? d : o.toString(); }
    }
    public static class Service extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
        public String getName() { return "Check"; } public boolean isValid() { return true; } public IClassProvider getClassProvider() { return this; } public IClassBytecodeProvider getBytecodeProvider() { return this; } public ITransformerProvider getTransformerProvider() { return null; } public IClassTracker getClassTracker() { return null; } public IMixinAuditTrail getAuditTrail() { return null; }
        public Collection<String> getPlatformAgents() { return List.of(); } public IContainerHandle getPrimaryContainer() { return new ContainerHandleVirtual("check"); } public InputStream getResourceAsStream(String n) { return res(n); }
        @Override public void offer(IMixinInternal i) { if (i instanceof IMixinTransformerFactory f) factory = f; super.offer(i); }
        @Override public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel() { return MixinEnvironment.CompatibilityLevel.JAVA_21; }
        public java.net.URL[] getClassPath() { return new java.net.URL[0]; } public Class<?> findClass(String n) throws ClassNotFoundException { return Class.forName(n); } public Class<?> findClass(String n, boolean i) throws ClassNotFoundException { return Class.forName(n, i, getClass().getClassLoader()); } public Class<?> findAgentClass(String n, boolean i) throws ClassNotFoundException { return findClass(n, i); }
        public ClassNode getClassNode(String n) throws ClassNotFoundException, IOException { return getClassNode(n, true); } public ClassNode getClassNode(String n, boolean t) throws ClassNotFoundException, IOException { return getClassNode(n, t, 0); }
        public ClassNode getClassNode(String n, boolean t, int f) throws ClassNotFoundException, IOException { ClassNode c = new ClassNode(); new ClassReader(bytes(n)).accept(c, f); return c; }
        @Override protected ILogger createLogger(String n) { return new LoggerAdapterConsole(n) { { setDebugStream(null); } }; }
    }

    public static void main(String[] a) throws Exception {
        var ll = net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of()); // Sodium's plugin asks which mods there are
        for (String fn : new String[]{"loadingModList"}) { var f = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField(fn); f.setAccessible(true); f.set(null, ll); }
        MixinBootstrap.init();
        MixinEnvironment env = MixinEnvironment.getDefaultEnvironment(); env.setSide(MixinEnvironment.Side.CLIENT);
        for (String c : a) Mixins.addConfiguration(c);
        var m = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class); m.setAccessible(true); m.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer t = factory.createTransformer(); env.setActiveTransformer(t);
        try { Class.forName("com.llamalad7.mixinextras.MixinExtrasBootstrap").getMethod("init").invoke(null); } catch (ClassNotFoundException e) {} // only with Sodium
        int bad = 0; Set<String> targets = new TreeSet<>();
        for (String cfg : a) { var j = com.google.gson.JsonParser.parseReader(new InputStreamReader(res(cfg))).getAsJsonObject(); String pkg = j.get("package").getAsString();
            for (String k : List.of("mixins", "client")) if (j.has(k)) for (var e : j.getAsJsonArray(k)) { ClassNode n = new ClassNode(); new ClassReader(bytes(pkg + "." + e.getAsString())).accept(n, 0);
                for (AnnotationNode an : n.invisibleAnnotations) if (an.desc.endsWith("/Mixin;")) for (int i = 0; i < an.values.size(); i += 2) { Object v = an.values.get(i + 1); if (an.values.get(i).equals("value")) for (Object o : (List<?>) v) targets.add(((Type) o).getClassName()); if (an.values.get(i).equals("targets")) for (Object o : (List<?>) v) targets.add(o.toString().replace('/', '.')); } } }
        for (String n : targets) try {
            byte[] in = bytes(n), out = t.transformClassBytes(n, n, in);
            ClassNode before = new ClassNode(), after = new ClassNode(); new ClassReader(in).accept(before, 0); new ClassReader(out).accept(after, 0);
            Set<String> old = new HashSet<>(); for (MethodNode x : before.methods) old.add(x.name + x.desc);
            List<String> added = new ArrayList<>(); for (MethodNode x : after.methods) if (!old.contains(x.name + x.desc)) added.add(x.name);
            StringWriter w = new StringWriter(); int calls = 0;
            for (MethodNode x : after.methods) for (AbstractInsnNode q : x.instructions) if (q instanceof MethodInsnNode mi && mi.owner.equals(after.name) && added.contains(mi.name) && !added.contains(x.name)) { calls++; System.out.println("   " + x.name + " -> " + mi.name); }
            CheckClassAdapter.verify(new ClassReader(out), MixinCheck.class.getClassLoader(), false, new PrintWriter(w));
            boolean ok = w.toString().isEmpty() && in.length != out.length; if (!ok) bad++;
            System.out.println((ok ? "OK   " : "FAIL ") + n + "  added " + added.size() + " methods, " + calls + " hooks" + (w.toString().isEmpty() ? "" : "\n" + w.toString().lines().limit(12).toList()));
        } catch (Throwable e) { bad++; System.out.println("FAIL " + n); for (Throwable c = e; c != null; c = c.getCause()) System.out.println("     " + c); }
        System.out.println(bad == 0 ? "MIXINS OK" : "MIXINS FAILED: " + bad); System.exit(bad == 0 ? 0 : 1);
    }
}
