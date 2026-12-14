package com.sofnt.messenger.scene3d;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws a Scene3d with OpenGL ES 2 into an off-screen buffer and hands the picture back as a Bitmap. Everything here must be called
 * from one thread (the "sofnt-3d" thread of Sofnt3dBackground): the GL context belongs to it.
 */
final class Scene3dRenderer {
    private static final String VERTEX = "uniform mat4 uMvp;uniform float uLit;attribute vec3 aPos;attribute vec2 aUv;attribute vec3 aNrm;"
            + "varying vec2 vUv;varying float vShade;"
            + "void main(){gl_Position=uMvp*vec4(aPos,1.0);vUv=aUv;"
            + "vShade=uLit>0.5?0.45+0.55*max(dot(normalize(aNrm),normalize(vec3(0.4,0.8,0.5))),0.0):1.0;}";
    private static final String FRAGMENT = "precision mediump float;uniform sampler2D uTex;uniform vec4 uColor;uniform float uUseTex;uniform float uMask;uniform float uBlend;"
            + "varying vec2 vUv;varying float vShade;"
            + "void main(){vec4 c=uColor;if(uUseTex>0.5){c*=texture2D(uTex,vUv);}if(uMask>0.5&&c.a<0.5){discard;}"
            + "gl_FragColor=vec4(c.rgb*vShade,uBlend>0.5?c.a:1.0);}";

    private static final class Chunk {
        int vbo, ibo, count, texture;
        float[] color;
        boolean lit, mask;
    }

    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface = EGL14.EGL_NO_SURFACE;
    private EGLConfig config;
    private int surfaceW, surfaceH;

