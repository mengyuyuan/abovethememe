package com.abovethememe.photo;

import com.abovethememe.mixin.client.PhotoChannels;
import com.abovethememe.mixin.client.PhotoSoundAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import java.util.*;
import static org.lwjgl.opengl.GL30.*;

/** The same distance drives the colour, the sound field and the view from another player. */
final class PhotoFade {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final PhotoPlate scene=new PhotoPlate();
    private static final Set<SoundInstance> preview=Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean attenuating,disabled;
    private static int shader,vao,depthUniform;

    static float ease(double x,double lo,double hi) {
        double u=Mth.clamp((x-lo)/(hi-lo),0,1);
        return (float)(u*u*(3-2*u));
    }
    private static boolean studio() {
        return mc.level!=null && mc.player!=null && mc.level.dimension()==Photos.STUDIO;
    }
    private static double distance() {
        if (!studio() || PhotoView.active()) return 0;
        if (Viewer.lost()) return PhotoMargin.LIMIT;
        return PhotoMargin.depth(mc.player.getX(),mc.player.getZ());
    }
    static float visibility(Entity person) {
        if (!studio() || person==mc.player) return 1;
        int[] entries=Viewer.clock().getIntArray("Fading");
        for (int i=0;i+1<entries.length;i+=2)
            if (entries[i]==person.getId()) return 1-ease(entries[i+1]/256.,0,32);
        return 1;
    }

    static boolean mute(SoundInstance sound) {
        if (sound==null || sound.getSource()==SoundSource.MASTER) return false;
        if (PhotoPlayback.previewing) preview.add(sound);
        return distance()>=16;
    }
    static void audio() {
        boolean approach=PhotoPass.approaching() && !studio();
        float real=approach?1-PhotoPass.progress():1-ease(distance(),8,16);
        if (!approach && !attenuating && real==1) return;
        float paper=approach?.55f+.45f*PhotoPass.progress():real;
        var engine=((PhotoSoundAccess)(Object)mc.getSoundManager()).above$engine();
        ((PhotoChannels)(Object)engine).above$channels().forEach((sound,handle)->{
            var source=sound.getSource();
            if (source==SoundSource.MASTER || source==SoundSource.MUSIC || source==SoundSource.RECORDS) return;
            float gain=sound instanceof PhotoRain || preview.contains(sound)?paper:real;
            float volume=Mth.clamp(sound.getVolume()*mc.options.getSoundSourceVolume(source),0,1)*gain;
            handle.execute(c->c.setVolume(volume));
        });
        attenuating=approach || real<1;
    }
    static void clear() {
        scene.close();
        preview.clear();
        if (shader!=0) glDeleteProgram(shader);
        if (vao!=0) glDeleteVertexArrays(vao);
        shader=vao=0;
    }

    static void world(PoseStack stack,float partial) {
        PhotoPass.world();
        if (!studio() || PhotoView.active()) return;
        if (Viewer.lost()) {
            scene.close();
            GrayRoad.render(stack,partial);
            return;
        }
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        double depth=PhotoMargin.depth(eye.x,eye.z);
        if (depth==0) { scene.close();return; }
        if (!prepare() || !scene.take(2560)) {
            if (depth>=24) GrayRoad.render(stack,partial);
            return;
        }
        if (depth>16) GrayRoad.render(stack,partial);
        composite((float)depth);
    }

    private static int compile(int type,String code) {
        int id=glCreateShader(type);
        glShaderSource(id,code);
        glCompileShader(id);
        if (glGetShaderi(id,GL_COMPILE_STATUS)==GL_TRUE) return id;
        var error=new IllegalStateException(glGetShaderInfoLog(id));
        glDeleteShader(id);
        throw error;
    }
    private static boolean prepare() {
        if (disabled) return false;
        if (shader!=0) return true;
        int vs=0,fs=0;
        try {
            vs=compile(GL_VERTEX_SHADER,"""
                #version 150
                out vec2 uv;
                void main() {
                    vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
                    uv=vec2(p.x,1.0-p.y);
                    gl_Position=vec4(p*2.0-1.0,0.0,1.0);
                }
                """);
            fs=compile(GL_FRAGMENT_SHADER,"""
                #version 150
                in vec2 uv;
                out vec4 frag;
                uniform sampler2D image;
                uniform float distanceOut;
                void main() {
                    vec3 c=texture(image,uv).rgb;
                    float l=dot(c,vec3(.2126,.7152,.0722));
                    float sky=1.0-smoothstep(.30,.83,uv.y);
                    c=mix(c,vec3(l),smoothstep(0.0,8.0,distanceOut));
                    c=mix(c,vec3(.782,.795,.801),(.10+.55*sky)*smoothstep(8.0,22.0,distanceOut));
                    // Repetition gathers at the horizon before replacing the path underfoot.
                    float path=smoothstep(.45,.97,uv.y);
                    float weight=1.0-smoothstep(16.0+7.0*path,27.0+4.5*path,distanceOut);
                    frag=vec4(c,weight);
                }
                """);
            shader=glCreateProgram();
            glAttachShader(shader,vs);
            glAttachShader(shader,fs);
            glLinkProgram(shader);
            if (glGetProgrami(shader,GL_LINK_STATUS)!=GL_TRUE) throw new IllegalStateException(glGetProgramInfoLog(shader));
            depthUniform=glGetUniformLocation(shader,"distanceOut");
            vao=glGenVertexArrays();
            return true;
        } catch (IllegalStateException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Photo margin colour unavailable",e);
            disabled=true;
            clear();
            return false;
        } finally {
            if (vs!=0) glDeleteShader(vs);
            if (fs!=0) glDeleteShader(fs);
        }
    }
    private static void composite(float depth) {
        int program=glGetInteger(GL_CURRENT_PROGRAM),array=glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int active=glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int tex=glGetInteger(GL_TEXTURE_BINDING_2D);
        boolean z=glIsEnabled(GL_DEPTH_TEST),blend=glIsEnabled(GL_BLEND);
        int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB);
        int sa=glGetInteger(GL_BLEND_SRC_ALPHA),da=glGetInteger(GL_BLEND_DST_ALPHA);
        try {
            glDisable(GL_DEPTH_TEST);
            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
            glUseProgram(shader);
            glUniform1f(depthUniform,depth);
            glBindVertexArray(vao);
            glBindTexture(GL_TEXTURE_2D,scene.texture());
            glDrawArrays(GL_TRIANGLES,0,3);
        } finally {
            glBindTexture(GL_TEXTURE_2D,tex);
            glActiveTexture(active);
            glBindVertexArray(array);
            glUseProgram(program);
            glBlendFuncSeparate(src,dst,sa,da);
            if (!blend) glDisable(GL_BLEND);
            if (z) glEnable(GL_DEPTH_TEST);
        }
    }
}
