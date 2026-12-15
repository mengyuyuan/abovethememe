package com.abovethememe.core.conceptknife;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.objectweb.asm.*;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Candidate IDs for client-side trails. A reference alone is not an emission. */
final class FlightParticleTypes {
    private FlightParticleTypes() {}
    private static final String SIMPLE=Type.getDescriptor(SimpleParticleType.class);
    private static final String HOLDER=Type.getDescriptor(ToolWorkHooks.PARTICLE_HOLDER);

    static Set<ResourceLocation> referenced(Entity entity) {
        return TYPES.get(entity.getClass());
    }

    private static final ClassValue<Set<ResourceLocation>> TYPES=new ClassValue<>() {
        @Override protected Set<ResourceLocation> computeValue(Class<?> type) {
            if (type==Entity.class || !Entity.class.isAssignableFrom(type)) return Set.of();
            var ids=new HashSet<>(get(type.getSuperclass()));
            String name=Type.getInternalName(type);
            try (var file=type.getResourceAsStream("/"+name+".class")) {
                if (file!=null) {
                    var reader=new ClassReader(file);
                    if (name.equals(reader.getClassName())) reader.accept(new Scan(type,ids),
                            ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            } catch (Exception | LinkageError unavailable) {
                // Keep references from readable base classes.
            }
            return Set.copyOf(ids);
        }
    };

    private static final class Scan extends ClassVisitor {
        final MethodVisitor fields;
        Scan(Class<?> type,Set<ResourceLocation> ids) {
            super(Opcodes.ASM9);
            fields=new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitFieldInsn(int op,String owner,String name,String desc) {
                    if (op!=Opcodes.GETSTATIC || !(desc.equals(SIMPLE) || desc.equals(HOLDER))) return;
                    if (owner.toLowerCase(Locale.ROOT).contains("client")) return;
                    try {
                        var source=Class.forName(owner.replace('/','.'),false,type.getClassLoader());
                        if (source!=ParticleTypes.class && !CONSTANTS.get(source).contains(name)) return;
                        var field=source.getDeclaredField(name);
                        if (!Type.getDescriptor(field.getType()).equals(desc)) return;
                        Object value=field.get(null);
                        if (desc.equals(HOLDER)) value=ToolWorkHooks.particleValue(value);
                        if (value instanceof SimpleParticleType particle) {
                            var id=BuiltInRegistries.PARTICLE_TYPE.getKey(particle);
                            if (id!=null && BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null)==particle)
                                ids.add(id);
                        }
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                        // Optional dependencies and stripped fields are not candidates.
                    }
                }
            };
        }

        @Override public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] exceptions) {
            return fields;
        }
    }

    // Reading a static field initializes its owner. Check side annotations and
    // the concrete particle declaration before touching any mod registry value.
    private static final ClassValue<Set<String>> CONSTANTS=new ClassValue<>() {
        @Override protected Set<String> computeValue(Class<?> type) {
            String name=Type.getInternalName(type);
            try (var file=type.getResourceAsStream("/"+name+".class")) {
                if (file==null) return Set.of();
                var reader=new ClassReader(file);
                if (!name.equals(reader.getClassName())) return Set.of();
                var fields=new HashSet<String>();
                var scan=new ClassVisitor(Opcodes.ASM9) {
                    boolean sided;
                    @Override public AnnotationVisitor visitAnnotation(String desc,boolean visible) {
                        if (desc.endsWith("/OnlyIn;") || desc.endsWith("/OnlyIns;")) sided=true;
                        return null;
                    }
                    @Override public FieldVisitor visitField(int access,String name,String desc,String sig,Object value) {
                        int flags=Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_PUBLIC;
                        if ((access & flags)==flags && (desc.equals(SIMPLE) || desc.equals(HOLDER) && sig!=null
                                && (sig.contains(SIMPLE) || sig.contains("L"+Type.getInternalName(ParticleType.class)+"<"))))
                            fields.add(name);
                        return null;
                    }
                };
                reader.accept(scan,ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return scan.sided ? Set.of() : Set.copyOf(fields);
            } catch (Exception | LinkageError unavailable) {
                return Set.of();
            }
        }
    };
}