    private int program, aPos, aUv, aNrm, uMvp, uColor, uLit, uTex, uUseTex, uMask, uBlend;
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Integer> textures = new ArrayList<>();
    private Scene3d scene;
    private final java.util.IdentityHashMap<byte[], Integer> layerTextures = new java.util.IdentityHashMap<>();
    private final FloatBuffer quadVerts = ByteBuffer.allocateDirect(4 * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final ShortBuffer quadIndex = (ShortBuffer) ByteBuffer.allocateDirect(6 * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(new short[]{0, 1, 2, 0, 2, 3}).position(0);

    private ByteBuffer pixels;
    private final Bitmap[] ring = new Bitmap[3];
    private int ringNext;

    /** Creates the GL context; false when this phone cannot do it. */
    boolean init() {
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (display == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(display, version, 0, version, 1)) {
                return false;
            }
            int[] attrs = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE};
            EGLConfig[] configs = new EGLConfig[1];
            int[] n = new int[1];
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) || n[0] < 1) {
                return false;
            }
            config = configs[0];
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            return context != EGL14.EGL_NO_CONTEXT && makeSurface(64, 64) && buildProgram();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean makeSurface(int w, int h) {
        if (surface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display, surface);
        }
        surface = EGL14.eglCreatePbufferSurface(display, config, new int[]{EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE}, 0);
        if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) {
            surface = EGL14.EGL_NO_SURFACE;
            return false;
        }
        surfaceW = w;
        surfaceH = h;
        return true;
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        return ok[0] == 0 ? 0 : s;
    }

    private boolean buildProgram() {
        int vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX), fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
        if (vs == 0 || fs == 0) {
            return false;
        }
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vs);
        GLES20.glAttachShader(program, fs);
        GLES20.glLinkProgram(program);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            return false;
        }
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aUv = GLES20.glGetAttribLocation(program, "aUv");
        aNrm = GLES20.glGetAttribLocation(program, "aNrm");
        uMvp = GLES20.glGetUniformLocation(program, "uMvp");
        uColor = GLES20.glGetUniformLocation(program, "uColor");
        uLit = GLES20.glGetUniformLocation(program, "uLit");
        uTex = GLES20.glGetUniformLocation(program, "uTex");
        uUseTex = GLES20.glGetUniformLocation(program, "uUseTex");
        uMask = GLES20.glGetUniformLocation(program, "uMask");
        uBlend = GLES20.glGetUniformLocation(program, "uBlend");
        return true;
    }

    // ---------------------------------------------------------------- scene upload

    /** Puts the meshes and textures of a scene on the GPU (null: just frees the previous one). */
    void setScene(Scene3d s) {
        freeScene();
        scene = s;
        if (s == null) {
            return;
        }
        for (byte[] img : s.images) {
            textures.add(uploadTexture(img));
        }
        for (Scene3d.Mesh whole : s.meshes) {
            for (Scene3d.Mesh m : Scene3d.splitForShortIndices(whole)) {
                int n = m.vertexCount();
                if (n == 0 || m.idx.length == 0) {
                    continue;
                }
                FloatBuffer fb = ByteBuffer.allocateDirect(n * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
                for (int i = 0; i < n; i++) {
                    fb.put(m.pos, i * 3, 3).put(m.uv, i * 2, 2).put(m.nrm, i * 3, 3);
                }
                fb.position(0);
                ShortBuffer ib = ByteBuffer.allocateDirect(m.idx.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
                for (int idx : m.idx) {
                    ib.put((short) idx);
                }
                ib.position(0);
                int[] ids = new int[2];
                GLES20.glGenBuffers(2, ids, 0);
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0]);
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 8 * 4, fb, GLES20.GL_STATIC_DRAW);
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1]);
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.idx.length * 2, ib, GLES20.GL_STATIC_DRAW);
                Chunk c = new Chunk();
                c.vbo = ids[0];
                c.ibo = ids[1];
                c.count = m.idx.length;
                c.texture = m.texture >= 0 && m.texture < textures.size() ? textures.get(m.texture) : 0;
                c.color = m.color;
                c.lit = m.lit;
                c.mask = m.mask;
                chunks.add(c);
            }
        }
    }

    private static int nearestPowerOfTwo(int v) {
        int low = Math.max(1, Integer.highestOneBit(v));
        int high = low << 1;
        return v - low < high - v ? low : high;
    }

    /** GL texture of an encoded image; sizes are brought to a power of two so that repeating and mipmaps work in GLES 2. 0 on failure. */
    private static int uploadTexture(byte[] encoded) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(encoded, 0, encoded.length, o);
            int sample = 1;
            while (o.outWidth / sample > 2048 || o.outHeight / sample > 2048) {
                sample *= 2;
            }
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeByteArray(encoded, 0, encoded.length, o);
            if (b == null) {
                return 0;
            }
            int w = Math.min(2048, nearestPowerOfTwo(b.getWidth())), h = Math.min(2048, nearestPowerOfTwo(b.getHeight()));
            if (w != b.getWidth() || h != b.getHeight()) {
                Bitmap scaled = Bitmap.createScaledBitmap(b, w, h, true);
                if (scaled != b) {
                    b.recycle();
                }
                b = scaled;
            }
            int[] id = new int[1];
            GLES20.glGenTextures(1, id, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
            b.recycle();
            return id[0];
        } catch (Throwable t) {
            return 0;
        }
    }

    private void freeScene() {
        for (Chunk c : chunks) {
            GLES20.glDeleteBuffers(2, new int[]{c.vbo, c.ibo}, 0);
        }
        chunks.clear();
        for (int t : textures) {
            if (t != 0) {
                GLES20.glDeleteTextures(1, new int[]{t}, 0);
            }
        }
        textures.clear();
        for (int t : layerTextures.values()) {
            if (t != 0) {
                GLES20.glDeleteTextures(1, new int[]{t}, 0);
            }
        }
        layerTextures.clear();
        scene = null;
    }

    // ---------------------------------------------------------------- drawing

    /**
     * One picture of the scene seen with `cam` (lens) and `view` (its position, e.g. turned by OrbitCamera), with the flat pictures
     * `layers` in front. The Bitmap is reused after three more calls.
     */
    Bitmap render(int w, int h, Scene3d.Camera cam, float[] view, List<Scene3d.Layer> layers) {
        if (scene == null || w < 2 || h < 2) {
            return null;
        }
        if ((w != surfaceW || h != surfaceH) && !makeSurface(w, h)) {
            return null;
        }
        float[] proj = Mat4.perspective(cam.yfov, w / (float) h, Math.max(0.001f, cam.znear), Math.max(cam.zfar, cam.znear * 2f));
        proj[5] = -proj[5]; // upside down on purpose: glReadPixels gives the bottom row first, a Bitmap wants the top one
        float[] mvp = Mat4.mul(proj, view);

        GLES20.glViewport(0, 0, w, h);
        GLES20.glClearColor(0.05f, 0.05f, 0.07f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE); // both sides are drawn: the y flip above turns every triangle around
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glUniform1i(uTex, 0);
        GLES20.glUniform1f(uBlend, 0f);
        for (Chunk c : chunks) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, c.vbo);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, c.ibo);
            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, 0);
            GLES20.glEnableVertexAttribArray(aUv);
            GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 32, 12);
            GLES20.glEnableVertexAttribArray(aNrm);
            GLES20.glVertexAttribPointer(aNrm, 3, GLES20.GL_FLOAT, false, 32, 20);
            GLES20.glUniform4f(uColor, c.color[0], c.color[1], c.color[2], c.color[3]);
            GLES20.glUniform1f(uLit, c.lit ? 1f : 0f);
            GLES20.glUniform1f(uMask, c.mask ? 1f : 0f);
            GLES20.glUniform1f(uUseTex, c.texture != 0 ? 1f : 0f);
            if (c.texture != 0) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, c.texture);
            }
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, c.count, GLES20.GL_UNSIGNED_SHORT, 0);
        }
        drawLayers(layers, view, mvp);
        if (pixels == null || pixels.capacity() != w * h * 4) {
            pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        }
        pixels.position(0);
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels);
        pixels.position(0);
        Bitmap bmp = ring[ringNext];
        if (bmp == null || bmp.getWidth() != w || bmp.getHeight() != h) {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            ring[ringNext] = bmp;
        }
        bmp.copyPixelsFromBuffer(pixels);
        ringNext = (ringNext + 1) % ring.length;
        return bmp;
    }

    /** The flat pictures: blended over the model, the farthest first; the texture of a picture is made once per picture object. */
    private void drawLayers(List<Scene3d.Layer> layers, float[] view, float[] mvp) {
        if (layers == null || layers.isEmpty()) {
            pruneLayerTextures(null);
            return;
        }
        final float[] vm = view;
        List<Scene3d.Layer> order = new ArrayList<>(layers);
        java.util.Collections.sort(order, (a, b) -> Float.compare(depthOf(vm, a), depthOf(vm, b))); // most negative z = farthest
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glUniform4f(uColor, 1f, 1f, 1f, 1f);
        GLES20.glUniform1f(uLit, 0f);
        GLES20.glUniform1f(uMask, 0f);
        GLES20.glUniform1f(uUseTex, 1f);
        GLES20.glUniform1f(uBlend, 1f);
        float[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
        for (Scene3d.Layer l : order) {
            Integer tex = layerTextures.get(l.image);
            if (tex == null) {
                tex = uploadTexture(l.image);
                layerTextures.put(l.image, tex);
            }
            if (tex == 0) {
                continue;
            }
            quadVerts.position(0);
            for (int i = 0; i < 4; i++) {
                quadVerts.put(l.corners, i * 3, 3).put(uv, i * 2, 2).put(0f).put(0f).put(1f);
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
            quadVerts.position(0);
            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, quadVerts);
            quadVerts.position(3);
            GLES20.glEnableVertexAttribArray(aUv);
            GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 32, quadVerts);
            quadVerts.position(5);
            GLES20.glEnableVertexAttribArray(aNrm);
            GLES20.glVertexAttribPointer(aNrm, 3, GLES20.GL_FLOAT, false, 32, quadVerts);
            quadIndex.position(0);
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, 6, GLES20.GL_UNSIGNED_SHORT, quadIndex);
        }
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glUniform1f(uBlend, 0f);
        pruneLayerTextures(order);
    }

    private static float depthOf(float[] view, Scene3d.Layer l) {
        float z = 0;
        for (int i = 0; i < 4; i++) {
            z += view[2] * l.corners[i * 3] + view[6] * l.corners[i * 3 + 1] + view[10] * l.corners[i * 3 + 2] + view[14];
        }
        return z / 4f;
    }

    /** Textures of pictures that are not in the scene any more are given back. */
    private void pruneLayerTextures(List<Scene3d.Layer> keep) {
        if (layerTextures.isEmpty()) {
            return;
        }
        java.util.Iterator<java.util.Map.Entry<byte[], Integer>> it = layerTextures.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<byte[], Integer> e = it.next();
            boolean used = false;
            for (int i = 0; keep != null && i < keep.size(); i++) {
                used |= keep.get(i).image == e.getKey();
            }
            if (!used) {
                if (e.getValue() != 0) {
                    GLES20.glDeleteTextures(1, new int[]{e.getValue()}, 0);
                }
                it.remove();
            }
        }
    }

    /** Frees the GL context and everything on it. */
    void release() {
        try {
            if (display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT && surface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, surface, surface, context);
                freeScene();
                if (program != 0) {
                    GLES20.glDeleteProgram(program);
                    program = 0;
                }
            }
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (surface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, surface);
                }
                if (context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context);
                }
                EGL14.eglTerminate(display);
            }
        } catch (Throwable ignore) {
            // nothing more to do
        }
        display = EGL14.EGL_NO_DISPLAY;
        context = EGL14.EGL_NO_CONTEXT;
        surface = EGL14.EGL_NO_SURFACE;
        for (int i = 0; i < ring.length; i++) {
            ring[i] = null;
        }
        pixels = null;
    }
}
