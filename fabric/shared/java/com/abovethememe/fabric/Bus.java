package com.abovethememe.fabric;

import com.abovethememe.AboveTheMemeMod;
import java.io.*;
import java.lang.annotation.*;
import java.lang.invoke.*;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** The Fabric adapters post into the mod's existing priority and cancellation ordering.
 * Attach handlers once during init. A hot tick uses an immutable dispatch array. */
public final class Bus {
    public enum Priority { HIGHEST, HIGH, NORMAL, LOW, LOWEST }
    public enum TriState { FALSE, DEFAULT, TRUE }
    @Target(ElementType.METHOD) @Retention(RetentionPolicy.RUNTIME)
    public @interface Listen {
        Priority priority() default Priority.NORMAL;
        boolean receiveCanceled() default false;
    }
    public static class Event {
        public enum Result { DENY, DEFAULT, ALLOW }
        private boolean canceled;
        private Result result=Result.DEFAULT;
        public boolean isCanceled() { return canceled; }
        public boolean isCancelable() { return true; }
        public void setCanceled(boolean value) { canceled=value; }
        public Result getResult() { return result; }
        public void setResult(Result value) { result=value; }
        public void setResult(TriState value) { result=value==TriState.FALSE?Result.DENY:value==TriState.TRUE?Result.ALLOW:Result.DEFAULT; }
    }

    private record Listener(Class<?> type,Priority priority,boolean canceled,Consumer<Event> action) {}
    private final ArrayList<Listener> listeners=new ArrayList<>();
    private final Map<Class<?>,Listener[]> byType=new ConcurrentHashMap<>();

    public void install(String side) {
        String index="/abovethememe."+side+".listeners";
        int before=listeners.size();
        try(var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(Bus.class.getResourceAsStream(index)), StandardCharsets.UTF_8))) {
            for(String line;(line=in.readLine())!=null;) {
                if(line.isBlank()) continue;
                Class<?> owner=Class.forName(line,false,Bus.class.getClassLoader());
                for(Method m:owner.getDeclaredMethods()) {
                    Listen binding=m.getAnnotation(Listen.class);
                    if(binding==null) continue;
                    if(!Modifier.isStatic(m.getModifiers()) || m.getParameterCount()!=1 ||
                            !Event.class.isAssignableFrom(m.getParameterTypes()[0]))
                        throw new IllegalArgumentException("Invalid event listener "+m);
                    var handle=MethodHandles.privateLookupIn(owner,MethodHandles.lookup()).unreflect(m)
                            .asType(MethodType.methodType(void.class,Event.class));
                    addListener(binding.priority(),binding.receiveCanceled(),m.getParameterTypes()[0],
                            e->invoke(handle,e));
                }
            }
        } catch(IOException | ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot load "+index,ex);
        }
        AboveTheMemeMod.LOGGER.info("Above the Meme loaded {} {} listeners",listeners.size()-before,side);
    }

    private static void invoke(MethodHandle handle,Event event) {
        try { handle.invokeExact(event); }
        catch(RuntimeException | Error ex) { throw ex; }
        catch(Throwable ex) { throw new IllegalStateException("Cannot dispatch "+event.getClass(),ex); }
    }

    public void addListener(Priority priority,boolean canceled,Class<?> type,Consumer<Event> handler) {
        listeners.add(new Listener(type,priority,canceled,handler));
        byType.clear();
    }

    private Listener[] resolve(Class<?> type) {
        return listeners.stream().filter(l->l.type.isAssignableFrom(type))
                .sorted(Comparator.comparing(Listener::priority)).toArray(Listener[]::new);
    }

    public boolean post(Event event) {
        for(var l:byType.computeIfAbsent(event.getClass(),this::resolve))
            if(!event.isCanceled() || l.canceled) l.action.accept(event);
        return event.isCanceled();
    }

    public <T extends Event> T fire(T event) { post(event); return event; }
}
