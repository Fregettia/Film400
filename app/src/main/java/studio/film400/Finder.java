package studio.film400;

import static android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
import static android.opengl.GLES30.*;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import java.nio.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

class Finder extends GLSurfaceView implements GLSurfaceView.Renderer {
  final Main host;
  volatile boolean grid, compare, paper;
  volatile int[] recipe = Grade.empty();
  volatile Lut lut;
  volatile float strength = 1;
  volatile boolean mirror, flip;
  volatile int extraTurn;
  volatile float grain = .38f, glow = .36f;
  volatile int rotation = 90;
  volatile float aspect = .75f;
  SurfaceTexture source;
  int program, cam, tex, w, h;
  Lut loaded;
  float[] mat = new float[16];

  Finder(Main m) {
    super(m);
    host = m;
    setEGLContextClientVersion(3);
    setRenderer(this);
    setRenderMode(RENDERMODE_WHEN_DIRTY);
  }

  int shader(int type, String code) {
    int s = glCreateShader(type);
    glShaderSource(s, code);
    glCompileShader(s);
    int[] ok = new int[1];
    glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0);
    if (ok[0] == 0) throw new IllegalStateException(glGetShaderInfoLog(s));
    return s;
  }

  int loc(String s) {
    return glGetUniformLocation(program, s);
  }

  public void onSurfaceCreated(GL10 g, EGLConfig c) {
    try {
      program = glCreateProgram();
      glAttachShader(
          program,
          shader(
              GL_VERTEX_SHADER,
              "#version 300 es\n"
                  + "out vec2 uv; void main(){vec2"
                  + " p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);uv=p;gl_Position=vec4(p*2.-1.,0.,1.);}"));
      glAttachShader(
          program,
          shader(
              GL_FRAGMENT_SHADER,
              "#version 300 es\n"
                  + "#extension GL_OES_EGL_image_external_essl3 : require\n"
                  + "precision highp float;\n"
                  + "uniform highp samplerExternalOES cameraTex;\n"
                  + "uniform highp sampler3D grade;\n"
                  + "uniform mat4 st;\n"
                  + "uniform mat2 rot;\n"
                  + "uniform vec2 crop,viewport;\n"
                  + "uniform vec4 tune;uniform float grid,paper,shade,amount,n,grain,glow;\n"
                  + "in vec2 uv;out vec4 color;\n"
                  + "vec3 fetchFrame(vec2 q){\n"
                  + " vec2 p=rot*((q-.5)*crop)+.5;\n"
                  + " return texture(cameraTex,(st*vec4(p.x,1.-p.y,0.,1.)).xy).rgb;\n"
                  + "}\n"
                  + "float noiseAt(vec2 q){\n"
                  + " vec3 p=fract(vec3(q.xyx)*.1031);p+=dot(p,p.yzx+33.33);\n"
                  + " return fract((p.x+p.y)*p.z);\n"
                  + "}\n"
                  + "void main(){\n"
                  + " vec3 rgb=fetchFrame(uv); vec3"
                  + " t=rgb*vec3(1.+tune.x+.5*tune.y,1.-tune.y,1.-tune.x+.5*tune.y);float"
                  + " y1=dot(t,vec3(.213,.715,.072));float"
                  + " skin=clamp(min((t.r-t.g)*10.6,(t.g-t.b)*14.2),0.,1.)*max(0.,1.-abs(y1-.57)/.44)*tune.w;float"
                  + " h1=max(0.,(y1-.53)/.47);"
                  + " rgb=clamp((t+skin*vec3(.035,.016,.047))/(1.+.22*h1*h1*tune.z),0.,1.);\n"
                  + " vec3 v=mix(rgb,texture(grade,(rgb*(n-1.)+.5)/n).rgb,amount);\n"
                  + " if(glow>0.){\n"
                  + "  float halo=0.;\n"
                  + "  for(int i=0;i<12;++i){\n"
                  + "   float a=float(i)*2.39996;\n"
                  + "   vec2 off=vec2(cos(a),sin(a))*sqrt(float(i)+.5)*.0028*viewport.x/viewport;\n"
                  + "   halo+=smoothstep(.69,.99,dot(fetchFrame(clamp(uv+off,0.,1.)),vec3(.2126,.7152,.0722)));\n"
                  + "  }\n"
                  + "  v+=(1.-v)*vec3(.48,.255,.145)*glow*(halo/12.);\n"
                  + " }\n"
                  + " if(grain>0.){\n"
                  + "  float y=dot(v,vec3(.25,.5,.25));\n"
                  + "  vec2 px=gl_FragCoord.xy;\n"
                  + "  float g=noiseAt(px)+noiseAt(px+67.)+noiseAt(px+171.)-1.5;\n"
                  + "  v+=g*grain*.060*(.22+3.12*y*(1.-y));\n"
                  + " }\n"
                  + " vec2 rad=uv*2.-1.;float r2=dot(rad,rad)*.5;v*=1.-shade*r2*r2;float"
                  + " radius=viewport.x*"
                  + Superellipse.FINDER_RADIUS
                  + ";\n"
                  + " vec2 edge=abs(uv-.5)*viewport-.5*viewport+radius;\n"
                  + " vec2 q=max(edge,vec2(0.))/radius; float curve=dot(q*q,q); float"
                  + " aa=max(fwidth(curve)*.6,.0001); float mask=smoothstep(1.-aa,1.+aa,curve);\n"
                  + " vec3 bg=mix(vec3(.188,.161,.20),vec3(.933,.894,.824),paper);\n"
                  + " if(grid>0.){vec2"
                  + " dist=abs(abs(uv-.5)-.16666667)*viewport;v=mix(v,vec3(1.),.42*(1.-smoothstep(.3,1.6,min(dist.x,dist.y))));}\n"
                  + " color=vec4(mix(v,bg,mask),1.);\n"
                  + "}\n"));
      glLinkProgram(program);
      int[] ok = new int[1];
      glGetProgramiv(program, GL_LINK_STATUS, ok, 0);
      if (ok[0] == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
      glUseProgram(program);
      glUniform1i(loc("cameraTex"), 0);
      glUniform1i(loc("grade"), 1);
      int[] ids = new int[2];
      glGenTextures(2, ids, 0);
      cam = ids[0];
      tex = ids[1];
      loaded = null;
      glBindTexture(GL_TEXTURE_EXTERNAL_OES, cam);
      for (int k : new int[] {GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER})
        glTexParameteri(GL_TEXTURE_EXTERNAL_OES, k, GL_LINEAR);
      source = new SurfaceTexture(cam);
      source.setOnFrameAvailableListener(x -> requestRender());
      SurfaceTexture ready = source;
      post(() -> host.ready(ready));
    } catch (Exception e) {
      android.util.Log.e("Film400", "GL", e);
      program = 0;
      post(() -> host.msg("设备不支持此取景着色器"));
    }
  }

  public void onSurfaceChanged(GL10 g, int width, int height) {
    w = width;
    h = height;
    glViewport(0, 0, w, h);
  }

  public void onDrawFrame(GL10 g) {
    Lut l = lut;
    if (program == 0 || source == null || l == null) return;
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_EXTERNAL_OES, cam);
    source.updateTexImage();
    source.getTransformMatrix(mat);
    glUniformMatrix4fv(loc("st"), 1, false, mat, 0);
    int turn = Optics.turn(mat, rotation, extraTurn);
    double a = Math.toRadians(turn);
    float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
    glUniformMatrix2fv(loc("rot"), 1, false, new float[] {cs, sn, -sn, cs}, 0);
    glUniform2f(loc("viewport"), w, h);
    float r = w / (h * aspect);
    glUniform2f(
        loc("crop"),
        Optics.horizontal(mat, mirror, flip, extraTurn) * Math.min(1, r),
        Optics.vertical(extraTurn) * Math.min(1, 1 / r));
    glActiveTexture(GL_TEXTURE1);
    glBindTexture(GL_TEXTURE_3D, tex);
    if (loaded != l) {
      glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
      for (int k : new int[] {GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER})
        glTexParameteri(GL_TEXTURE_3D, k, GL_LINEAR);
      for (int k : new int[] {GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T, GL_TEXTURE_WRAP_R})
        glTexParameteri(GL_TEXTURE_3D, k, GL_CLAMP_TO_EDGE);
      glTexImage3D(
          GL_TEXTURE_3D,
          0,
          GL_RGB8,
          l.n,
          l.n,
          l.n,
          0,
          GL_RGB,
          GL_UNSIGNED_BYTE,
          ByteBuffer.allocateDirect(l.data.length).put(l.data).rewind());
      loaded = l;
    }
    int[] params = recipe;
    float show = compare ? 0 : 1;
    glUniform1f(loc("grid"), grid ? 1 : 0);
    glUniform1f(loc("paper"), paper ? 1 : 0);
    glUniform1f(loc("shade"), Grade.falloff[params[8]] * show);
    glUniform4f(
        loc("tune"),
        Grade.warmth(params) * .004f * show,
        params[3] * .003f * show,
        params[4] * .01f * show,
        params[5] * .01f * show);
    glUniform1f(loc("grain"), grain * show);
    glUniform1f(loc("glow"), glow * show);
    glUniform1f(loc("amount"), strength * show);
    glUniform1f(loc("n"), l.n);
    glDrawArrays(GL_TRIANGLES, 0, 3);
  }
}
