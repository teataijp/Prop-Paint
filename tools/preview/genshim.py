#!/usr/bin/env python3
"""Writes stand-ins for the few LWJGL classes our client uses, bound straight to Mesa with java.lang.foreign, so the real Gl,
SkyRenderer, PostFx and MapRenderer classes run offline. Usage: genshim.py outdir"""
import sys, os
F = '''v glBindTexture i i;v glBlendFunc i i;v glClear i;v glClearColor f f f f;v glCullFace i;v glDepthFunc i;v glDisable i;v glEnable i;v glDrawArrays i i i;i glGetError;v glPolygonMode i i;v glTexParameteri i i i;v glViewport i i i i;v glActiveTexture i;v glBlendFuncSeparate i i i i;v glBindBuffer i i;v glAttachShader i i;v glBlendEquationSeparate i i;v glCompileShader i;i glCreateProgram;i glCreateShader i;v glDeleteProgram i;v glDeleteShader i;v glEnableVertexAttribArray i;v glLinkProgram i;v glUniform1f i f;v glUniform1i i i;v glUniform2f i f f;v glUniform3f i f f f;v glUniform4f i f f f f;v glUseProgram i;v glBindFramebuffer i i;v glBindRenderbuffer i i;v glBindVertexArray i;i glCheckFramebufferStatus i;v glFramebufferRenderbuffer i i i i;v glFramebufferTexture2D i i i i i;v glRenderbufferStorage i i i i;v glBindSampler i i;v glFinish'''
J = {'v': 'void', 'i': 'int', 'f': 'float'}; L = {'i': 'JAVA_INT', 'f': 'JAVA_FLOAT'}
b = []
for l in F.replace('\n', '').split(';'):
    r, n, *a = l.split(); ls = ','.join(L[x] for x in a)
    b.append('  private static final MethodHandle h_%s = h("%s", %s);' % (n, n, 'FunctionDescriptor.ofVoid(%s)' % ls if r == 'v' else 'FunctionDescriptor.of(JAVA_INT%s)' % (',' + ls if ls else '')))
    b.append('  public static %s %s(%s) { try { %sh_%s.invokeExact(%s); } catch (Throwable t) { throw new RuntimeException(t); } }' % (J[r], n, ', '.join('%s p%d' % (J[x], i) for i, x in enumerate(a)), '' if r == 'v' else 'return (int) ', n, ', '.join('p%d' % i for i in range(len(a)))))
