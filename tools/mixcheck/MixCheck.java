import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import org.objectweb.asm.util.CheckClassAdapter;
import org.spongepowered.asm.launch.MixinBootstrap; import org.spongepowered.asm.launch.platform.container.*;
import org.spongepowered.asm.mixin.*; import org.spongepowered.asm.mixin.transformer.*; import org.spongepowered.asm.service.*;
import java.io.*; import java.net.URL; import java.util.*;
public class MixCheck extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
  static IMixinTransformerFactory factory;
  public String getName(){return "MixCheck";} public boolean isValid(){return true;}
  public IClassProvider getClassProvider(){return this;} public IClassBytecodeProvider getBytecodeProvider(){return this;}
  public ITransformerProvider getTransformerProvider(){return null;} public IClassTracker getClassTracker(){return null;} public IMixinAuditTrail getAuditTrail(){return null;}
  public Collection<String> getPlatformAgents(){return List.of();} public IContainerHandle getPrimaryContainer(){return new ContainerHandleVirtual("mixcheck");}
  public InputStream getResourceAsStream(String n){return MixCheck.class.getClassLoader().getResourceAsStream(n);}
  public void offer(IMixinInternal i){ if(i instanceof IMixinTransformerFactory f) factory=f; super.offer(i);}
  public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel(){return MixinEnvironment.CompatibilityLevel.JAVA_22;}
  public URL[] getClassPath(){return new URL[0];}
  public Class<?> findClass(String n) throws ClassNotFoundException {return Class.forName(n,false,MixCheck.class.getClassLoader());}
  public Class<?> findClass(String n, boolean i) throws ClassNotFoundException {return Class.forName(n,i,MixCheck.class.getClassLoader());}
  public Class<?> findAgentClass(String n, boolean i) throws ClassNotFoundException {return findClass(n,i);}
  public ClassNode getClassNode(String n) throws ClassNotFoundException, IOException {return getClassNode(n,true,0);}
  public ClassNode getClassNode(String n, boolean t) throws ClassNotFoundException, IOException {return getClassNode(n,t,0);}
  public ClassNode getClassNode(String n, boolean t, int f) throws ClassNotFoundException, IOException { byte[] b=bytes(n); if(b==null) throw new ClassNotFoundException(n); ClassNode c=new ClassNode(); new ClassReader(b).accept(c,f); return c; }
  static byte[] bytes(String n) throws IOException { try(InputStream i=MixCheck.class.getClassLoader().getResourceAsStream(n.replace('.','/')+".class")){ return i==null?null:i.readAllBytes(); } }
  public static class Boot implements IMixinServiceBootstrap { public String getName(){return "MixCheck";} public String getServiceClassName(){return "MixCheck";} public void bootstrap(){} }
  record Key(String n) implements IPropertyKey {}
  public static class Props implements IGlobalPropertyService { static final Map<String,Object> M=new HashMap<>();
    public IPropertyKey resolveKey(String n){return new Key(n);} public <T> T getProperty(IPropertyKey k){return (T)M.get(((Key)k).n);} public void setProperty(IPropertyKey k,Object v){M.put(((Key)k).n,v);}
    public <T> T getProperty(IPropertyKey k,T d){return (T)M.getOrDefault(((Key)k).n,d);} public String getPropertyString(IPropertyKey k,String d){Object o=M.get(((Key)k).n);return o==null?d:o.toString();} }
  // args: configs (comma separated), then target classes. A target that fails throws.
  public static void main(String[] a) throws Exception {
    System.setProperty("mixin.service","MixCheck");
    MixinBootstrap.init();
    for(String c:a[0].split(",")) Mixins.addConfiguration(c);
    MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
    var m=MixinEnvironment.class.getDeclaredMethod("gotoPhase",MixinEnvironment.Phase.class); m.setAccessible(true); m.invoke(null,MixinEnvironment.Phase.INIT); m.invoke(null,MixinEnvironment.Phase.DEFAULT);
    IMixinTransformer t=factory.createTransformer(); int bad=0;
    for(int i=1;i<a.length;i++) { try {
      byte[] in=bytes(a[i]), out=t.transformClassBytes(a[i],a[i],in);
      StringWriter sw=new StringWriter(); ClassNode n=new ClassNode(); new ClassReader(out).accept(n,0); int ours=0; for(MethodNode x:n.methods) if(x.name.contains("paintedprophunt$")) ours++;
      CheckClassAdapter.verify(new ClassReader(out),MixCheck.class.getClassLoader(),false,new PrintWriter(sw));
      System.out.println((sw.toString().isEmpty()?"OK   ":"VERIFY ")+a[i]+" handlers="+ours+" "+sw.toString().lines().limit(5).toList()); if(!sw.toString().isEmpty()) bad++;
      Object cl=out; try(FileOutputStream f=new FileOutputStream("/tmp/mixcheck/"+a[i].substring(a[i].lastIndexOf('.')+1)+".class")){f.write(out);}
    } catch(Throwable e){ bad++; System.out.println("FAIL "+a[i]+" "+e); for(Throwable c=e.getCause();c!=null;c=c.getCause()) System.out.println("   caused by "+c);} }
    System.exit(bad==0?0:1);
  }
}