body = '\n'.join(b)
base = '''package org.lwjgl.opengl;
import java.lang.foreign.*; import java.lang.invoke.*; import static java.lang.foreign.ValueLayout.*;
public class GL11C {
  static final Arena A = Arena.global(); static final Linker K = Linker.nativeLinker();
  static final SymbolLookup GLL = SymbolLookup.libraryLookup("libGL.so.1", A), EGL = SymbolLookup.libraryLookup("libEGL.so.1", A);
  static final MethodHandle PROC = K.downcallHandle(EGL.find("eglGetProcAddress").get(), FunctionDescriptor.of(ADDRESS, ADDRESS));
  static MethodHandle h(String n, FunctionDescriptor d) { try { MemorySegment s = (MemorySegment) PROC.invokeExact(A.allocateUtf8String(n)); if (s.address() == 0) s = GLL.find(n).get(); return K.downcallHandle(s, d); } catch (Throwable t) { throw new RuntimeException(n, t); } }
  static MethodHandle e(String n, FunctionDescriptor d) { return K.downcallHandle(EGL.find(n).get(), d); }
  /** Surfaceless core context. */
  public static void context(int major, int minor) { try {
    MemorySegment dpy = (MemorySegment) e("eglGetPlatformDisplay", FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS, ADDRESS)).invokeExact(0x31DD, MemorySegment.NULL, MemorySegment.NULL);
    int ok = (int) e("eglInitialize", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)).invokeExact(dpy, MemorySegment.NULL, MemorySegment.NULL);
    ok = (int) e("eglBindAPI", FunctionDescriptor.of(JAVA_INT, JAVA_INT)).invokeExact(0x30A2);
    MemorySegment at = A.allocateArray(JAVA_INT, 0x3098, major, 0x30FB, minor, 0x30FD, 1, 0x3038);
    MemorySegment cx = (MemorySegment) e("eglCreateContext", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)).invokeExact(dpy, MemorySegment.NULL, MemorySegment.NULL, at);
    ok = (int) e("eglMakeCurrent", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS)).invokeExact(dpy, MemorySegment.NULL, MemorySegment.NULL, cx);
    if (ok == 0) throw new IllegalStateException("no context");
  } catch (Throwable t) { throw new RuntimeException(t); } }
''' + body + '''
  static final MethodHandle PTR2 = null;
  static void ip(String n, int a, MemorySegment s) { try { cache(n, FunctionDescriptor.ofVoid(JAVA_INT, ADDRESS)).invokeExact(a, s); } catch (Throwable t) { throw new RuntimeException(t); } }
  static void iip(String n, int a, int b, MemorySegment s) { try { cache(n, FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, ADDRESS)).invokeExact(a, b, s); } catch (Throwable t) { throw new RuntimeException(t); } }
  static final java.util.Map<String, MethodHandle> C = new java.util.HashMap<>();
  static MethodHandle cache(String n, FunctionDescriptor d) { return C.computeIfAbsent(n, k -> h(n, d)); }
  static final MemorySegment T = A.allocate(4096, 16);
  static int gen(String n) { ip(n, 1, T); return T.get(JAVA_INT, 0); }
  static void del(String n, int id) { T.set(JAVA_INT, 0, id); ip(n, 1, T); }
  public static int glGenTextures() { return gen("glGenTextures"); } public static void glDeleteTextures(int t) { del("glDeleteTextures", t); }
  public static int glGenBuffers() { return gen("glGenBuffers"); } public static void glDeleteBuffers(int t) { del("glDeleteBuffers", t); }
  public static int glGenFramebuffers() { return gen("glGenFramebuffers"); } public static void glDeleteFramebuffers(int t) { del("glDeleteFramebuffers", t); }
  public static int glGenRenderbuffers() { return gen("glGenRenderbuffers"); } public static void glDeleteRenderbuffers(int t) { del("glDeleteRenderbuffers", t); }
  public static int glGenVertexArrays() { return gen("glGenVertexArrays"); } public static void glDeleteVertexArrays(int t) { del("glDeleteVertexArrays", t); }
  public static int glGetInteger(int n) { ip("glGetIntegerv", n, T); return T.get(JAVA_INT, 0); }
  public static void glGetIntegerv(int n, int[] o) { ip("glGetIntegerv", n, T); for (int i = 0; i < o.length; i++) o[i] = T.getAtIndex(JAVA_INT, i); }
  public static void glGetFloatv(int n, float[] o) { ip("glGetFloatv", n, T); for (int i = 0; i < o.length; i++) o[i] = T.getAtIndex(JAVA_FLOAT, i); }
  public static boolean glGetBoolean(int n) { ip("glGetBooleanv", n, T); return T.get(JAVA_BYTE, 0) != 0; }
  public static boolean glIsEnabled(int n) { try { return (byte) cache("glIsEnabled", FunctionDescriptor.of(JAVA_BYTE, JAVA_INT)).invokeExact(n) != 0; } catch (Throwable t) { throw new RuntimeException(t); } }
  public static void glDepthMask(boolean b) { try { cache("glDepthMask", FunctionDescriptor.ofVoid(JAVA_BYTE)).invokeExact((byte) (b ? 1 : 0)); } catch (Throwable t) { throw new RuntimeException(t); } }
  public static void glColorMask(boolean r, boolean g, boolean b, boolean a) { try { cache("glColorMask", FunctionDescriptor.ofVoid(JAVA_BYTE, JAVA_BYTE, JAVA_BYTE, JAVA_BYTE)).invokeExact((byte) (r ? 1 : 0), (byte) (g ? 1 : 0), (byte) (b ? 1 : 0), (byte) (a ? 1 : 0)); } catch (Throwable t) { throw new RuntimeException(t); } }
  public static int glGetTexParameteri(int a, int b) { iip("glGetTexParameteriv", a, b, T); return T.get(JAVA_INT, 0); }
  public static void glTexImage2D(int t, int l, int f, int w, int h, int b, int fm, int ty, long p) { try { cache("glTexImage2D", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_LONG)).invokeExact(t, l, f, w, h, b, fm, ty, p); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static void glVertexAttribPointer(int i, int n, int t, boolean z, int s, long p) { try { cache("glVertexAttribPointer", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_BYTE, JAVA_INT, JAVA_LONG)).invokeExact(i, n, t, (byte) (z ? 1 : 0), s, p); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static void glBufferData(int t, int[] d, int u) { try (Arena a = Arena.ofConfined()) { MemorySegment s = a.allocateArray(JAVA_INT, d); cache("glBufferData", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_LONG, ADDRESS, JAVA_INT)).invokeExact(t, (long) d.length * 4, s, u); } catch (Throwable x) { throw new RuntimeException(x); } }
  static int name(String n, int p, CharSequence s) { try (Arena a = Arena.ofConfined()) { return (int) cache(n, FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS)).invokeExact(p, a.allocateUtf8String(s.toString())); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static int glGetUniformLocation(int p, CharSequence s) { return name("glGetUniformLocation", p, s); }
  public static void glBindAttribLocation(int p, int i, CharSequence s) { try (Arena a = Arena.ofConfined()) { iip("glBindAttribLocation", p, i, a.allocateUtf8String(s.toString())); } }
  public static void glBindFragDataLocation(int p, int i, CharSequence s) { try (Arena a = Arena.ofConfined()) { iip("glBindFragDataLocation", p, i, a.allocateUtf8String(s.toString())); } }
  public static void glShaderSource(int s, CharSequence c) { try (Arena a = Arena.ofConfined()) { MemorySegment t = a.allocateUtf8String(c.toString()), pp = a.allocate(ADDRESS, t); cache("glShaderSource", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS)).invokeExact(s, 1, pp, MemorySegment.NULL); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static int glGetProgrami(int p, int n) { iip("glGetProgramiv", p, n, T); return T.get(JAVA_INT, 0); } public static int glGetShaderi(int p, int n) { iip("glGetShaderiv", p, n, T); return T.get(JAVA_INT, 0); }
  static String log(String n, int p) { try { cache(n, FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS)).invokeExact(p, 2000, T, T.asSlice(16)); return T.asSlice(16).getUtf8String(0); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static String glGetProgramInfoLog(int p, int m) { return log("glGetProgramInfoLog", p); } public static String glGetShaderInfoLog(int p, int m) { return log("glGetShaderInfoLog", p); }
  static void mat(String n, int l, float[] m) { try { MemorySegment.copy(m, 0, T, JAVA_FLOAT, 0, m.length); cache(n, FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, JAVA_BYTE, ADDRESS)).invokeExact(l, 1, (byte) 0, T); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static void glUniformMatrix3fv(int l, boolean t, float[] m) { mat("glUniformMatrix3fv", l, m); } public static void glUniformMatrix4fv(int l, boolean t, float[] m) { mat("glUniformMatrix4fv", l, m); }
  public static void glUniform4fv(int l, float[] v) { try (Arena a = Arena.ofConfined()) { cache("glUniform4fv", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, ADDRESS)).invokeExact(l, v.length / 4, a.allocateArray(JAVA_FLOAT, v)); } catch (Throwable x) { throw new RuntimeException(x); } }
  public static int[] read(int w, int h) { try (Arena a = Arena.ofConfined()) { MemorySegment s = a.allocate((long) w * h * 4, 4); cache("glReadPixels", FunctionDescriptor.ofVoid(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS)).invokeExact(0, 0, w, h, 0x1908, 0x1401, s); return s.toArray(JAVA_INT); } catch (Throwable x) { throw new RuntimeException(x); } }
}
'''
o = os.path.join(sys.argv[1], 'org/lwjgl/opengl'); os.makedirs(o, exist_ok=True)
open(o + '/GL11C.java', 'w').write(base); prev = 'GL11C'
for n in ['GL12C', 'GL13C', 'GL14C', 'GL15C', 'GL20C', 'GL21C', 'GL30C', 'GL31C', 'GL32C', 'GL33C']: open('%s/%s.java' % (o, n), 'w').write('package org.lwjgl.opengl; public class %s extends %s {}\n' % (n, prev)); prev = n
open(o + '/GLCapabilities.java', 'w').write('package org.lwjgl.opengl; public class GLCapabilities { public final boolean OpenGL33 = Boolean.getBoolean("gl33"); }\n')
open(o + '/GL.java', 'w').write('package org.lwjgl.opengl; public class GL { private static final GLCapabilities C = new GLCapabilities(); public static GLCapabilities getCapabilities() { return C; } }\n')
